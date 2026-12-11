package com.quartermaine.qlp.printer

import com.quartermaine.qlp.label.MonoBitmap
import java.io.ByteArrayOutputStream
import java.util.Locale

/**
 * Builds SBPL (SATO Barcode Printer Language) jobs for the CL4NX.
 *
 * The label is sent as graphics. To keep Bluetooth transfers short, blank horizontal
 * strips are skipped and each inked block is trimmed to its left/right extent, so only
 * the parts of the label with ink are sent.
 */
object Sbpl {
    private const val STX = 0x02
    private const val ETX = 0x03
    private const val ESC = 0x1B
    const val ENQ: Byte = 0x05
    const val CAN: Byte = 0x18

    private class Segment(val y: Int, val byteX: Int, val byteWidth: Int, val strips: Int, val data: ByteArray)

    /**
     * A number the printer prints itself and increases by one on each copy (SBPL sequential
     * number), in its built-in XM font (about 11 pt). [v]/[h] are the top-left of the text in printer dots;
     * [rotation] is the SBPL rotation code (0 = normal, 1 = 90°, 2 = 180°, 3 = 270°).
     */
    class Counter(val v: Int, val h: Int, val rotation: Int, val digits: Int)

    /** Size of one XM character cell (24 × 24 dots) plus spacing, in dots. */
    const val COUNTER_CHAR_W = 26
    const val COUNTER_CHAR_H = 24

    fun labelJob(img: MonoBitmap, quantity: Int, jobId: Int? = null, counter: Counter? = null): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(STX)
        cmd(out, "A")
        // Job ID (00-99): the printer reports it in its status, so the app can tell which job is printing.
        if (jobId != null) cmd(out, fmt("ID%02d", jobId.mod(100)))
        cmd(out, fmt("A1%04d%04d", img.height, img.width)) // label size: height, width (dots)
        for (s in segments(img)) {
            cmd(out, fmt("V%04d", s.y))
            cmd(out, fmt("H%04d", s.byteX * 8))
            cmd(out, fmt("GB%03d%03d", s.byteWidth, s.strips)) // binary graphic, 8-dot units
            out.write(s.data)
        }
        if (counter != null) {
            cmd(out, fmt("V%04d", counter.v.coerceAtLeast(0)))
            cmd(out, fmt("H%04d", counter.h.coerceAtLeast(0)))
            cmd(out, "%" + counter.rotation)
            cmd(out, "F0001+0001") // 1 copy per value, counting up by 1
            cmd(out, "XM" + "1".padStart(counter.digits, '0'))
        }
        cmd(out, "Q" + quantity.coerceIn(1, 9999))
        cmd(out, "Z")
        out.write(ETX)
        return out.toByteArray()
    }

    private fun fmt(pattern: String, vararg args: Int) = String.format(Locale.US, pattern, *args.toTypedArray())

    private fun cmd(out: ByteArrayOutputStream, body: String) {
        out.write(ESC)
        out.write(body.toByteArray(Charsets.US_ASCII))
    }

    private fun stripHasInk(img: MonoBitmap, strip: Int): Boolean {
        for (y in strip * 8 until minOf(strip * 8 + 8, img.height)) if (img.rowHasInk(y)) return true
        return false
    }

    private fun segments(img: MonoBitmap): List<Segment> {
        val stripCount = (img.height + 7) / 8
        val result = mutableListOf<Segment>()
        var s = 0
        while (s < stripCount) {
            if (!stripHasInk(img, s)) { s++; continue }
            val first = s
            while (s < stripCount && stripHasInk(img, s)) s++
            val strips = s - first

            var minB = img.bytesPerRow
            var maxB = -1
            for (y in first * 8 until minOf(s * 8, img.height)) {
                val row = y * img.bytesPerRow
                for (b in 0 until img.bytesPerRow) if (img.data[row + b].toInt() != 0) {
                    if (b < minB) minB = b
                    if (b > maxB) maxB = b
                }
            }
            val byteWidth = maxB - minB + 1
            val data = ByteArray(byteWidth * strips * 8)
            for (r in 0 until strips * 8) {
                val y = first * 8 + r
                if (y >= img.height) break
                System.arraycopy(img.data, y * img.bytesPerRow + minB, data, r * byteWidth, byteWidth)
            }
            result.add(Segment(first * 8, minB, byteWidth, strips, data))
        }
        return result
    }
}
