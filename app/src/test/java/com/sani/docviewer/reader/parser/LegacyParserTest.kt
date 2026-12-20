package com.sani.docviewer.reader.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyParserTest {
    private val parser = LegacyParser()

    @Test
    fun preservesResolvedXlsTypeWithoutExtension() {
        val bytes = "Sheet Row 1\nSheet Row 2".toByteArray(Charsets.UTF_8)
        val parsed = parser.parseBytes(bytes, "download", DocumentType.XLS)
        assertEquals(DocumentType.XLS, parsed.type)
        assertTrue(parsed.text.contains("\n"))
        assertEquals("Sheet Row 1\nSheet Row 2", parsed.text)
    }

    @Test
    fun prefersUtf16LeOverSpacedUtf8() {
        val bytes = "Hello Legacy Document\nSecond Line".toByteArray(Charsets.UTF_16LE)
        val parsed = parser.parseBytes(bytes, "old.doc", DocumentType.DOC)
        assertTrue(parsed.text.contains("Hello Legacy Document"))
        assertTrue(parsed.text.contains("Second Line"))
    }
}
