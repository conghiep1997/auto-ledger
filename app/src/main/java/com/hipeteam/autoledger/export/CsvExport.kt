package com.hipeteam.autoledger.export

object CsvExport {
    fun cell(value: String): String {
        val safe = if (value.trimStart().firstOrNull() in listOf('=', '+', '-', '@') ||
            value.startsWith("\t") || value.startsWith("\r")) "'" + value else value
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }
    fun row(values: List<String>) = values.joinToString(",", transform = ::cell) + "\r\n"
}
