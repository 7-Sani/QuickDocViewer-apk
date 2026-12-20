package com.sani.docviewer.reader.parser

import android.content.ContentResolver
import android.net.Uri
import android.util.Xml
import com.sani.docviewer.reader.util.Content
import com.sani.docviewer.reader.util.Html
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import org.xmlpull.v1.XmlPullParser

class XlsxParser(
    private val xmlParserFactory: () -> XmlPullParser = { Xml.newPullParser() }
) : DocumentParser {
    override fun parse(resolver: ContentResolver, uri: Uri, title: String): ParsedDocument {
        return try {
            val input = resolver.openInputStream(uri) ?: throw DocumentParserException("Unable to open this spreadsheet.")
            input.use { parseStream(it, title) }
        } catch (error: DocumentParserException) {
            throw error
        } catch (error: Exception) {
            throw DocumentParserException("This spreadsheet is corrupt or password protected.", error)
        }
    }

    internal fun parseStream(input: InputStream, title: String): ParsedDocument {
        return try {
            val entries = readEntries(input)
            parseEntries(entries, title)
        } catch (error: DocumentParserException) {
            throw error
        } catch (error: Exception) {
            throw DocumentParserException("This spreadsheet is corrupt or password protected.", error)
        }
    }

    internal fun parseEntries(entries: Map<String, ByteArray>, title: String): ParsedDocument {
        val sharedStrings = parseSharedStrings(entries[SHARED_STRINGS_PATH])
        val relationships = parseRelationships(entries[WORKBOOK_RELS_PATH])
        val workbookSheets = parseWorkbookSheets(entries[WORKBOOK_PATH])
        val availableSheets = entries.keys
            .filter { it.startsWith("xl/worksheets/") && it.endsWith(".xml") }
            .sortedWith(compareBy<String> { sheetOrderKey(it) }.thenBy { it })

        val resolvedSheets = mutableListOf<Pair<String, String>>()
        if (workbookSheets.isNotEmpty()) {
            workbookSheets.forEachIndexed { index, sheet ->
                val targetPath = sheet.relationId?.let { relationships[it] }
                val path = when {
                    targetPath != null && entries.containsKey(targetPath) -> targetPath
                    targetPath == null -> availableSheets.getOrNull(index)
                    else -> null
                }
                if (path != null) {
                    resolvedSheets += sheet.name to path
                }
            }
        }
        if (resolvedSheets.isEmpty()) {
            availableSheets.forEachIndexed { index, path ->
                val name = workbookSheets.getOrNull(index)?.name ?: "Sheet ${index + 1}"
                resolvedSheets += name to path
            }
        }
        if (resolvedSheets.isEmpty()) throw DocumentParserException("This spreadsheet does not contain any sheets.")

        val sections = resolvedSheets.map { (name, path) ->
            NamedSection(name, sheetHtml(entries.getValue(path), sharedStrings))
        }
        return ParsedDocument(title, DocumentType.XLSX, sections = sections)
    }

    private data class WorkbookSheet(val name: String, val relationId: String?)

    private data class ParsedSheet(
        val rows: List<List<String>>,
        val truncatedRows: Boolean,
        val truncatedColumns: Boolean
    )

    private fun readEntries(input: InputStream): Map<String, ByteArray> {
        val entries = mutableMapOf<String, ByteArray>()
        var total = 0
        var entryCount = 0
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entryCount++
                if (entryCount > Content.MAX_ZIP_ENTRIES) {
                    throw DocumentParserException("This spreadsheet has too many embedded items to preview safely.")
                }
                val name = entry.name
                try {
                    if (entry.isDirectory || name.contains("..")) continue
                    val needed = name == WORKBOOK_PATH ||
                        name == WORKBOOK_RELS_PATH ||
                        name == SHARED_STRINGS_PATH ||
                        (name.startsWith("xl/worksheets/") && name.endsWith(".xml"))
                    if (!needed || entries.containsKey(name)) continue
                    val remaining = Content.MAX_ARCHIVE_BYTES - total
                    val data = try {
                        Content.readLimited(zip, remaining)
                    } catch (error: IllegalArgumentException) {
                        throw DocumentParserException("This spreadsheet is too large to preview safely.", error)
                    }
                    total += data.size
                    entries[name] = data
                } finally {
                    zip.closeEntry()
                }
            }
        }
        return entries
    }

    private fun parseRelationships(bytes: ByteArray?): Map<String, String> {
        if (bytes == null) return emptyMap()
        val parser = newSafeParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        val map = mutableMapOf<String, String>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "Relationship") {
                val id = parser.getAttributeValue(null, "Id")
                val target = parser.getAttributeValue(null, "Target")
                if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
                    resolveWorkbookTarget(target)?.let { map[id] = it }
                }
            }
            event = parser.next()
        }
        return map
    }

    private fun resolveWorkbookTarget(target: String): String? {
        val cleaned = target.replace('\\', '/')
        val raw = if (cleaned.startsWith("/")) cleaned.removePrefix("/") else "xl/$cleaned"
        val parts = mutableListOf<String>()
        for (segment in raw.split('/')) {
            when {
                segment.isEmpty() || segment == "." -> Unit
                segment == ".." -> if (parts.isEmpty()) return null else parts.removeAt(parts.lastIndex)
                else -> parts.add(segment)
            }
        }
        val resolved = parts.joinToString("/")
        return resolved.takeIf { it.startsWith("xl/") && it.endsWith(".xml") }
    }

    private fun parseWorkbookSheets(bytes: ByteArray?): List<WorkbookSheet> {
        if (bytes == null) return emptyList()
        val parser = newSafeParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        val sheets = mutableListOf<WorkbookSheet>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "sheet") {
                val name = parser.getAttributeValue(null, "name") ?: "Sheet ${sheets.size + 1}"
                val relationId = parser.getAttributeValue(OFFICE_RELS_NAMESPACE, "id")
                    ?: parser.getAttributeValue(null, "r:id")
                sheets += WorkbookSheet(name, relationId)
            }
            event = parser.next()
        }
        return sheets
    }

    private fun parseSharedStrings(bytes: ByteArray?): List<String> {
        if (bytes == null) return emptyList()
        val parser = newSafeParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        val result = mutableListOf<String>()
        var current = StringBuilder()
        var inSi = false
        var phoneticDepth = 0
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "si" -> {
                        current = StringBuilder()
                        inSi = true
                        phoneticDepth = 0
                    }
                    "rPh" -> if (inSi) phoneticDepth++
                    "t" -> if (inSi && phoneticDepth == 0) current.append(parser.nextText())
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "rPh" -> if (phoneticDepth > 0) phoneticDepth--
                    "si" -> if (inSi) {
                        result += current.toString()
                        inSi = false
                        phoneticDepth = 0
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun sheetHtml(bytes: ByteArray, sharedStrings: List<String>): String {
        val parsed = parseRows(bytes, sharedStrings)
        if (parsed.rows.isEmpty()) return Html.document("<p>No rows found.</p>")
        val width = (parsed.rows.maxOfOrNull { it.size } ?: 0).coerceAtMost(MAX_COLUMNS)
        if (width == 0) return Html.document("<p>No rows found.</p>")
        val header = (0 until width).joinToString("") { "<th>${columnName(it)}</th>" }
        val body = parsed.rows.joinToString("") { row ->
            "<tr>" + (0 until width).joinToString("") { index -> "<td>${Html.escape(row.getOrNull(index).orEmpty())}</td>" } + "</tr>"
        }
        val notes = buildList {
            if (parsed.truncatedRows) add("Showing the first $MAX_ROWS rows")
            if (parsed.truncatedColumns) add("first $MAX_COLUMNS columns")
        }
        val noteHtml = if (notes.isNotEmpty()) {
            "<p class=\"sheet-note\">${notes.joinToString(" and ")} for a lightweight preview.</p>"
        } else {
            ""
        }
        return Html.document("$noteHtml<div class=\"table-wrap\"><table><thead><tr>$header</tr></thead><tbody>$body</tbody></table></div>")
    }

    private fun parseRows(bytes: ByteArray, sharedStrings: List<String>): ParsedSheet {
        val parser = newSafeParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        val rows = mutableListOf<MutableList<String>>()
        var row: MutableList<String>? = null
        var cellReference = ""
        var cellType = ""
        val value = StringBuilder()
        var inValue = false
        var inInlineString = false
        var phoneticDepth = 0
        var nextColumnIndex = 0
        var truncatedRows = false
        var truncatedColumns = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> {
                        if (rows.size >= MAX_ROWS) {
                            truncatedRows = true
                            break
                        }
                        row = mutableListOf()
                        nextColumnIndex = 0
                    }
                    "c" -> {
                        cellReference = parser.getAttributeValue(null, "r").orEmpty()
                        cellType = parser.getAttributeValue(null, "t").orEmpty()
                        value.setLength(0)
                        inValue = false
                        inInlineString = false
                        phoneticDepth = 0
                    }
                    "is" -> inInlineString = true
                    "rPh" -> if (inInlineString) phoneticDepth++
                    "v" -> inValue = true
                    "t" -> if (inInlineString && phoneticDepth == 0) {
                        value.append(parser.nextText())
                    }
                }
                XmlPullParser.TEXT -> if (inValue) value.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v" -> inValue = false
                    "is" -> inInlineString = false
                    "rPh" -> if (phoneticDepth > 0) phoneticDepth--
                    "c" -> {
                        val target = row ?: mutableListOf<String>().also { row = it }
                        val column = columnIndex(cellReference) ?: nextColumnIndex
                        nextColumnIndex = (column + 1).coerceAtLeast(0)
                        if (column >= MAX_COLUMNS) {
                            truncatedColumns = true
                        } else if (column >= 0) {
                            while (target.size <= column) target += ""
                            val raw = value.toString()
                            target[column] = when (cellType) {
                                "s" -> if (raw.isEmpty()) "" else sharedStrings.getOrNull(raw.toIntOrNull() ?: -1).orEmpty()
                                "b" -> when (raw) {
                                    "1" -> "TRUE"
                                    "0" -> "FALSE"
                                    else -> raw
                                }
                                else -> raw
                            }
                        }
                        value.setLength(0)
                    }
                    "row" -> {
                        row?.let { rows += it }
                        row = null
                    }
                }
            }
            if (truncatedRows) break
            event = parser.next()
        }
        return ParsedSheet(rows, truncatedRows, truncatedColumns)
    }

    private fun newSafeParser(): XmlPullParser {
        return xmlParserFactory().apply {
            runCatching { setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true) }
            runCatching { setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
            runCatching { setFeature(XmlPullParser.FEATURE_VALIDATION, false) }
        }
    }

    private fun sheetOrderKey(path: String): Int {
        val match = SHEET_NUMBER_REGEX.find(path) ?: return Int.MAX_VALUE
        return match.groupValues[1].toIntOrNull() ?: Int.MAX_VALUE
    }

    private fun columnIndex(reference: String): Int? {
        val letters = reference.takeWhile { it in 'A'..'Z' || it in 'a'..'z' }
        if (letters.isEmpty()) return null
        var result = 0
        for (character in letters) {
            val digit = character.uppercaseChar().code - 'A'.code + 1
            if (result > (Int.MAX_VALUE - digit) / 26) return MAX_COLUMNS
            result = result * 26 + digit
        }
        return result - 1
    }

    private fun columnName(index: Int): String {
        var number = index + 1
        val output = StringBuilder()
        while (number > 0) {
            val remainder = (number - 1) % 26
            output.append(('A'.code + remainder).toChar())
            number = (number - 1) / 26
        }
        return output.reverse().toString()
    }

    private companion object {
        const val WORKBOOK_PATH = "xl/workbook.xml"
        const val WORKBOOK_RELS_PATH = "xl/_rels/workbook.xml.rels"
        const val SHARED_STRINGS_PATH = "xl/sharedStrings.xml"
        const val OFFICE_RELS_NAMESPACE = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        val SHEET_NUMBER_REGEX = Regex("^xl/worksheets/sheet(\\d+)\\.xml$")
        const val MAX_ROWS = 250
        const val MAX_COLUMNS = 40
    }
}
