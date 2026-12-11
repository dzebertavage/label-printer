package com.quartermaine.qlp.label

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import kotlin.math.roundToInt

/**
 * A fixed-text label (no blend name or date). Each printed copy carries its number in the
 * batch (1, 2, 3 … N) in the bottom-right corner.
 */
private const val MAX_ACROSS = 4.1f

abstract class MiscLabel(
    val id: String,
    val titleEn: String,
    val titleEs: String,
    /** Size as designed and read: width × height in inches. */
    val widthIn: Float,
    val heightIn: Float,
) {
    val sizeName: String get() = "${fmt(widthIn)}×${fmt(heightIn)}"
    val widthDots: Int get() = (widthIn * LabelSpec.DPI).roundToInt()
    val heightDots: Int get() = (heightIn * LabelSpec.DPI).roundToInt()

    /**
     * Draws the label upright. [number] is drawn in the corner for previews; for printing pass
     * null and let the printer add the batch number itself (see [counterRightIn]).
     */
    abstract fun render(number: Int?): MonoBitmap

    /**
     * Where the batch number goes, in inches on the upright design: its right edge and baseline.
     * Null for labels that aren't numbered.
     */
    open val counterRightIn: Float? = null
    open val counterBaselineIn: Float? = null
    val numbered: Boolean get() = counterRightIn != null

    /**
     * Ways this label can go through a 4"-wide printer: (label length along the roll in inches,
     * whether the design is turned sideways). Only options whose across-the-roll size fits are listed.
     */
    val feeds: List<Pair<Float, Boolean>>
        get() = buildList {
            if (widthIn <= MAX_ACROSS) add(heightIn to false)
            if (heightIn <= MAX_ACROSS) add(widthIn to true)
        }

    private fun fmt(v: Float) = if (v % 1f == 0f) v.toInt().toString() else v.toString()
}

/** Tea → Miscellaneous labels. */
class MiscLabels(assets: AssetManager, private val renderer: LabelRenderer) {
    private val logo: Bitmap = assets.open("misc/quartermaine-logo-1.3in.png").use { BitmapFactory.decodeStream(it) }

    val tea: List<MiscLabel> = listOf(
        IcedTeaReminder(logo, renderer.typeface, renderer.regularTypeface),
    )

    private fun kit(name: String, weight: String) =
        KitLabel(name, weight, renderer.typeface, renderer.regularTypeface)

    /** Coffee → Kits → 2.5 oz. Names break onto lines exactly where the "\n" is. */
    val kits25: List<MiscLabel> = listOf(
        "Breakfast\nBlend", "Clyde's\nBlend", "Decaf\nClyde's", "Decaf\nHouse",
        "French\nRoast", "House\nAromatica\nBlend", "House\nBlend",
    ).map { kit(it, "2.5 oz (70.9 g)") }

    /** Coffee → Kits → 3.0 oz. */
    val kits30: List<MiscLabel> = listOf(
        "Decaf\nHamilton", "Hamilton\nBlend",
    ).map { kit(it, "3.0 oz (85.0 g)") }

    /** Coffee → Kits: box-count labels with the number in each quarter. */
    val kitCounts: List<MiscLabel> = listOf(48, 24).map { QuadNumberLabel(it, renderer.typeface) }

    private val all get() = tea + kits25 + kits30 + kitCounts
    fun byId(id: String): MiscLabel? = all.firstOrNull { it.id == id }
}

/** 6×4 (printed landscape on the 4×6 roll) "Reminder: Please use two packs of tea leaves to brew a full batch of iced tea." */
class IcedTeaReminder(
    private val logo: Bitmap,
    private val bold: Typeface,
    private val regular: Typeface,
) : MiscLabel(
    id = "tea_iced_reminder",
    titleEn = "Iced tea reminder",
    titleEs = "Recordatorio de té helado",
    widthIn = 6f,
    heightIn = 4f,
) {
    override val counterRightIn: Float? = 6f - 0.19f
    override val counterBaselineIn: Float? = 3.85f

    private val lines = listOf(
        "Please use two packs",
        "of tea leaves to brew a",
        "full batch of iced tea.",
    )

    private fun inch(v: Float) = v * LabelSpec.DPI

    private fun paint(tf: Typeface, sizePt: Float, align: Paint.Align) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = tf
        textSize = LabelSpec.pt(sizePt)
        color = Color.BLACK
        textAlign = align
    }

    override fun render(number: Int?): MonoBitmap {
        val w = widthDots
        val h = heightDots
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val rightEdge = w - LabelSpec.SIDE_MARGIN

        // Logo, top left.
        val logoX = inch(0.28f)
        val logoY = inch(0.12f)
        c.drawBitmap(logo, logoX, logoY, null)

        // "Reminder:" in bold, centred vertically on the logo, starting just right of it.
        var headSize = 54f
        val headX = inch(1.94f)
        var head = paint(bold, headSize, Paint.Align.LEFT)
        while (headX + head.measureText(HEADLINE) > rightEdge && headSize > 10f) {
            headSize -= 0.5f
            head = paint(bold, headSize, Paint.Align.LEFT)
        }
        val capBounds = Rect()
        head.getTextBounds("H", 0, 1, capBounds)
        val headBaseline = logoY + logo.height / 2f + capBounds.height() / 2f
        c.drawText(HEADLINE, headX, headBaseline, head)

        // Message in regular weight, left aligned with the logo.
        val bodyX = inch(0.28f)
        var bodySize = 39f
        var body = paint(regular, bodySize, Paint.Align.LEFT)
        while (lines.maxOf { bodyX + body.measureText(it) } > rightEdge && bodySize > 8f) {
            bodySize -= 0.5f
            body = paint(regular, bodySize, Paint.Align.LEFT)
        }
        val firstBaseline = inch(2.08f)
        val leading = inch(0.666f)
        lines.forEachIndexed { i, line -> c.drawText(line, bodyX, firstBaseline + i * leading, body) }

        // Position in the batch, small, bottom right.
        if (number != null) {
            c.drawText(number.toString(), inch(counterRightIn!!), inch(counterBaselineIn!!), paint(regular, 11f, Paint.Align.RIGHT))
        }

        return MonoBitmap.from(bmp)
    }

    private companion object {
        const val HEADLINE = "Reminder:"
    }
}


/** Shared drawing helpers for the small fixed labels. */
private fun textPaint(tf: Typeface, sizePt: Float, align: Paint.Align = Paint.Align.CENTER) =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = tf
        textSize = LabelSpec.pt(sizePt)
        color = Color.BLACK
        textAlign = align
    }

private fun capHeight(p: Paint): Float {
    val r = Rect()
    p.getTextBounds("H", 0, 1, r)
    return r.height().toFloat()
}

/**
 * 1.5×1.5 kit label: coffee name in bold (largest size up to 26 pt that fits, on the lines
 * given), and the weight in regular 14 pt along the bottom.
 */
class KitLabel(
    private val name: String,
    private val weight: String,
    private val bold: Typeface,
    private val regular: Typeface,
) : MiscLabel(
    id = "kit_" + name.lowercase().replace(Regex("[^a-z0-9]+"), "_") + "_" + weight.substringBefore(' '),
    titleEn = name.replace('\n', ' '),
    titleEs = name.replace('\n', ' '),
    widthIn = 1.5f,
    heightIn = 1.5f,
) {
    private fun inch(v: Float) = v * LabelSpec.DPI

    override fun render(number: Int?): MonoBitmap {
        val w = widthDots
        val h = heightDots
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val cx = w / 2f
        val maxWidth = w - 2 * inch(SIDE_MARGIN)

        // Weight along the bottom.
        val wp = textPaint(regular, WEIGHT_PT)
        val weightBaseline = inch(WEIGHT_BASELINE)
        c.drawText(weight, cx, weightBaseline, wp)

        // Name: fills the space above the weight, centred on its cap height.
        val lines = name.split('\n')
        val top = inch(TOP_MARGIN)
        val bottom = weightBaseline - capHeight(wp) - inch(GAP)
        var size = NAME_MAX_PT
        var p = textPaint(bold, size)
        fun blockHeight(pp: Paint) = capHeight(pp) + (lines.size - 1) * LEADING * pp.textSize
        while (size > 8f && (lines.any { p.measureText(it) > maxWidth } || blockHeight(p) > bottom - top)) {
            size -= 0.5f
            p = textPaint(bold, size)
        }
        val firstBaseline = top + (bottom - top - blockHeight(p)) / 2f + capHeight(p)
        lines.forEachIndexed { i, line -> c.drawText(line, cx, firstBaseline + i * LEADING * p.textSize, p) }

        return MonoBitmap.from(bmp)
    }

    private companion object {
        const val SIDE_MARGIN = 0.1f
        const val TOP_MARGIN = 0.12f
        const val GAP = 0.12f
        const val WEIGHT_PT = 14f
        const val WEIGHT_BASELINE = 1.32f
        const val NAME_MAX_PT = 26f
        const val LEADING = 1.25f
    }
}

/** 1.5×1.5 box-count label: the number in bold, centred in each of the four quarters. */
class QuadNumberLabel(
    private val count: Int,
    private val bold: Typeface,
) : MiscLabel(
    id = "kit_count_$count",
    titleEn = "Box count $count",
    titleEs = "Cantidad por caja $count",
    widthIn = 1.5f,
    heightIn = 1.5f,
) {
    override fun render(number: Int?): MonoBitmap {
        val w = widthDots
        val h = heightDots
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val p = textPaint(bold, 24f)
        val cap = capHeight(p)
        for (qx in listOf(w / 4f, 3 * w / 4f)) for (qy in listOf(h / 4f, 3 * h / 4f)) {
            c.drawText(count.toString(), qx, qy + cap / 2f, p)
        }
        return MonoBitmap.from(bmp)
    }
}
