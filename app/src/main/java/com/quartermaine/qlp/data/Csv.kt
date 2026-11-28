package com.quartermaine.qlp.data

/**
 * CSV import/export for the blend list.
 *
 * One name per row, first column. A header row "name" is optional.
 * Line breaks inside a name: type "|" (e.g. "Arabian|Moka-Java"), or use a real line
 * break inside a quoted cell (Alt+Enter in Excel). Exports always use "|".
 */
object Csv {

    fun parseNames(text: String): List<String> {
        val rows = parse(text.removePrefix("﻿"))
        val names = rows.mapNotNull { it.firstOrNull() }
            .map { cell ->
                cell.replace("\r\n", "\n").replace('\r', '\n')
                    .split('|', '\n')
                    .map { it.trim().replace(Regex(" +"), " ") }
                    .filter { it.isNotEmpty() }
                    .joinToString("\n")
            }
            .filter { it.isNotEmpty() }
        return if (names.isNotEmpty() && names.first().equals("name", ignoreCase = true)) names.drop(1) else names
    }

    fun export(names: List<String>): String = buildString {
        append("name\r\n")
        for (n in names) {
            val cell = n.split('\n').joinToString("|")
            append('"').append(cell.replace("\"", "\"\"")).append('"').append("\r\n")
        }
    }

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
