package com.quartermaine.qlp.ui

import com.quartermaine.qlp.i18n.tr
import android.content.res.Configuration
import android.os.SystemClock
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.quartermaine.qlp.i18n.I18n
import com.quartermaine.qlp.i18n.Lang
import java.util.Locale
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quartermaine.qlp.QlpApplication
import com.quartermaine.qlp.label.LabelLengthCheck
import com.quartermaine.qlp.label.LabelRenderer
import com.quartermaine.qlp.label.MonoBitmap
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.AlertDialog
import com.quartermaine.qlp.printer.PrinterManager
import com.quartermaine.qlp.printer.Sbpl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

data class Choice(val label: String, val enabled: Boolean = true, val onClick: () -> Unit = {})

@Composable
fun ChoiceScreen(prompt: String, choices: List<Choice>, onAdmin: (() -> Unit)? = null) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        ScreenTitle(prompt)
        choices.forEach { c ->
            BigButton(c.label, enabled = c.enabled, height = 120, onClick = c.onClick)
        }
        Spacer(Modifier.weight(1f))
        if (onAdmin != null) {
            TextButton(onClick = onAdmin, modifier = Modifier.align(Alignment.End)) {
                Text(tr("Admin", "Administración"), fontSize = 18.sp)
            }
        }
    }
}

@Composable
fun BlendPickScreen(app: QlpApplication, flow: FlowState, onOk: () -> Unit) {
    val blends by app.blends.blends.collectAsState()
    var query by remember { mutableStateOf("") }
    var selectedId by remember { mutableStateOf(flow.blend?.id) }
    val filtered = blends.filter { it.display.contains(query.trim(), ignoreCase = true) }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTitle(tr("Which coffee?", "¿Qué café?"))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(tr("Search", "Buscar")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (blends.isEmpty()) {
            Text(tr("No coffees in the list yet. Add them in Admin.", "Todavía no hay cafés en la lista. Agréguelos en Administración."), fontSize = 20.sp)
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(filtered, key = { it.id }) { b ->
                val selected = b.id == selectedId
                Surface(
                    onClick = { selectedId = b.id },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(b.display, fontSize = 24.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp))
                }
            }
        }
        val chosen = blends.firstOrNull { it.id == selectedId }
        BigButton(tr("OK", "Aceptar"), enabled = chosen != null, height = 80) {
            if (chosen != null) {
                flow.blend = chosen
                onOk()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoastDateScreen(app: QlpApplication, flow: FlowState, onOk: () -> Unit) {
    val initial = flow.roastDate ?: LocalDate.now()
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    val selected = pickerState.selectedDateMillis?.let {
        Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle(tr("When were the beans roasted?", "¿Cuándo se tostaron los granos?"))
        // Show the calendar's month and day names in the chosen on-screen language.
        val baseConfig = LocalConfiguration.current
        val baseContext = LocalContext.current
        val locale = if (I18n.lang == Lang.ES) Locale.forLanguageTag("es-US") else Locale.US
        val config = remember(baseConfig, locale) { Configuration(baseConfig).apply { setLocale(locale) } }
        val localizedContext = remember(baseContext, config) { baseContext.createConfigurationContext(config) }
        CompositionLocalProvider(LocalConfiguration provides config, LocalContext provides localizedContext) {
            DatePicker(state = pickerState, showModeToggle = false, modifier = Modifier.fillMaxWidth())
        }
        Text(
            if (selected != null) tr("Sell-by date: ", "Fecha límite de venta: ") + app.renderer.sellByDate(selected).format(LabelRenderer.DATE_FORMAT)
            else tr("Tap a date", "Toque una fecha"),
            fontSize = 22.sp,
        )
        BigButton(tr("OK", "Aceptar"), enabled = selected != null, height = 80) {
            if (selected != null) {
                flow.roastDate = selected
                onOk()
            }
        }
    }
}

/** What the preview and printing screens need to know about the label being made. */
private class LabelPlan(
    /** e.g. "4×6", "3×2" — used in messages. */
    val sizeName: String,
    /** Why this label can't be printed right now, or null if it can. */
    val problem: String?,
    /** True when each copy carries its own number (1…N), so copies are sent one by one. */
    val numbered: Boolean,
    /**
     * Label lengths (inches) the printer may measure for this label, and whether that length
     * means the roll is fed sideways (so the design must be turned a quarter turn).
     */
    val feeds: List<Pair<Float, Boolean>>,
    /** Draws one copy upright; [number] is its position in the batch (ignored if not numbered). */
    val draw: (number: Int?) -> MonoBitmap?,
)

private const val MAX_NUMBERED = 300

private fun planFor(app: QlpApplication, flow: FlowState): LabelPlan = when (flow.product) {
    Product.COFFEE -> {
        val t = app.templates.template.value
        val blend = flow.blend
        val roast = flow.roastDate
        val fits = t != null && blend != null && app.renderer.fitName(blend.name, t.layout, t.image.width, blend.sizePt) != null
        LabelPlan(
            sizeName = "4×6",
            problem = if (fits) null else tr(
                "This name doesn't fit the current label background. Edit it in Admin.",
                "Este nombre no cabe en el fondo de etiqueta actual. Edítelo en Administración.",
            ),
            numbered = false,
            feeds = listOf(6f to false), // fed 4" wide, so each label is 6" long
            draw = { _ ->
                t?.let { app.renderer.render(it.image, it.layout, blend?.name, roast?.let { r -> app.renderer.sellByDate(r) }, blend?.sizePt) }
            },
        )
    }
    Product.TEA_MISC -> {
        val m = flow.misc
        LabelPlan(
            sizeName = m?.sizeName ?: "",
            problem = when {
                m == null -> tr("No label selected.", "No se eligió ninguna etiqueta.")
                flow.quantity > MAX_NUMBERED -> tr(
                    "Numbered labels: up to $MAX_NUMBERED at a time.",
                    "Etiquetas numeradas: hasta $MAX_NUMBERED a la vez.",
                )
                else -> null
            },
            numbered = true,
            feeds = m?.feeds ?: emptyList(),
            draw = { n -> m?.render(n) },
        )
    }
}

@Composable
fun PreviewScreen(app: QlpApplication, flow: FlowState, printerState: PrinterManager.State, onPrint: () -> Unit) {
    val template by app.templates.template.collectAsState()
    val plan = remember(template, flow.product, flow.blend, flow.roastDate, flow.misc, flow.quantity, I18n.lang) { planFor(app, flow) }
    val preview by produceState<ImageBitmap?>(null, template, flow.product, flow.blend, flow.roastDate, flow.misc) {
        value = withContext(Dispatchers.Default) { plan.draw(1)?.toBitmap()?.asImageBitmap() }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val img = preview
            if (img != null) {
                Image(
                    bitmap = img,
                    contentDescription = tr("Label preview", "Vista previa de la etiqueta"),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(4.dp),
                )
            } else CircularProgressIndicator()
        }
        plan.problem?.let {
            Text(it, color = MaterialTheme.colorScheme.error, fontSize = 18.sp)
        }
        QuantityRow(flow.quantity) { flow.quantity = it }
        val connected = printerState.link == PrinterManager.Link.CONNECTED
        if (!connected) {
            Text(tr("Printer not connected. Tap the status box at the top to retry.", "La impresora no está conectada. Toque el recuadro de estado de arriba para reintentar."),
                color = MaterialTheme.colorScheme.error, fontSize = 18.sp)
        }
        val scope = rememberCoroutineScope()
        var checking by remember { mutableStateOf(false) }
        var mismatch by remember { mutableStateOf<LabelLengthCheck.Result.Mismatch?>(null) }
        val fallbackSideways = if (plan.feeds.size == 1) plan.feeds[0].second else plan.feeds.size > 1 && app.settings.sidewaysWhenUnknown
        BigButton(
            text = if (checking) tr("Checking labels…", "Revisando etiquetas…")
            else tr("Print ${flow.quantity} label", "Imprimir ${flow.quantity} etiqueta") + if (flow.quantity == 1) "" else "s",
            enabled = connected && plan.problem == null && preview != null && !checking,
            height = 90,
            onClick = {
                // Before printing, ask the printer how long the loaded labels are.
                scope.launch {
                    checking = true
                    val reading = app.printer.requestLabelLength()
                    checking = false
                    val match = plan.feeds.firstOrNull { LabelLengthCheck.check(reading, it.first) is LabelLengthCheck.Result.Matches }
                    val primary = LabelLengthCheck.check(reading, plan.feeds.firstOrNull()?.first ?: 0f)
                    when {
                        match != null -> { flow.sideways = match.second; onPrint() }
                        primary is LabelLengthCheck.Result.Mismatch -> mismatch = primary
                        else -> { flow.sideways = fallbackSideways; onPrint() }
                    }
                }
            },
        )

        mismatch?.let { m ->
            val loaded = m.guessInches?.let { LabelLengthCheck.formatInches(it) }
            val size = plan.sizeName
            AlertDialog(
                onDismissRequest = { mismatch = null },
                title = { Text(tr("Wrong labels loaded?", "¿Etiquetas equivocadas?"), fontSize = 26.sp) },
                text = {
                    Text(
                        if (loaded != null) tr(
                            "This is a $size label, but the printer measured the loaded labels as about $loaded\" long.\n\nLoad $size labels, press FEED once on the printer, then try again.",
                            "Esta es una etiqueta de $size, pero la impresora midió las etiquetas cargadas en unas $loaded\" de largo.\n\nCargue etiquetas de $size, presione FEED una vez en la impresora y vuelva a intentarlo.",
                        ) else tr(
                            "This is a $size label, but the printer's measurement of the loaded labels doesn't match (reading: ${m.reading}).\n\nLoad $size labels, press FEED once on the printer, then try again.",
                            "Esta es una etiqueta de $size, pero la medición de la impresora no coincide (lectura: ${m.reading}).\n\nCargue etiquetas de $size, presione FEED una vez en la impresora y vuelva a intentarlo.",
                        ),
                        fontSize = 20.sp,
                    )
                },
                confirmButton = {
                    TextButton(onClick = { mismatch = null }) { Text(tr("OK, I'll check", "Entendido, voy a revisar"), fontSize = 18.sp) }
                },
                dismissButton = {
                    TextButton(onClick = { mismatch = null; flow.sideways = fallbackSideways; onPrint() }) {
                        Text(tr("Print anyway", "Imprimir de todos modos"), fontSize = 18.sp)
                    }
                },
            )
        }
    }
}

/** Tea → Miscellaneous: each button is a picture of the label itself. */
@Composable
fun MiscPickScreen(app: QlpApplication, flow: FlowState, onPick: () -> Unit) {
    val labels = app.misc.tea
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ScreenTitle(tr("Which label?", "¿Qué etiqueta?"))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(280.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.weight(1f),
        ) {
            gridItems(labels, key = { it.id }) { m ->
                val picture by produceState<ImageBitmap?>(null, m) {
                    value = withContext(Dispatchers.Default) { m.render(1).toBitmap().asImageBitmap() }
                }
                Surface(
                    onClick = {
                        flow.product = Product.TEA_MISC
                        flow.misc = m
                        flow.quantity = 1
                        onPick()
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val pic = picture
                        if (pic != null) {
                            Image(
                                bitmap = pic,
                                contentDescription = tr(m.titleEn, m.titleEs),
                                modifier = Modifier.fillMaxWidth().aspectRatio(pic.width.toFloat() / pic.height)
                                    .border(1.dp, Color.Gray),
                            )
                        } else CircularProgressIndicator()
                        Text(tr(m.titleEn, m.titleEs) + " · " + m.sizeName, fontSize = 18.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}

private enum class Phase { Preparing, Sending, Printing, Stopping, Done, SentNoStatus, Stopped, Failed }

@Composable
fun PrintingScreen(app: QlpApplication, flow: FlowState, onFinished: () -> Unit, onBackToPreview: () -> Unit) {
    val printer = app.printer
    val pstate by printer.state.collectAsState()
    val progress by printer.progress.collectAsState()
    var phase by remember { mutableStateOf(Phase.Preparing) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        printer.setFastPolling(true)
        onDispose {
            view.keepScreenOn = false
            printer.setFastPolling(false)
        }
    }

    // Numbered labels: how many copies the printer has finished, out of how many.
    var numberedDone by remember { mutableIntStateOf(0) }
    val numbered = remember { planFor(app, flow).numbered }

    LaunchedEffect(Unit) {
        val plan = planFor(app, flow)
        val clockwise = !app.settings.sidewaysFlip
        fun orient(img: MonoBitmap) = if (flow.sideways) img.rotated90(clockwise) else img
        fun stopping() = phase == Phase.Stopping || phase == Phase.Stopped
        val lostConnection = tr("Lost connection to the printer.", "Se perdió la conexión con la impresora.")
        val missing = tr("Missing label information.", "Falta información de la etiqueta.")

        if (plan.numbered) {
            // Each copy carries its own number, so each is its own one-label job with a job ID.
            // Copies are sent only a couple ahead of the printer, so STOP takes effect quickly:
            // after STOP nothing more is sent, and the cancel command clears what's queued.
            val total = flow.quantity
            val maxAhead = 2
            var sent = 0
            var firstSendTime = 0L
            fun completed(): Int {
                val s = printer.state.value
                val id = s.jobId ?: return numberedDone
                if (s.statusTime <= firstSendTime || sent == 0) return numberedDone
                // Turn the printer's 2-digit job ID back into a copy number (IDs wrap at 100).
                val current = sent - Math.floorMod(sent - id, 100)
                if (current < 1) return numberedDone
                val ready = s.statusCode in 'A'..'D' && (s.remaining ?: 0) == 0
                return maxOf(numberedDone, if (ready) current else current - 1)
            }
            phase = Phase.Printing
            while (sent < total && !stopping()) {
                if (printer.state.value.statusCode != null) {
                    while (sent - completed() >= maxAhead && !stopping()) {
                        if (printer.state.value.link != PrinterManager.Link.CONNECTED) {
                            phase = Phase.Failed; message = lostConnection; return@LaunchedEffect
                        }
                        numberedDone = completed()
                        delay(200)
                    }
                }
                if (stopping()) break
                val n = sent + 1
                val job = withContext(Dispatchers.Default) { plan.draw(n)?.let { Sbpl.labelJob(orient(it), 1, jobId = n) } }
                if (job == null) { phase = Phase.Failed; message = missing; return@LaunchedEffect }
                if (firstSendTime == 0L) firstSendTime = SystemClock.elapsedRealtime()
                when (val r = printer.send(job)) {
                    is PrinterManager.SendResult.Cancelled -> break
                    is PrinterManager.SendResult.Failed -> { phase = Phase.Failed; message = r.message; return@LaunchedEffect }
                    is PrinterManager.SendResult.Sent -> sent = n
                }
                numberedDone = completed()
            }
            if (stopping()) {
                if (phase == Phase.Stopping) { delay(1200); phase = Phase.Stopped }
                return@LaunchedEffect
            }
            // Everything is sent; wait for the last copies to come out.
            val start = SystemClock.elapsedRealtime()
            while (phase == Phase.Printing) {
                val s = printer.state.value
                numberedDone = completed()
                when {
                    s.link != PrinterManager.Link.CONNECTED -> { phase = Phase.Failed; message = lostConnection }
                    numberedDone >= total -> phase = Phase.Done
                    s.statusCode == null && SystemClock.elapsedRealtime() - start > 6000 -> phase = Phase.SentNoStatus
                    SystemClock.elapsedRealtime() - start > 120_000 -> phase = Phase.SentNoStatus
                }
                if (phase == Phase.Printing) delay(300)
            }
            return@LaunchedEffect
        }

        // Not numbered: one job with a quantity.
        val job = withContext(Dispatchers.Default) { plan.draw(null)?.let { Sbpl.labelJob(orient(it), flow.quantity) } }
        if (job == null) { phase = Phase.Failed; message = missing; return@LaunchedEffect }
        if (phase != Phase.Preparing) { phase = Phase.Stopped; return@LaunchedEffect }
        phase = Phase.Sending
        when (val r = printer.send(job)) {
            is PrinterManager.SendResult.Cancelled -> phase = Phase.Stopped
            is PrinterManager.SendResult.Failed -> { phase = Phase.Failed; message = r.message }
            is PrinterManager.SendResult.Sent -> {
                if (phase != Phase.Sending) { delay(1200); phase = Phase.Stopped; return@LaunchedEffect }
                phase = Phase.Printing
                val start = SystemClock.elapsedRealtime()
                var sawPrinting = false
                while (phase == Phase.Printing) {
                    val s = printer.state.value
                    val age = SystemClock.elapsedRealtime() - start
                    val code = s.statusCode
                    when {
                        s.link != PrinterManager.Link.CONNECTED -> { phase = Phase.Failed; message = lostConnection }
                        code == null && age > 6000 -> phase = Phase.SentNoStatus
                        code != null && s.statusTime > start -> {
                            val remaining = s.remaining ?: 0
                            if (code in 'G'..'J' || remaining > 0) sawPrinting = true
                            if (code in 'A'..'D' && remaining == 0 && (sawPrinting || age > 8000)) phase = Phase.Done
                        }
                    }
                    if (phase == Phase.Printing) delay(400)
                }
            }
        }
    }

    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val headline = when (phase) {
            Phase.Preparing -> tr("Preparing label…", "Preparando etiqueta…")
            Phase.Sending -> tr("Sending to printer…", "Enviando a la impresora…")
            Phase.Printing -> tr("Printing…", "Imprimiendo…")
            Phase.Stopping -> tr("Stopping…", "Deteniendo…")
            Phase.Done -> tr("Done", "Listo")
            Phase.SentNoStatus -> tr("Sent to printer", "Enviado a la impresora")
            Phase.Stopped -> tr("Stopped", "Detenido")
            Phase.Failed -> tr("Couldn't print", "No se pudo imprimir")
        }
        Text(headline, fontSize = 40.sp, fontWeight = FontWeight.Bold)

        when (phase) {
            Phase.Sending -> LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(12.dp))
            Phase.Printing -> {
                val remaining = pstate.remaining
                Text(
                    if (numbered) tr("Printed $numberedDone of ${flow.quantity}", "Impresas $numberedDone de ${flow.quantity}")
                    else if (remaining != null && remaining > 0) tr("Labels left: $remaining", "Etiquetas restantes: $remaining") else tr("${flow.quantity} label(s) queued", "${flow.quantity} etiqueta(s) en cola"),
                    fontSize = 26.sp,
                )
                if (pstate.mode == PrinterManager.Mode.ERROR || pstate.mode == PrinterManager.Mode.OFFLINE) {
                    Text(pstate.detail, color = MaterialTheme.colorScheme.error, fontSize = 22.sp)
                }
            }
            Phase.Done -> Text(tr("${flow.quantity} label(s) printed.", "${flow.quantity} etiqueta(s) impresa(s)."), fontSize = 24.sp)
            Phase.SentNoStatus -> Text(tr("The printer didn't report its progress. Check that the labels came out.", "La impresora no informó su progreso. Verifique que las etiquetas hayan salido."), fontSize = 22.sp, textAlign = TextAlign.Center)
            Phase.Stopped -> Text(
                tr("Printing was cancelled. If the printer seems stuck, turn it off and on again.", "Se canceló la impresión. Si la impresora parece trabada, apáguela y vuelva a encenderla."),
                fontSize = 22.sp, textAlign = TextAlign.Center,
            )
            Phase.Failed -> Text(message, fontSize = 22.sp, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            else -> {}
        }

        val active = phase == Phase.Preparing || phase == Phase.Sending || phase == Phase.Printing
        if (active) {
            Button(
                onClick = {
                    val wasSending = phase == Phase.Sending || phase == Phase.Preparing
                    phase = Phase.Stopping
                    printer.requestStop()
                    if (!wasSending) scope.launch { delay(1200); phase = Phase.Stopped }
                },
                colors = ButtonDefaults.buttonColors(containerColor = StatusRed, contentColor = Color.White),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth().height(160.dp),
            ) {
                Text(tr("STOP PRINT", "DETENER IMPRESIÓN"), fontSize = 40.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
            }
        }
        if (phase == Phase.Stopping) CircularProgressIndicator()

        if (!active && phase != Phase.Stopping) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (phase == Phase.Failed || phase == Phase.Stopped) {
                    OutlinedButton(onClick = onBackToPreview, modifier = Modifier.height(80.dp)) {
                        Text(tr("Back to preview", "Volver a la vista previa"), fontSize = 24.sp)
                    }
                }
                Button(onClick = onFinished, modifier = Modifier.height(80.dp)) {
                    Text(tr("Back to start", "Volver al inicio"), fontSize = 24.sp)
                }
            }
        }
    }
}
