package com.quartermaine.qlp.label

/**
 * Positions (in dots) measured from the label background artwork, so the app adapts
 * automatically when a new template is exported from Illustrator.
 *
 * - [logoBottom]: lowest row of the logo (top of the blend-name area)
 * - [sellByTop]: top of the "Sell by:" text (bottom of the blend-name area)
 * - [sellByBaseline]: baseline of "Sell by:" (the date sits on this line)
 * - [colonRight]: right edge of the colon in "Sell by:"
 */
data class TemplateLayout(
    val logoBottom: Int,
    val sellByTop: Int,
    val sellByBaseline: Int,
    val colonRight: Int,
) {
    companion object {
        /**
         * Finds the layout by looking at where the ink is:
         * the tallest empty gap is the blend-name area; the line of text right below it is
         * "Sell by:"; its rightmost mark is the colon, whose lower dot sits on the baseline.
         * Returns null if the artwork doesn't look like that.
         */
        fun measure(img: MonoBitmap): TemplateLayout? {
            val bands = mutableListOf<IntRange>()
            var y = 0
            while (y < img.height) {
                if (img.rowHasInk(y)) {
                    val start = y
                    while (y < img.height && img.rowHasInk(y)) y++
                    bands.add(start until y)
                } else y++
            }
            if (bands.size < 2) return null

            var bestGap = -1
            var bestIndex = -1
            for (i in 0 until bands.size - 1) {
                val gap = bands[i + 1].first - bands[i].last
                if (gap > bestGap) { bestGap = gap; bestIndex = i }
            }
            val logoBottom = bands[bestIndex].last
            val sellBy = bands[bestIndex + 1]

            fun columnHasInk(x: Int): Boolean {
                for (yy in sellBy) if (img.isBlack(x, yy)) return true
                return false
            }

            var colonRight = -1
            for (x in img.width - 1 downTo 0) if (columnHasInk(x)) { colonRight = x; break }
            if (colonRight < 0) return null
            var colonLeft = colonRight
            while (colonLeft > 0 && columnHasInk(colonLeft - 1)) colonLeft--

            var lowest = -1
            for (yy in sellBy) for (x in colonLeft..colonRight) if (img.isBlack(x, yy)) lowest = yy
            if (lowest < 0) return null

            return TemplateLayout(
                logoBottom = logoBottom,
                sellByTop = sellBy.first,
                sellByBaseline = lowest + 1,
                colonRight = colonRight,
            )
        }
    }
}
