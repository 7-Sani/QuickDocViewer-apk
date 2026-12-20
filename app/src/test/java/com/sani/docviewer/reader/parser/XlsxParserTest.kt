package com.sani.docviewer.reader.parser

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kxml2.io.KXmlParser

class XlsxParserTest {
    private val parser = XlsxParser { KXmlParser() }

    @Test
    fun emptyCellsDoNotLeakPreviousValueAndRichInlineStringsConcatenate() {
        val sheet = """
            <?xml version="1.0" encoding="UTF-8"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetData>
                <row r="1">
                  <c r="A1" t="inlineStr"><is><r><t>Hello </t></r><r><t>World</t></r><rPh><t>IGNORED</t></rPh></is></c>
                  <c r="B1" s="1"/>
                  <c r="C1" t="b"><v>1</v></c>
                  <c t="b"><v>0</v></c>
                </row>
              </sheetData>
            </worksheet>
        """.trimIndent()
        val parsed = parser.parseEntries(mapOf("xl/worksheets/sheet1.xml" to sheet.toByteArray(Charsets.UTF_8)), "test.xlsx")
        val html = parsed.sections.single().html
        assertTrue(html.contains("<!doctype html>"))
        assertTrue(html.contains("<td>Hello World</td>"))
        assertFalse(html.contains("IGNORED"))
        assertTrue(html.contains("<td>Hello World</td><td></td><td>TRUE</td><td>FALSE</td>"))
    }

    @Test
    fun mapsReorderedSheetsViaRelsAndUnescapesNames() {
        val workbook = """
            <?xml version="1.0" encoding="UTF-8"?>
            <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                      xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <sheets>
                <sheet name='Q1 &amp; Q2' sheetId='2' r:id='rId2'/>
                <sheet name="Archive" sheetId="1" r:id="rId1"/>
              </sheets>
            </workbook>
        """.trimIndent()
        val rels = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Target="/xl/worksheets/sheet1.xml"/>
              <Relationship Id="rId2" Target="worksheets/sheet2.xml"/>
            </Relationships>
        """.trimIndent()
        val sheet1 = """<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData><row r="1"><c r="A1" t="s"><v>0</v></c></row></sheetData></worksheet>"""
        val sheet2 = """<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData><row r="1"><c r="A1" t="s"><v>1</v></c></row></sheetData></worksheet>"""
        val shared = """
            <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <si><t>Old Data</t><rPh><t>OLD</t></rPh></si>
              <si><t>Current Data</t></si>
            </sst>
        """.trimIndent()

        val parsed = parser.parseEntries(
            mapOf(
                "xl/workbook.xml" to workbook.toByteArray(Charsets.UTF_8),
                "xl/_rels/workbook.xml.rels" to rels.toByteArray(Charsets.UTF_8),
                "xl/sharedStrings.xml" to shared.toByteArray(Charsets.UTF_8),
                "xl/worksheets/sheet1.xml" to sheet1.toByteArray(Charsets.UTF_8),
                "xl/worksheets/sheet2.xml" to sheet2.toByteArray(Charsets.UTF_8)
            ),
            "reordered.xlsx"
        )

        assertEquals(listOf("Q1 & Q2", "Archive"), parsed.sections.map { it.name })
        assertTrue(parsed.sections[0].html.contains("Current Data"))
        assertTrue(parsed.sections[1].html.contains("Old Data"))
        assertFalse(parsed.sections[1].html.contains("OLD"))
    }

    @Test
    fun capsRowsAndColumnsWithoutAllocatingExtremeColumns() {
        val rowsXml = buildString {
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            append("""<row r="1"><c r="A1"><v>1</v></c><c r="XFD1"><v>999999</v></c></row>""")
            for (r in 2..260) {
                append("""<row r="$r"><c r="A$r"><v>$r</v></c></row>""")
            }
            append("</sheetData></worksheet>")
        }
        val parsed = parser.parseEntries(mapOf("xl/worksheets/sheet1.xml" to rowsXml.toByteArray(Charsets.UTF_8)), "large.xlsx")
        val html = parsed.sections.single().html
        assertTrue(html.contains("Showing the first 250 rows"))
        assertTrue(html.contains("first 40 columns"))
        assertFalse(html.contains("<td>999999</td>"))
    }

    @Test
    fun parsesSampleXlsx() {
        val file = locateSample("sample.xlsx")
        val parsed = file.inputStream().use { parser.parseStream(it, "sample.xlsx") }
        assertEquals(listOf("Summary"), parsed.sections.map { it.name })
        val html = parsed.sections.single().html
        assertTrue(html.contains("<!doctype html>"))
        assertTrue(html.contains("Offline mode"))
        assertTrue(html.contains("Enabled"))
    }

    private fun locateSample(name: String): File {
        val candidates = listOf(File("../sample-files/$name"), File("sample-files/$name"))
        return candidates.first { it.exists() }
    }
}
