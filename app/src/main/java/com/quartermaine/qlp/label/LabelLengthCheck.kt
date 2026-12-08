package com.quartermaine.qlp.label

import kotlin.math.abs

/**
 * Compares the label pitch the printer measured (SBPL DC2+PN) with the label being printed.
 *
 * The CL4NX reports the pitch in dots (203 per inch), measured from the start of one label
 * to the start of the next, so it includes the gap between labels. A 4×6 roll reads about
 * 1254 dots = 6.18": the 6" label plus a ~0.18" gap.
 */
object LabelLengthCheck {

    sealed interface Result {
        /** No usable reading (no reply, sensor off, or nothing measured yet). */
        data object Unknown : Result
        data object Matches : Result
        /** Loaded labels look wrong. [guessInches] is the closest common size, if one fits. */
        data class Mismatch(val reading: Int, val guessInches: Float?) : Result
    }

    private val COMMON_LENGTHS = listOf(1.5f, 2f, 3f, 4f, 6f)
    private const val MAX_GAP = 0.4f      // inches of gap allowed on top of the label length
    private const val SHORT_SLACK = 0.15f // measuring slack below the label length

    private fun fits(pitchInches: Float, labelInches: Float) =
        pitchInches >= labelInches - SHORT_SLACK && pitchInches <= labelInches + MAX_GAP

    fun check(pitchDots: Int?, expectedInches: Float): Result {
        if (pitchDots == null || pitchDots <= 0) return Result.Unknown
        val inches = pitchDots / LabelSpec.DPI.toFloat()
        if (fits(inches, expectedInches)) return Result.Matches
        val guess = COMMON_LENGTHS.filter { fits(inches, it) }.minByOrNull { abs(inches - it) }
        return Result.Mismatch(pitchDots, guess)
    }

    fun formatInches(v: Float): String = if (v % 1f == 0f) v.toInt().toString() else v.toString()
}
