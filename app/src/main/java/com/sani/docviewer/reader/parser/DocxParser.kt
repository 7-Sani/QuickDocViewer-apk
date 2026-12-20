package com.sani.docviewer.reader.parser

import android.content.ContentResolver
import android.net.Uri
import android.util.Xml
import com.sani.docviewer.reader.util.Content
import com.sani.docviewer.reader.util.Html
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.Base64
import java.util.zip.ZipInputStream
import org.xmlpull.v1.XmlPullParser

class DocxParser(
    private val xmlParserFactory: () -> XmlPullParser = { Xml.newPullParser() }
) : DocumentParser {
    override fun parse(resolver: ContentResolver, uri: Uri, title: String): ParsedDocument {
        return try {
            val input = resolver.openInputStream(uri) ?: throw DocumentParserException("Unable to open this Word file.")
            input.use { parseStream(it, title) }
        } catch (error: DocumentParserException) {
            throw error
        } catch (error: Exception) {
            throw DocumentParserException("This Word file is corrupt or password protected.", error)
        }
    }

    internal fun parseStream(input: InputStream, title: String): ParsedDocument {
        return try {
            val archive = readEntries(input)
            parseEntries(archive.documentXml, archive.mediaEntries, archive.skippedImages, title)
        } catch (error: DocumentParserException) {
            throw error
        } catch (error: Exception) {
            throw DocumentParserException("This Word file is corrupt or password protected.", error)
        }
    }

    internal fun parseEntries(
        documentXml: ByteArray?,
        mediaEntries: List<ByteArray>,
        skippedImages: Int = 0,
        title: String
    ): ParsedDocument {
        val xmlBytes = documentXml ?: throw DocumentParserException("This Word file is missing its document content.")
        val html = parseDocument(xmlBytes)
        val imageParts = mutableListOf<String>()
        var unsupportedImages = skippedImages
        for (image in mediaEntries) {
            val mime = detectImageMime(image)
            if (mime == null) {
                unsupportedImages++
                continue
            }
            if (imageParts.size >= MAX_IMAGES) {
                unsupportedImages++
                continue
            }
            val encoded = Base64.getEncoder().encodeToString(image)
            imageParts += "<p><img alt=\"Embedded image ${imageParts.size + 1}\" src=\"data:$mime;base64,$encoded\"></p>"
        }
        val note = if (unsupportedImages > 0) {
            val message = if (imageParts.size >= MAX_IMAGES) {
                "Showing the first $MAX_IMAGES embedded images."
            } else {
                "Some embedded images could not be previewed."
            }
            "<p class=\"sheet-note\">$message</p>"
        } else {
            ""
        }
        return ParsedDocument(title, DocumentType.DOCX, html = Html.document(html + imageParts.joinToString("") + note))
    }

    private data class ArchiveData(
        val documentXml: ByteArray?,
        val mediaEntries: List<ByteArray>,
        val skippedImages: Int
    )

    private fun readEntries(input: InputStream): ArchiveData {
        var documentXml: ByteArray? = null
        val mediaEntries = mutableListOf<ByteArray>()
        var skippedImages = 0
        var totalBytes = 0
        var mediaBytes = 0
        var entryCount = 0

        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entryCount++
                if (entryCount > Content.MAX_ZIP_ENTRIES) {
                    throw DocumentParserException("This Word file has too many embedded items to preview safely.")
                }
                val name = entry.name
                try {
                    if (entry.isDirectory || name.contains("..")) continue
                    if (name == DOCUMENT_XML_PATH && documentXml == null) {
                        val remaining = Content.MAX_ARCHIVE_BYTES - totalBytes
                        val data = try {
                            Content.readLimited(zip, remaining)
                        } catch (error: IllegalArgumentException) {
                            throw DocumentParserException("This Word file is too large to preview safely.", error)
                        }
                        totalBytes += data.size
                        documentXml = data
                    } else if (name.startsWith("word/media/") && isSupportedMediaExtension(name)) {
                        if (mediaEntries.size >= MAX_IMAGES) {
                            skippedImages++
                            continue
                        }
                        val remaining = minOf(
                            MAX_SINGLE_IMAGE_BYTES,
                            MAX_MEDIA_TOTAL_BYTES - mediaBytes,
                            Content.MAX_ARCHIVE_BYTES - totalBytes
                        )
                        if (remaining <= 0) {
                            skippedImages++
                            continue
                        }
                        val data = try {
                            Content.readLimited(zip, remaining)
                        } catch (_: IllegalArgumentException) {
                            skippedImages++
                            continue
                        }
                        totalBytes += data.size
                        mediaBytes += data.size
                        mediaEntries += data
                    } else if (name.startsWith("word/media/")) {
                        skippedImages++
                    }
                } finally {
                    zip.closeEntry()
                }
            }
        }
        return ArchiveData(documentXml, mediaEntries, skippedImages)
    }

    private fun parseDocument(bytes: ByteArray): String {
        val parser = newSafeParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        val output = StringBuilder()
        var pDepth = 0
        var tblDepth = 0
        var trDepth = 0
        var tcDepth = 0
        var inRun = false
        var inRunProps = false
        var runBold = false
        var runItalic = false
        var runUnderline = false
        var runStylesOpen = false
        var openBold = false
        var openItalic = false
        var openUnderline = false

        fun openRunStylesIfNeeded() {
            if (runStylesOpen) return
            if (runBold) { output.append("<strong>"); openBold = true }
            if (runItalic) { output.append("<em>"); openItalic = true }
            if (runUnderline) { output.append("<u>"); openUnderline = true }
            runStylesOpen = true
        }

        fun closeRunStyles() {
            if (openUnderline) { output.append("</u>"); openUnderline = false }
            if (openItalic) { output.append("</em>"); openItalic = false }
            if (openBold) { output.append("</strong>"); openBold = false }
            runStylesOpen = false
        }

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "p" -> {
                        output.append("<p>")
                        pDepth++
                    }
                    "tbl" -> {
                        output.append("<div class=\"table-wrap\"><table>")
                        tblDepth++
                    }
                    "tr" -> {
                        output.append("<tr>")
                        trDepth++
                    }
                    "tc" -> {
                        output.append("<td>")
                        tcDepth++
                    }
                    "r" -> {
                        closeRunStyles()
                        inRun = true
                        inRunProps = false
                        runBold = false
                        runItalic = false
                        runUnderline = false
                    }
                    "rPr" -> if (inRun) inRunProps = true
                    "b" -> if (inRun && inRunProps) runBold = isOnOffEnabled(attributeValue(parser, "val"))
                    "i" -> if (inRun && inRunProps) runItalic = isOnOffEnabled(attributeValue(parser, "val"))
                    "u" -> if (inRun && inRunProps) {
                        val value = attributeValue(parser, "val")
                        runUnderline = !value.equals("none", ignoreCase = true)
                    }
                    "br" -> {
                        if (inRun) openRunStylesIfNeeded()
                        output.append("<br>")
                    }
                    "tab" -> {
                        if (inRun) openRunStylesIfNeeded()
                        output.append("&nbsp;&nbsp;&nbsp;&nbsp;")
                    }
                    "t" -> {
                        val text = parser.nextText()
                        if (text.isNotEmpty()) {
                            if (inRun) openRunStylesIfNeeded()
                            output.append(Html.escape(text))
                        }
                    }
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "rPr" -> if (inRun) inRunProps = false
                    "r" -> {
                        closeRunStyles()
                        inRun = false
                        inRunProps = false
                        runBold = false
                        runItalic = false
                        runUnderline = false
                    }
                    "p" -> if (pDepth > 0) {
                        closeRunStyles()
                        output.append("</p>")
                        pDepth--
                    }
                    "tc" -> if (tcDepth > 0) {
                        output.append("</td>")
                        tcDepth--
                    }
                    "tr" -> if (trDepth > 0) {
                        output.append("</tr>")
                        trDepth--
                    }
                    "tbl" -> if (tblDepth > 0) {
                        output.append("</table></div>")
                        tblDepth--
                    }
                }
            }
            event = parser.next()
        }
        closeRunStyles()
        while (pDepth-- > 0) output.append("</p>")
        while (tcDepth-- > 0) output.append("</td>")
        while (trDepth-- > 0) output.append("</tr>")
        while (tblDepth-- > 0) output.append("</table></div>")
        return output.toString()
    }

    private fun newSafeParser(): XmlPullParser {
        return xmlParserFactory().apply {
            runCatching { setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true) }
            runCatching { setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
            runCatching { setFeature(XmlPullParser.FEATURE_VALIDATION, false) }
        }
    }

    private fun isOnOffEnabled(value: String?): Boolean {
        if (value == null) return true
        return !value.equals("0", ignoreCase = true) &&
            !value.equals("false", ignoreCase = true) &&
            !value.equals("off", ignoreCase = true)
    }

    private fun isSupportedMediaExtension(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext == "png" || ext == "jpg" || ext == "jpeg" || ext == "gif" || ext == "webp" || ext == "bmp"
    }

    private fun detectImageMime(bytes: ByteArray): String? {
        return when {
            bytes.size >= 8 &&
                bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() &&
                bytes[4] == 0x0D.toByte() && bytes[5] == 0x0A.toByte() &&
                bytes[6] == 0x1A.toByte() && bytes[7] == 0x0A.toByte() -> "image/png"
            bytes.size >= 3 &&
                bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte() -> "image/jpeg"
            bytes.size >= 6 &&
                bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte() &&
                bytes[3] == '8'.code.toByte() && (bytes[4] == '7'.code.toByte() || bytes[4] == '9'.code.toByte()) &&
                bytes[5] == 'a'.code.toByte() -> "image/gif"
            bytes.size >= 12 &&
                bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte() -> "image/webp"
            bytes.size >= 2 && bytes[0] == 'B'.code.toByte() && bytes[1] == 'M'.code.toByte() -> "image/bmp"
            else -> null
        }
    }

    private fun attributeValue(parser: XmlPullParser, name: String): String? {
        return parser.getAttributeValue(MAIN_NAMESPACE, name) ?: parser.getAttributeValue(null, name)
    }

    private companion object {
        const val DOCUMENT_XML_PATH = "word/document.xml"
        const val MAIN_NAMESPACE = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
        const val MAX_IMAGES = 6
        const val MAX_SINGLE_IMAGE_BYTES = 5 * 1024 * 1024
        const val MAX_MEDIA_TOTAL_BYTES = 18 * 1024 * 1024
    }
}
