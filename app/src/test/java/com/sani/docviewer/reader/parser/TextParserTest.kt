package com.sani.docviewer.reader.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextParserTest {
    private val parser = TextParser()

    @Test
    fun parsesExtensionlessCsvUsingResolvedDocumentType() {
        val bytes = "\uFEFFName,Role\n\"Ada, Lovelace\",\"Research\nLead\"".toByteArray(Charsets.UTF_8)
        val parsed = parser.parseBytes(bytes, "download", DocumentType.CSV)
        assertEquals(DocumentType.CSV, parsed.type)
        val html = parsed.html.orEmpty()
        assertNotNull(parsed.html)
        assertFalse(html.contains("\uFEFF"))
        assertTrue(html.contains("<th>Name</th><th>Role</th>"))
        assertTrue(html.contains("<td>Ada, Lovelace</td>"))
        assertTrue(html.contains("<td>Research\nLead</td>"))
    }

    @Test
    fun handlesCsvEscapedQuotesAndRowTruncationNote() {
        val csv = buildString {
            appendLine("ColA,ColB")
            for (i in 1..520) {
                appendLine("\"Item \"\"$i\"\"\",Val$i")
            }
        }
        val html = parser.parseBytes(csv.toByteArray(Charsets.UTF_8), "big.csv", DocumentType.CSV).html.orEmpty()
        assertTrue(html.contains("Item &quot;1&quot;"))
        assertTrue(html.contains("Showing the first 500 rows"))
    }

    @Test
    fun decodesUtf16LeAndUtf16Be() {
        val leBytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "Hello".toByteArray(Charsets.UTF_16LE)
        val beBytes = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + "World".toByteArray(Charsets.UTF_16BE)
        assertEquals("Hello", parser.parseBytes(leBytes, "a.txt", DocumentType.TXT).text)
        assertEquals("World", parser.parseBytes(beBytes, "b.txt", DocumentType.TXT).text)
    }
}
