package com.sani.docviewer.reader.parser

import android.content.ContentResolver
import android.net.Uri
import com.sani.docviewer.reader.util.Content
import com.sani.docviewer.reader.util.Html

class TextParser : DocumentParser {
    override fun parse(resolver: ContentResolver, uri: Uri, title: String): ParsedDocument {
        return parse(resolver, uri, title, DocumentType.from(title, null))
    }

    override fun parse(resolver: ContentResolver, uri: Uri, title: String, type: DocumentType): ParsedDocument {
        return try {
            val bytes = Content.readLimited(resolver, uri, Content.MAX_TEXT_BYTES)
            parseBytes(bytes, title, type)
        } catch (error: IllegalArgumentException) {
            throw DocumentParserException("This text file is too large for a safe preview.", error)
        } catch (error: Exception) {
            throw DocumentParserException("This text file could not be read.", error)
        }
    }

    internal fun parseBytes(bytes: ByteArray, title: String, type: DocumentType): ParsedDocument {
        val text = decode(bytes)
        val isCsv = type == DocumentType.CSV || (type != DocumentType.TXT && title.substringAfterLast('.', "").equals("csv", ignoreCase = true))
        return if (isCsv) {
            ParsedDocument(title, DocumentType.CSV, text = text, html = Html.document(csvTable(text)))
        } else {
            ParsedDocument(title, DocumentType.TXT, text = text)
        }
    }

    private fun decode(bytes: ByteArray): String {
        return when {
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
                String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            else -> String(bytes, Charsets.UTF_8)
        }
    }

    private data class ParsedCsv(
        val rows: List<List<String>>,
        val truncatedRows: Boolean,
        val truncatedColumns: Boolean
    )

    private fun csvTable(text: String): String {
        val parsed = parseCsv(text)
        if (parsed.rows.isEmpty()) return "<p>No rows found.</p>"
        val width = (parsed.rows.maxOfOrNull { it.size } ?: 0).coerceAtMost(MAX_CSV_COLUMNS)
        if (width == 0) return "<p>No rows found.</p>"
        val headerRow = parsed.rows.first()
        val header = (0 until width).joinToString("") { "<th>${Html.escape(headerRow.getOrNull(it).orEmpty())}</th>" }
        val body = parsed.rows.drop(1).joinToString("") { row ->
            "<tr>" + (0 until width).joinToString("") { "<td>${Html.escape(row.getOrNull(it).orEmpty())}</td>" } + "</tr>"
        }
        val notes = buildList {
            if (parsed.truncatedRows) add("Showing the first $MAX_CSV_ROWS rows")
            if (parsed.truncatedColumns) add("first $MAX_CSV_COLUMNS columns")
        }
        val noteHtml = if (notes.isNotEmpty()) {
            "<p class=\"sheet-note\">${notes.joinToString(" and ")} for a lightweight preview.</p>"
        } else {
            ""
        }
        return "$noteHtml<div class=\"table-wrap\"><table><thead><tr>$header</tr></thead><tbody>$body</tbody></table></div>"
    }

    private fun parseCsv(text: String): ParsedCsv {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var truncatedRows = false
        var truncatedColumns = false
        var index = 0

        fun commitField() {
            if (currentRow.size < MAX_CSV_COLUMNS) {
                currentRow += field.toString().trim()
            } else {
                truncatedColumns = true
            }
            field.setLength(0)
        }

        fun commitRow() {
            val hasContent = currentRow.any { it.isNotEmpty() }
            if (hasContent) {
                if (rows.size >= MAX_CSV_ROWS) {
                    truncatedRows = true
                } else {
                    rows += currentRow.toList()
                }
            }
            currentRow.clear()
        }

        while (index < text.length && !truncatedRows) {
            val ch = text[index]
            when {
                ch == '"' -> {
                    if (quoted && index + 1 < text.length && text[index + 1] == '"') {
                        field.append('"')
                        index++
                    } else {
                        quoted = !quoted
                    }
                }
                ch == ',' && !quoted -> commitField()
                (ch == '\n' || ch == '\r') && !quoted -> {
                    if (ch == '\r' && index + 1 < text.length && text[index + 1] == '\n') index++
                    commitField()
                    commitRow()
                }
                else -> field.append(ch)
            }
            index++
        }

        if (!truncatedRows && (field.isNotEmpty() || currentRow.isNotEmpty())) {
            commitField()
            commitRow()
        }
        return ParsedCsv(rows, truncatedRows, truncatedColumns)
    }

    private companion object {
        const val MAX_CSV_ROWS = 500
        const val MAX_CSV_COLUMNS = 40
    }
}
