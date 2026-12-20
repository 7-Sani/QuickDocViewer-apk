package com.sani.docviewer.reader

import com.sani.docviewer.reader.parser.DocumentType
import com.sani.docviewer.reader.util.Content
import com.sani.docviewer.reader.util.Html
import java.io.ByteArrayInputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UtilAndTypeTest {
    @Test
    fun recognizesCsvMimeAliases() {
        assertEquals(DocumentType.CSV, DocumentType.from("file", "text/csv"))
        assertEquals(DocumentType.CSV, DocumentType.from("file", "text/comma-separated-values"))
        assertEquals(DocumentType.CSV, DocumentType.from("file", "application/csv"))
        assertEquals(DocumentType.UNKNOWN, DocumentType.from("file", "application/octet-stream"))
    }

    @Test
    fun escapesAndAppliesThemeToHtml() {
        assertEquals("&lt;a href=&quot;x&quot;&gt;&#39;&amp;", Html.escape("<a href=\"x\">'&"))
        val light = Html.document("<p>Hi</p>")
        assertTrue(light.contains("Content-Security-Policy"))
        assertTrue(Html.applyTheme(light, darkMode = true).contains("<html data-theme=\"dark\">"))
        assertTrue(Html.applyTheme(light, darkMode = false).contains("<html data-theme=\"light\">"))
    }

    @Test
    fun readLimitedEnforcesBounds() {
        val data = byteArrayOf(1, 2, 3, 4)
        assertEquals(4, Content.readLimited(ByteArrayInputStream(data), 4).size)
        var threw = false
        try {
            Content.readLimited(ByteArrayInputStream(data), 3)
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun samplePdfHasAccurateStreamLength() {
        val candidates = listOf(File("../sample-files/sample.pdf"), File("sample-files/sample.pdf"))
        val pdfText = candidates.first { it.exists() }.readText(Charsets.US_ASCII)
        val lengthMatch = Regex("/Length\\s+(\\d+)").find(pdfText)
        val declared = lengthMatch!!.groupValues[1].toInt()
        val streamStart = pdfText.indexOf("stream\n") + "stream\n".length
        val streamEnd = pdfText.indexOf("\nendstream")
        assertEquals(streamEnd - streamStart, declared)
    }
}
