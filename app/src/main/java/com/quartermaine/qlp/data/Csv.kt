package com.quartermaine.qlp.data

/** One row of an imported CSV: the name, and an optional fixed font size (null = automatic). */
data class CsvEntry(val name: String, val sizePt: Float?)

/**
 * CSV import/export for the blend list.
 *
 * Columns: name, size. A header row is optional. "size" is optional too: leave it blank
 * for automatic sizing, or give a point size (30-80) to fix the size.
 * Line breaks inside a name: type "|" (e.g. "Arabian|Moka-Java"), or use a real line
 * break inside a quoted cell (Alt+Enter in Excel). Exports always use "|".
 */
object Csv {

    fun parseEntries(text: String): List<CsvEntry> {
        val rows = parse(text.removePrefix("\uFEFF"))
        val entries = rows.mapNotNull { row ->
            val cell = row.firstOrNull() ?: return@mapNotNull null
            val name = cell.replace("\r\n", "\n").replace('\r', '\n')
                .split('|', '\n')
                .map { it.trim().replace(Regex(" +"), " ") }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
            if (name.isEmpty()) return@mapNotNull null
            val size = row.getOrNull(1)?.trim()?.removeSuffix("pt")?.trim()?.toFloatOrNull()
            CsvEntry(name, size)
        }
        return if (entries.isNotEmpty() && entries.first().name.equals("name", ignoreCase = true)) entries.drop(1) else entries
    }

    fun export(blends: List<Blend>): String = buildString {
        append("name,size\r\n")
        for (b in blends) {
            val cell = b.name.split('\n').joinToString("|")
            append('"').append(cell.replace("\"", "\"\"")).append('"').append(',')
            if (b.sizePt != null) append(formatSize(b.sizePt))
            append("\r\n")
        }
    }

    private fun formatSize(v: Float): String =
        if (v % 1f == 0f) v.toInt().toString() else String.format(java.util.Locale.US, "%.1f", v)

    /** RFC 4180 parser: quoted fields, doubled quotes, line breaks inside quotes. */
    private fun parse(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { field.append('"'); i++ }
                    else inQuotes = false
                } else field.append(c)
            } else when (c) {
                '"' -> inQuotes = true
                ',' -> { row.add(field.toString()); field.clear() }
                '\r' -> {}
                '\n' -> { row.add(field.toString()); field.clear(); rows.add(row); row = mutableListOf() }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) { row.add(field.toString()); rows.add(row) }
        return rows
    }
}
