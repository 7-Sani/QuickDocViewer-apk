package com.sani.docviewer.reader.parser

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kxml2.io.KXmlParser

class DocxParserTest {
    private val parser = DocxParser { KXmlParser() }

    @Test
    fun wrapsBoldItalicAndUnderlineAroundText() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p>
                  <w:pPr><w:rPr><w:b/></w:rPr></w:pPr>
                  <w:r><w:rPr><w:b/></w:rPr><w:t>Bold</w:t></w:r>
                  <w:r><w:rPr><w:i/><w:u w:val="single"/></w:rPr><w:t>Styled</w:t></w:r>
                  <w:r><w:rPr><w:b w:val="0"/><w:i w:val="false"/><w:u w:val="none"/></w:rPr><w:t>Plain</w:t></w:r>
                  <w:r><w:t>Normal</w:t></w:r>
                </w:p>
              </w:body>
            </w:document>
        """.trimIndent()
        val html = parser.parseEntries(xml.toByteArray(Charsets.UTF_8), emptyList(), title = "test.docx").html.orEmpty()
        assertTrue(html.contains("<strong>Bold</strong>"))
        assertTrue(html.contains("<em><u>Styled</u></em>"))
        assertTrue(html.contains("Plain"))
        assertFalse(html.contains("<strong>Plain</strong>"))
        assertFalse(html.contains("<strong>Normal</strong>"))
    }

    @Test
    fun handlesNestedTablesAndEscapesHtml() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:tbl>
                  <w:tr>
                    <w:tc>
                      <w:p><w:r><w:t>&lt;outer&gt;</w:t></w:r></w:p>
                      <w:tbl>
                        <w:tr><w:tc><w:p><w:r><w:t>inner</w:t></w:r></w:p></w:tc></w:tr>
                      </w:tbl>
                    </w:tc>
                  </w:tr>
                </w:tbl>
              </w:body>
            </w:document>
        """.trimIndent()
        val html = parser.parseEntries(xml.toByteArray(Charsets.UTF_8), emptyList(), title = "nested.docx").html.orEmpty()
        assertTrue(html.contains("&lt;outer&gt;"))
        assertTrue(html.contains("<p>inner</p>"))
        assertTrue("Expected 2 opening tables", Regex("<table>").findAll(html).count() == 2)
        assertTrue("Expected 2 closing tables", Regex("</table>").findAll(html).count() == 2)
        assertTrue("Expected 2 closing cells", Regex("</td>").findAll(html).count() == 2)
    }

    @Test
    fun detectsImageMimeTypesAndCapsAtSix() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00)
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val gif = "GIF89a123".toByteArray(Charsets.US_ASCII)
        val webp = "RIFF0000WEBP".toByteArray(Charsets.US_ASCII)
        val unknown = "EMFFDATA".toByteArray(Charsets.US_ASCII)
        val xml = """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>Imgs</w:t></w:r></w:p></w:body></w:document>"""

        val html = parser.parseEntries(
            xml.toByteArray(Charsets.UTF_8),
            listOf(png, jpeg, gif, webp, png, jpeg, gif, unknown),
            title = "images.docx"
        ).html.orEmpty()

        assertTrue(html.contains("data:image/png;base64,"))
        assertTrue(html.contains("data:image/jpeg;base64,"))
        assertTrue(html.contains("data:image/gif;base64,"))
        assertTrue(html.contains("data:image/webp;base64,"))
        assertTrue("Expected max 6 img tags", Regex("<img ").findAll(html).count() == 6)
        assertTrue(html.contains("Showing the first 6 embedded images."))
    }

    @Test
    fun parsesSampleDocxWithBoldHeading() {
        val file = locateSample("sample.docx")
        val parsed = file.inputStream().use { parser.parseStream(it, "sample.docx") }
        val html = parsed.html.orEmpty()
        assertTrue(html.contains("<strong>QuickDocViewer sample DOCX</strong>"))
        assertTrue(html.contains("Local parsing"))
    }

    @Test(expected = DocumentParserException::class)
    fun rejectsZipWithTooManyEntries() {
        val bytes = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zip ->
                repeat(1005) { index ->
                    zip.putNextEntry(ZipEntry("extra/file$index.txt"))
                    zip.closeEntry()
                }
            }
        }.toByteArray()
        parser.parseStream(bytes.inputStream(), "bomb.docx")
    }

    private fun locateSample(name: String): File {
        val candidates = listOf(File("../sample-files/$name"), File("sample-files/$name"))
        return candidates.first { it.exists() }
    }
}
