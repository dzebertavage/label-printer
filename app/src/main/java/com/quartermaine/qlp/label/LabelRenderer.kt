package com.quartermaine.qlp.label

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Result of fitting a blend name into the name area. */
data class NameFit(val sizePt: Float, val lines: List<String>) {
    fun describe(): String =
        "${"%.1f".format(sizePt)} pt on ${lines.size} line${if (lines.size == 1) "" else "s"}"
}

/**
 * Draws the 4x6 coffee label: template artwork + blend name + sell-by date.
 *
 * Font: Arimo Bold, which has Arial's exact letter widths.
 * It is bundled under the SIL Open Font License.
 */
class LabelRenderer(assets: AssetManager) {

    val typeface: Typeface = Typeface.createFromAsset(assets, FONT_ASSET)
    val regularTypeface: Typeface = Typeface.createFromAsset(assets, FONT_ASSET_REGULAR)

    companion object {
        const val FONT_ASSET = "fonts/Arimo-Bold.ttf"
        const val FONT_ASSET_REGULAR = "fonts/Arimo-Regular.ttf"
        const val FONT_NAME = "Arimo"
        const val NAME_MAX_PT = 80f
        const val NAME_MIN_PT = 30f
        const val NAME_STEP_PT = 0.5f
        const val NAME_MAX_LINES = 3
        const val LEADING = 1.2f            // Illustrator "Auto" leading = 120% of size
        const val NAME_GAP = 0.2f * LabelSpec.DPI // margin below the logo and above "Sell by:"
        const val DATE_PT = 34f
        const val SELL_BY_DAYS = 90L
        val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM/dd/yy")
    }

    private fun paint(sizeDots: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = this@LabelRenderer.typeface
        textSize = sizeDots
        color = Color.BLACK
        textAlign = Paint.Align.CENTER
    }

    /** Cap height as a fraction of the font size, measured from the letter H. */
    private val capRatio: Float by lazy {
        val r = Rect()
        paint(1000f).getTextBounds("H", 0, 1, r)
        r.height() / 1000f
    }

    /** Normalises a name: unified line breaks, trimmed lines, no blank lines, single spaces. */
    fun normalizeName(raw: String): String =
        raw.replace("\r\n", "\n").replace('\r', '\n')
            .split('\n')
            .map { it.trim().replace(Regex(" +"), " ") }
            .filter { it.isNotEmpty() }
            .joinToString("\n")

    /**
     * Greedy word wrap at spaces only. Line breaks already in the name are kept.
     * Returns null if a single word is wider than the line.
     */
    private fun wrap(name: String, paint: Paint, maxWidth: Float): List<String>? {
        val lines = mutableListOf<String>()
        for (paragraph in name.split('\n')) {
            var current = ""
            for (word in paragraph.split(' ').filter { it.isNotEmpty() }) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = candidate
                } else {
                    if (current.isEmpty() || paint.measureText(word) > maxWidth) return null
                    lines.add(current)
                    current = word
                }
            }
            if (current.isNotEmpty()) lines.add(current)
        }
        return lines
    }

    /** Lays the name out at exactly [sizePt], or returns null if it doesn't fit at that size. */
    fun fitAtSize(rawName: String, layout: TemplateLayout, labelWidth: Int, sizePt: Float): NameFit? {
        val name = normalizeName(rawName)
        if (name.isEmpty()) return null
        if (sizePt < NAME_MIN_PT - 0.001f || sizePt > NAME_MAX_PT + 0.001f) return null
        val maxWidth = labelWidth - 2 * LabelSpec.SIDE_MARGIN
        val areaHeight = (layout.sellByTop - layout.logoBottom) - 2 * NAME_GAP
        val dots = LabelSpec.pt(sizePt)
        val lines = wrap(name, paint(dots), maxWidth) ?: return null
        if (lines.size !in 1..NAME_MAX_LINES) return null
        val blockHeight = capRatio * dots + (lines.size - 1) * LEADING * dots
        return if (blockHeight <= areaHeight) NameFit(sizePt, lines) else null
    }

    /** Largest size from 80 pt down to 30 pt at which the name fits, or null if it never fits. */
    fun autoFit(rawName: String, layout: TemplateLayout, labelWidth: Int): NameFit? {
        var size = NAME_MAX_PT
        while (size >= NAME_MIN_PT - 0.001f) {
            fitAtSize(rawName, layout, labelWidth, size)?.let { return it }
            size -= NAME_STEP_PT
        }
        return null
    }

    /** Uses the admin's chosen size if there is one, otherwise the automatic size. */
    fun fitName(rawName: String, layout: TemplateLayout, labelWidth: Int, sizePt: Float? = null): NameFit? =
        if (sizePt != null) fitAtSize(rawName, layout, labelWidth, sizePt) else autoFit(rawName, layout, labelWidth)

    fun sellByDate(roastDate: LocalDate): LocalDate = roastDate.plusDays(SELL_BY_DAYS)

    /**
     * Renders the finished label as a 1-bit image, ready for preview and printing.
     * [name] and [sellBy] may be null (e.g. previewing the bare template).
     */
    fun render(
        template: MonoBitmap,
        layout: TemplateLayout,
        name: String?,
        sellBy: LocalDate?,
        nameSizePt: Float? = null,
    ): MonoBitmap {
        val w = template.width
        val bmp = Bitmap.createBitmap(w, template.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(template.toBitmap(), 0f, 0f, null)

        if (name != null) {
            val fit = fitName(name, layout, w, nameSizePt)
            if (fit != null) {
                val dots = LabelSpec.pt(fit.sizePt)
                val p = paint(dots)
                val capHeight = capRatio * dots
                val leading = LEADING * dots
                val areaTop = layout.logoBottom + NAME_GAP
                val areaHeight = (layout.sellByTop - layout.logoBottom) - 2 * NAME_GAP
                val blockHeight = capHeight + (fit.lines.size - 1) * leading
                // Centre on the cap height (top of capitals to the last baseline),
                // so names with descenders sit at the same visual height.
                val firstBaseline = areaTop + (areaHeight - blockHeight) / 2f + capHeight
                fit.lines.forEachIndexed { i, line ->
                    canvas.drawText(line, w / 2f, firstBaseline + i * leading, p)
                }
            }
        }

        if (sellBy != null) {
            val p = paint(LabelSpec.pt(DATE_PT))
            val rightEdge = w - LabelSpec.SIDE_MARGIN
            val centerX = (layout.colonRight + rightEdge) / 2f
            canvas.drawText(sellBy.format(DATE_FORMAT), centerX, layout.sellByBaseline.toFloat(), p)
        }

        return MonoBitmap.from(bmp)
    }
}
