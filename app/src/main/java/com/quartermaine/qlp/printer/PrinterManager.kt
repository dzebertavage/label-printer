package com.quartermaine.qlp.printer

import com.quartermaine.qlp.i18n.tr
import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import com.quartermaine.qlp.data.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Bluetooth (serial port profile) link to the SATO CL4NX.
 *
 * - Keeps the connection up, reconnecting automatically if it drops (e.g. printer asleep).
 * - Polls printer status with ENQ when no data is being sent.
 * - Sends jobs in chunks so a Stop request can interrupt the transfer, then sends CAN.
 */
class PrinterManager(private val context: Context, private val settings: AppSettings) {

    enum class Link { NO_PERMISSION, BLUETOOTH_OFF, NO_PRINTER, CONNECTING, CONNECTED, DISCONNECTED }
    enum class Mode { UNKNOWN, ONLINE, OFFLINE, ERROR }

    data class State(
        val link: Link = Link.DISCONNECTED,
        val deviceName: String? = null,
        val mode: Mode = Mode.UNKNOWN,
        val detail: String = "",
        val statusCode: Char? = null,
        val remaining: Int? = null,
        /** Job ID (00-99) of the job the printer is on, from the status reply. */
        val jobId: Int? = null,
        val statusTime: Long = 0L,
    )

    sealed interface SendResult {
        data object Sent : SendResult
        data object Cancelled : SendResult
        data class Failed(val message: String) : SendResult
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    /** Human-readable summary of the last transfer, e.g. "63.7 KB in 4.1 s (15.5 KB/s)". */
    private val _lastSend = MutableStateFlow<String?>(null)
    val lastSend: StateFlow<String?> = _lastSend.asStateFlow()

    /** Raw text of the last label-length reply, for the Admin diagnostics. */
    private val _lastPitchReply = MutableStateFlow<String?>(null)
    val lastPitchReply: StateFlow<String?> = _lastPitchReply.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ioLock = Mutex()
    /** Keeps request/reply pairs (status, label length) from overlapping. */
    private val queryLock = Mutex()
    private val frames = Channel<ByteArray>(Channel.UNLIMITED)
    private val wake = Channel<Unit>(Channel.CONFLATED)

    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var output: OutputStream? = null
    @Volatile private var sending = false
    @Volatile private var cancelSend = false
    @Volatile private var fastPolling = false
    @Volatile private var started = false
    private var missedStatus = 0

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val CHUNK = 1024
        private const val CONNECT_TIMEOUT_MS = 10_000L
    }

    fun start() {
        if (started) return
        started = true
        scope.launch { maintainLoop() }
    }

    /** Interrupts the wait so the next connect/poll happens immediately. */
    fun wakeUp() { wake.trySend(Unit) }

    /** Drops the connection and reconnects (e.g. after choosing a different printer). */
    fun reconnect() {
        scope.launch {
            ioLock.withLock { closeSocket() }
            _state.value = State(link = Link.DISCONNECTED)
            wakeUp()
        }
    }

    /** Poll status every second while a job is printing, otherwise every few seconds. */
    fun setFastPolling(enabled: Boolean) {
        fastPolling = enabled
        if (enabled) wakeUp()
    }

    fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun adapter(): BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter

    /** Paired Bluetooth devices, for the admin printer picker. */
    @SuppressLint("MissingPermission")
    fun pairedDevices(): List<Pair<String, String>> {
        if (!hasPermission()) return emptyList()
        val a = adapter() ?: return emptyList()
        return try {
            a.bondedDevices.map { (it.name ?: it.address) to it.address }.sortedBy { it.first }
        } catch (e: SecurityException) { emptyList() }
    }

    // ---------------------------------------------------------------- connection

    private suspend fun maintainLoop() {
        while (true) {
            try {
                if (!hasPermission()) {
                    _state.value = State(link = Link.NO_PERMISSION)
                } else if (socket == null) {
                    connect()
                }
                if (socket != null && !sending) pollStatus()
            } catch (e: Exception) {
                // Never let the loop die.
            }
            val wait = when {
                socket == null -> 5000L
                fastPolling -> 500L
                else -> 3000L
            }
            withTimeoutOrNull(wait) { wake.receive() }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun connect() {
        val a = adapter()
        if (a == null || !a.isEnabled) {
            _state.value = State(link = Link.BLUETOOTH_OFF)
            return
        }
        val address = settings.printerAddress ?: autoPick(a)?.also { settings.printerAddress = it.address }?.address
        if (address == null) {
            _state.value = State(link = Link.NO_PRINTER)
            return
        }
        val device = try { a.getRemoteDevice(address) } catch (e: IllegalArgumentException) {
            _state.value = State(link = Link.NO_PRINTER); return
        }
        _state.value = State(link = Link.CONNECTING, deviceName = device.name)

        val sock = openSocket(device)
        if (sock == null) {
            _state.value = State(link = Link.DISCONNECTED, deviceName = device.name, detail = tr("Can't reach printer – is another app or device connected to it?", "No se encuentra la impresora: ¿hay otra aplicación o dispositivo conectado?"))
            return
        }
        ioLock.withLock {
            socket = sock
            output = sock.outputStream
        }
        while (frames.tryReceive().isSuccess) { /* discard stale frames */ }
        missedStatus = 0
        val input = sock.inputStream
        scope.launch { readLoop(sock, input) }
        _state.value = State(link = Link.CONNECTED, deviceName = device.name)
    }

    @SuppressLint("MissingPermission")
    private fun autoPick(a: BluetoothAdapter): BluetoothDevice? = try {
        a.bondedDevices.firstOrNull { (it.name ?: "").contains("SATO", ignoreCase = true) }
    } catch (e: SecurityException) { null }

    @SuppressLint("MissingPermission")
    private fun openSocket(device: BluetoothDevice): BluetoothSocket? {
        val attempts = listOf<() -> BluetoothSocket>(
            { device.createRfcommSocketToServiceRecord(SPP_UUID) },
            { device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) },
        )
        for (make in attempts) {
            var s: BluetoothSocket? = null
            // connect() can hang if the printer is busy with another device; give up after
            // CONNECT_TIMEOUT_MS by closing the socket, which makes connect() throw.
            val watchdog = java.util.Timer(true)
            try {
                s = make()
                val sock = s
                watchdog.schedule(object : java.util.TimerTask() {
                    override fun run() { try { sock.close() } catch (_: IOException) {} }
                }, CONNECT_TIMEOUT_MS)
                sock.connect()
                watchdog.cancel()
                return sock
            } catch (e: Exception) {
                watchdog.cancel()
                try { s?.close() } catch (_: IOException) {}
            }
        }
        return null
    }

    private fun closeSocket() {
        try { socket?.close() } catch (_: IOException) {}
        socket = null
        output = null
    }

    private suspend fun connectionLost() {
        ioLock.withLock { closeSocket() }
        val name = _state.value.deviceName
        _state.value = State(link = Link.DISCONNECTED, deviceName = name, detail = tr("Connection lost", "Se perdió la conexión"))
        wakeUp()
    }

    /** Reads everything the printer sends; status replies arrive as STX ... ETX frames. */
    private suspend fun readLoop(sock: BluetoothSocket, input: InputStream) {
        val buf = ByteArray(256)
        val frame = java.io.ByteArrayOutputStream()
        var inFrame = false
        try {
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                for (i in 0 until n) {
                    val b = buf[i].toInt() and 0xFF
                    when {
                        b == 0x02 -> { inFrame = true; frame.reset() }
                        b == 0x03 && inFrame -> { inFrame = false; frames.trySend(frame.toByteArray()) }
                        inFrame -> frame.write(b)
                        else -> { /* ACK/NAK and other bytes are ignored */ }
                    }
                }
            }
        } catch (e: IOException) {
            // fall through
        }
        if (socket === sock) connectionLost()
    }

    // ---------------------------------------------------------------- status

    private suspend fun pollStatus() = queryLock.withLock { pollStatusLocked() }

    private suspend fun pollStatusLocked() {
        while (frames.tryReceive().isSuccess) { /* drop old replies */ }
        val ok = ioLock.withLock {
            val out = output ?: return@withLock false
            try { out.write(byteArrayOf(Sbpl.ENQ)); out.flush(); true } catch (e: IOException) { false }
        }
        if (!ok) { connectionLost(); return }

        val reply = withTimeoutOrNull(1500) { frames.receive() }
        val current = _state.value
        if (reply == null) {
            missedStatus++
            if (missedStatus >= 2) {
                _state.value = current.copy(mode = Mode.UNKNOWN, detail = tr("No status reply", "Sin respuesta de estado"), statusCode = null, remaining = null)
            }
            return
        }
        missedStatus = 0
        _state.value = parseStatus(reply, current)
    }

    /**
     * Asks the printer for the length of the last label that passed its sensor
     * (SBPL DC2+PN). Returns the label pitch in 203-dpi dots (label + gap), or null if there was no usable reply.
     * The printer measures every label it feeds, so this reflects what is loaded now
     * once at least one label has been fed or printed since loading.
     */
    suspend fun requestLabelLength(): Int? = withContext(Dispatchers.IO) {
        if (output == null || sending) return@withContext null
        queryLock.withLock {
            while (frames.tryReceive().isSuccess) { /* drop old replies */ }
            val ok = ioLock.withLock {
                val out = output ?: return@withLock false
                try { out.write(byteArrayOf(0x12, 'P'.code.toByte(), 'N'.code.toByte())); out.flush(); true }
                catch (e: IOException) { false }
            }
            if (!ok) return@withLock null
            val reply = withTimeoutOrNull(2000) { frames.receive() }
            if (reply == null) {
                _lastPitchReply.value = tr("no reply", "sin respuesta")
                return@withLock null
            }
            val text = String(reply, Charsets.US_ASCII).filter { it.code in 0x20..0x7E }
            _lastPitchReply.value = text
            // Reply looks like "10,203,001254": a header, the resolution (dpi), then the label
            // pitch in dots (label plus the gap after it). Fall back to the longest number.
            val fields = text.split(',').map { it.trim() }
            val dpi = fields.getOrNull(fields.size - 2)?.toIntOrNull()
            val pitch = fields.lastOrNull()?.toIntOrNull()
                ?: Regex("\\d+").findAll(text).map { it.value }.maxByOrNull { it.length }?.toIntOrNull()
            if (dpi != null && dpi in 150..700 && pitch != null) pitch * 203 / dpi else pitch
        }
    }

    /**
     * Status reply (SBPL "status 3/4" style): 2-char job ID, 1 status character,
     * 6-digit remaining quantity, 16-char job name.
     * Status characters: digits = offline, upper-case letters = online, lower-case = error.
     */
    private fun parseStatus(f: ByteArray, current: State): State {
        if (f.size < 3) return current.copy(mode = Mode.UNKNOWN, detail = tr("Unrecognized status", "Estado no reconocido"))
        val code = (f[2].toInt() and 0xFF).toChar()
        val remaining = if (f.size >= 9) String(f, 3, 6, Charsets.US_ASCII).trim().toIntOrNull() else null
        val (mode, detail) = when (code) {
            in '0'..'9' -> Mode.OFFLINE to tr("Offline", "Fuera de línea")
            in 'A'..'D' -> Mode.ONLINE to tr("Online · Ready", "En línea · Lista")
            in 'G'..'J' -> Mode.ONLINE to tr("Online · Printing", "En línea · Imprimiendo")
            in 'M'..'P' -> Mode.ONLINE to tr("Online · Waiting", "En línea · En espera")
            in 'S'..'V' -> Mode.ONLINE to tr("Online · Receiving", "En línea · Recibiendo datos")
            in 'A'..'Z' -> Mode.ONLINE to tr("Online", "En línea")
            in 'a'..'z' -> Mode.ERROR to tr("Printer error (code $code) – check printer screen", "Error de impresora (código $code): revise la pantalla de la impresora")
            else -> Mode.UNKNOWN to tr("Unrecognized status ($code)", "Estado no reconocido ($code)")
        }
        val jobId = String(f, 0, 2, Charsets.US_ASCII).toIntOrNull()
        return current.copy(
            mode = mode, detail = detail, statusCode = code, remaining = remaining, jobId = jobId,
            statusTime = SystemClock.elapsedRealtime(),
        )
    }

    // ---------------------------------------------------------------- printing

    suspend fun send(job: ByteArray): SendResult = withContext(Dispatchers.IO) {
        if (output == null) return@withContext SendResult.Failed(tr("Printer not connected", "La impresora no está conectada"))
        sending = true
        cancelSend = false
        _progress.value = 0f
        var failed: String? = null
        val t0 = SystemClock.elapsedRealtime()
        var sent = 0
        try {
            ioLock.withLock {
                val out = output ?: throw IOException(tr("Printer not connected", "La impresora no está conectada"))
                while (sent < job.size && !cancelSend) {
                    val n = minOf(CHUNK, job.size - sent)
                    out.write(job, sent, n)
                    sent += n
                    _progress.value = sent.toFloat() / job.size
                }
                out.flush()
            }
        } catch (e: IOException) {
            failed = e.message ?: tr("Transfer failed", "Falló la transferencia")
        } finally {
            sending = false
        }
        val secs = (SystemClock.elapsedRealtime() - t0) / 1000f
        if (secs > 0f && sent > 0) {
            _lastSend.value = "%.1f KB in %.1f s (%.1f KB/s)".format(sent / 1024f, secs, sent / 1024f / secs)
        }
        val error = failed
        when {
            error != null -> { connectionLost(); SendResult.Failed(error) }
            cancelSend -> { sendCancelCommand(); SendResult.Cancelled }
            else -> SendResult.Sent
        }
    }

    /** One-tap Stop: halts any transfer in progress, then tells the printer to cancel and clear its buffer. */
    fun requestStop() {
        cancelSend = true
        if (!sending) scope.launch { sendCancelCommand() }
    }

    private suspend fun sendCancelCommand() {
        delay(150)
        ioLock.withLock {
            try { output?.write(byteArrayOf(Sbpl.CAN)); output?.flush() } catch (_: IOException) {}
        }
        delay(600) // SBPL: wait more than 500 ms after CAN before sending anything else
        // Also send SBPL's other cancel request (DC2+PH), in case CAN isn't honoured.
        ioLock.withLock {
            try { output?.write(byteArrayOf(0x12, 'P'.code.toByte(), 'H'.code.toByte())); output?.flush() } catch (_: IOException) {}
        }
        delay(600)
        wakeUp()
    }
}
