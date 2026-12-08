package com.quartermaine.qlp.label

import kotlin.math.abs

/**
 * Compares the label length the printer measured (SBPL DC2+PN) with the length the
 * label being printed needs.
 *
 * The reply is read as dots (203 per inch). In case the printer reports in tenths of a
 * millimetre or millimetres instead, those readings are accepted too: the label sizes in
 * use (1.5", 2", 3", 6") are far enough apart that the readings can't be confused.
 */
object LabelLengthCheck {

    sealed interface Result {
        /** No usable reading (no reply, sensor off, or nothing measured yet). */
        data object Unknown : Result
        data object Matches : Result
        /** Loaded labels look wrong. [guessInches] is the closest common size, if one fits. */
        data class Mismatch(val reading: Int, val guessInches: Float?) : Result
    }

    private val UNITS_PER_INCH = listOf(203f, 254f, 25.4f) // dots, 0.1 mm, mm
    private val COMMON_LENGTHS = listOf(1.5f, 2f, 3f, 4f, 6f)
    private const val TOLERANCE = 0.08f

    fun check(reading: Int?, expectedInches: Float): Result {
        if (reading == null || reading <= 0) return Result.Unknown
        if (UNITS_PER_INCH.any { abs(reading / it - expectedInches) / expectedInches <= TOLERANCE }) {
            return Result.Matches
        }
        var best: Float? = null
        var bestErr = 0.05f
        for (u in UNITS_PER_INCH) for (k in COMMON_LENGTHS) {
            val err = abs(reading / u - k) / k
            if (err < bestErr) { bestErr = err; best = k }
        }
        return Result.Mismatch(reading, best)
    }

    fun formatInches(v: Float): String = if (v % 1f == 0f) v.toInt().toString() else v.toString()
}
