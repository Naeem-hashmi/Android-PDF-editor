package com.naeemhashmi.pdfeditor.core.document

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OfficeEditorTest {
    @get:Rule val folder = TemporaryFolder()
    private val w = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private val a = "http://schemas.openxmlformats.org/drawingml/2006/main"
    private val s = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private val r = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

    private fun archive(vararg parts: Pair<String, String>): File = folder.newFile().also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((name, content) in parts) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
    }

    private fun part(file: File, name: String): String = ZipFile(file).use { zip ->
        zip.getInputStream(zip.getEntry(name)).bufferedReader().use { it.readText() }
    }

    @Test fun wordEditsRoundTripAndKeepOriginalPackagePartsAndStyles() {
        val source = archive(
            "word/document.xml" to """<w:document xmlns:w="$w"><w:body>
                <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:rPr><w:b/></w:rPr><w:t>Old</w:t></w:r><w:r><w:t> title</w:t></w:r></w:p>
                <w:p><w:r><w:t>Unchanged paragraph</w:t></w:r></w:p>
                </w:body></w:document>""",
            "word/media/image.bin" to "untouched binary content",
        )
        val original = source.readBytes()
        val session = OfficeEditSession.open(source, DocumentFormat.WORD)
        val copy = folder.newFile()
        session.saveCopy(mapOf(session.fields.first().id to "نیا عنوان\nSecond line"), copy)
        val blocks = readOfficeDocument(copy, DocumentFormat.WORD)
        assertEquals("نیا عنوان\nSecond line", blocks.first().text)
        assertEquals(DocumentRole.HEADING, blocks.first().role)
        assertEquals("Unchanged paragraph", blocks.last().text)
        assertTrue(part(copy, "word/document.xml").contains("Heading1"))
        assertEquals("untouched binary content", part(copy, "word/media/image.bin"))
        assertArrayEquals(original, source.readBytes())
        val retry = folder.newFile()
        session.saveCopy(mapOf(session.fields.first().id to "Retry"), retry)
        assertEquals("Retry", readOfficeDocument(retry, DocumentFormat.WORD).first().text)
    }

    @Test fun strictWordDocumentsAndUnicodeTextCanBeEdited() {
        val namespace = "http://purl.oclc.org/ooxml/wordprocessingml/main"
        val source = archive("word/document.xml" to """<w:document xmlns:w="$namespace"><w:body><w:p><w:r><w:t>Before</w:t></w:r></w:p></w:body></w:document>""")
        val session = OfficeEditSession.open(source, DocumentFormat.WORD)
        val copy = folder.newFile()
        session.saveCopy(mapOf(session.fields.single().id to "اردو 😀\nNext"), copy)
        assertEquals("اردو 😀\nNext", readOfficeDocument(copy, DocumentFormat.WORD).single().text)
    }

    @Test fun presentationUsesSlideOrderAndSavesTextInItsOwnSlide() {
        fun slide(text: String) = """<p:sld xmlns:p="urn:p" xmlns:a="$a"><p:spTree><p:sp><p:txBody><a:p><a:r><a:t>$text</a:t></a:r></a:p></p:txBody></p:sp></p:spTree></p:sld>"""
        val source = archive(
            "ppt/presentation.xml" to """<p:presentation xmlns:p="urn:p" xmlns:r="$r"><p:sldIdLst><p:sldId r:id="two"/><p:sldId r:id="one"/></p:sldIdLst></p:presentation>""",
            "ppt/_rels/presentation.xml.rels" to """<Relationships><Relationship Id="one" Target="slides/slide1.xml"/><Relationship Id="two" Target="slides/slide2.xml"/></Relationships>""",
            "ppt/slides/slide1.xml" to slide("Last"),
            "ppt/slides/slide2.xml" to slide("First"),
        )
        val session = OfficeEditSession.open(source, DocumentFormat.POWERPOINT)
        assertEquals("First", session.fields.first().text)
        val copy = folder.newFile()
        session.saveCopy(mapOf(session.fields.first().id to "Changed\nNext line"), copy)
        assertEquals(part(source, "ppt/slides/slide1.xml"), part(copy, "ppt/slides/slide1.xml"))
        assertTrue(readOfficeDocument(copy, DocumentFormat.POWERPOINT).any { it.text == "Changed\nNext line" })
    }

    @Test fun sharedStringsAreEditedPerCellAndNumericTypesAndFormulasRemainCorrect() {
        val source = archive(
            "xl/workbook.xml" to """<workbook xmlns="$s" xmlns:r="$r"><sheets><sheet name="Sheet one" r:id="s"/></sheets></workbook>""",
            "xl/_rels/workbook.xml.rels" to """<Relationships><Relationship Id="s" Target="worksheets/sheet1.xml"/></Relationships>""",
            "xl/sharedStrings.xml" to """<sst xmlns="$s"><si><t>Original</t></si></sst>""",
            "xl/worksheets/sheet1.xml" to """<worksheet xmlns="$s"><sheetData><row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>0</v></c><c r="C1"><v>10</v></c><c r="D1"><f>C1*2</f><v>20</v></c></row></sheetData></worksheet>""",
        )
        val session = OfficeEditSession.open(source, DocumentFormat.EXCEL)
        assertFalse(session.fields.last().editable)
        val copy = folder.newFile()
        session.saveCopy(mapOf(session.fields[0].id to "Edited", session.fields[2].id to "12.5"), copy)
        val text = readOfficeDocument(copy, DocumentFormat.EXCEL).map { it.text }
        assertTrue("Cell A1: Edited" in text)
        assertTrue("Cell B1: Original" in text)
        assertTrue("Cell C1: 12.5" in text)
        assertTrue(text.any { it.contains("Formula C1*2. No saved result.") })
        assertTrue(part(copy, "xl/workbook.xml").contains("fullCalcOnLoad"))
        assertEquals(part(source, "xl/sharedStrings.xml"), part(copy, "xl/sharedStrings.xml"))
        assertThrows(IllegalArgumentException::class.java) {
            session.saveCopy(mapOf(session.fields.last().id to "Overwrite formula"), folder.newFile())
        }
    }

    @Test fun canceledSaveDeletesPartialCopyAndSourceIsPreserved() {
        val source = archive("word/document.xml" to """<w:document xmlns:w="$w"><w:body><w:p><w:r><w:t>Original</w:t></w:r></w:p></w:body></w:document>""")
        val session = OfficeEditSession.open(source, DocumentFormat.WORD)
        val target = folder.newFile()
        assertThrows(java.util.concurrent.CancellationException::class.java) {
            session.saveCopy(emptyMap(), target) { throw java.util.concurrent.CancellationException() }
        }
        assertFalse(target.exists())
        assertEquals("Original", OfficeEditSession.open(source, DocumentFormat.WORD).fields.single().text)
    }
}
