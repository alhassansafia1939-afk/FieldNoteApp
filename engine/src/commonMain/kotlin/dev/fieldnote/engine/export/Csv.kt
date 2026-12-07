package dev.fieldnote.engine.export

/**
 * Minimal RFC 4180 CSV writing: CRLF line endings, and fields quoted when they contain a comma,
 * a quote, a line break or leading/trailing spaces.
 */
public object Csv {
    /** Byte order mark that makes Excel open UTF-8 files with the right encoding. */
    public const val BYTE_ORDER_MARK: String = "﻿"

    /** Escapes one field. */
    public fun escape(field: String): String {
        val needsQuotes = field.any { it == ',' || it == '"' || it == '\n' || it == '\r' } ||
            field.trim() != field
        return if (needsQuotes) "\"" + field.replace("\"", "\"\"") + "\"" else field
    }

    /** Joins escaped fields into one line, without the line ending. */
    public fun row(fields: List<String>): String = fields.joinToString(",") { escape(it) }

    /** Writes a whole document: a header row followed by data rows. */
    public fun document(header: List<String>, rows: List<List<String>>, byteOrderMark: Boolean = true): String {
        val builder = StringBuilder()
        if (byteOrderMark) builder.append(BYTE_ORDER_MARK)
        (listOf(header) + rows).forEach { builder.append(row(it)).append("\r\n") }
        return builder.toString()
    }
}
