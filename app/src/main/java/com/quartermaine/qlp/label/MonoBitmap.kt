package com.quartermaine.qlp.label

import android.graphics.Bitmap
import android.graphics.Color

/** Label geometry for the CL4NX at 203 dpi. */
object LabelSpec {
    const val DPI = 203
    const val WIDTH_4X6 = 812   // 4" at 203 dpi
    const val HEIGHT_4X6 = 1218 // 6" at 203 dpi
    const val SIDE_MARGIN = 0.12f * DPI

    /** Converts typographic points (1/72") to printer dots. */
    fun pt(points: Float): Float = points * DPI / 72f
}

/**
 * A 1-bit image laid out the way the printer wants it: rows of bytes,
 * most significant bit = leftmost dot, 1 = black.
 */
class MonoBitmap(val width: Int, val height: Int) {
    val bytesPerRow = (width + 7) / 8
    val data = ByteArray(bytesPerRow * height)

    fun isBlack(x: Int, y: Int): Boolean {
        val b = data[y * bytesPerRow + x / 8].toInt()
        return b and (0x80 ushr (x % 8)) != 0
    }

    fun setBlack(x: Int, y: Int) {
        val i = y * bytesPerRow + x / 8
        data[i] = (data[i].toInt() or (0x80 ushr (x % 8))).toByte()
    }

    fun rowHasInk(y: Int): Boolean {
        val start = y * bytesPerRow
        for (i in start until start + bytesPerRow) if (data[i].toInt() != 0) return true
        return false
    }

    /**
     * Turned a quarter turn. Used when a label is fed through the printer sideways
     * (e.g. a 3×2 label fed 2" wide): the design is drawn upright, then rotated to match.
     */
    fun rotated90(clockwise: Boolean): MonoBitmap {
        val out = MonoBitmap(height, width)
        for (y in 0 until height) for (x in 0 until width) {
            if (!isBlack(x, y)) continue
            if (clockwise) out.setBlack(height - 1 - y, x) else out.setBlack(y, width - 1 - x)
        }
        return out
    }

    /** Black-and-white ARGB copy for on-screen preview and for drawing onto a canvas. */
    fun toBitmap(): Bitmap {
        val pixels = IntArray(width * height)
        for (y in 0 until height) for (x in 0 until width) {
            pixels[y * width + x] = if (isBlack(x, y)) Color.BLACK else Color.WHITE
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    companion object {
        /** Thresholds any bitmap: transparent or light pixels become white, dark pixels black. */
        fun from(bitmap: Bitmap): MonoBitmap {
            val w = bitmap.width
            val h = bitmap.height
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            val mono = MonoBitmap(w, h)
            for (y in 0 until h) for (x in 0 until w) {
                val p = pixels[y * w + x]
                val a = p ushr 24
                if (a < 128) continue
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val lum = (299 * r + 587 * g + 114 * b) / 1000
                if (lum < 128) mono.setBlack(x, y)
            }
            return mono
        }
    }
}
