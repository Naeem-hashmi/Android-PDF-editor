package com.naeemhashmi.pdfeditor.core.document

import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OfficeDocumentReaderTest {
    @get:Rule val folder = TemporaryFolder()

    private fun document(format: DocumentFormat, vararg parts: Pair<String, String>): List<DocumentBlock> {
        val file = folder.newFile()
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((path, xml) in parts) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(xml.toByteArray())
                zip.closeEntry()
            }
        }
        return readOfficeDocument(file, format)
    }

    @Test fun wordReadsHeadingsRunsParagraphsAndTableCoordinates() {
        val blocks = document(
            DocumentFormat.WORD,
            "word/document.xml" to """
                <w:document xmlns:w="urn:w"><w:body>
                <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Chapter</w:t></w:r></w:p>
                <w:p><w:r><w:t>Hello</w:t><w:tab/><w:t>world</w:t></w:r></w:p>
                <w:tbl><w:tr><w:tc><w:p><w:r><w:t>Table value</w:t></w:r></w:p></w:tc></w:tr></w:tbl>
                </w:body></w:document>""",
        )
        assertEquals(
            listOf(DocumentBlock("Chapter", DocumentRole.HEADING), DocumentBlock("Hello\tworld"), DocumentBlock("Table value", cell = DocumentCell(0, 0, 0, 1, 1))),
            blocks,
        )
    }

    @Test fun powerPointUsesPresentationOrderAndExposesSlideTitleAndAltText() {
        val slide = """
            <p:sld xmlns:p="urn:p" xmlns:a="urn:a"><p:spTree>
              <p:sp><p:nvSpPr><p:ph type="title"/></p:nvSpPr><p:txBody><a:p><a:r><a:t>Overview</a:t></a:r></a:p></p:txBody></p:sp>
              <p:sp><p:txBody><a:p><a:r><a:t>Key point</a:t></a:r></a:p></p:txBody></p:sp>
              <p:pic><p:nvPicPr><p:cNvPr descr="Company logo"/></p:nvPicPr></p:pic>
            </p:spTree></p:sld>"""
        val blocks = document(
            DocumentFormat.POWERPOINT,
            "ppt/presentation.xml" to """<p:presentation xmlns:p="urn:p" xmlns:r="urn:r"><p:sldIdLst><p:sldId r:id="b"/><p:sldId r:id="a"/></p:sldIdLst></p:presentation>""",
            "ppt/_rels/presentation.xml.rels" to """<Relationships><Relationship Id="a" Target="slides/slide1.xml"/><Relationship Id="b" Target="slides/slide2.xml"/></Relationships>""",
            "ppt/slides/slide1.xml" to slide.replace("Overview", "Closing"),
            "ppt/slides/slide2.xml" to slide,
        )
        assertEquals(listOf("Slide 1 of 2: Overview", "Slide 2 of 2: Closing"), blocks.filter { it.role == DocumentRole.HEADING }.map { it.text })
        assertTrue(blocks.any { it.text == "Key point" })
        assertTrue(blocks.any { it.text == "Image: Company logo" })
    }

    @Test fun excelReadsSheetNamesAndRealCellAddressesWithoutEvaluatingFormulas() {
        val blocks = document(
            DocumentFormat.EXCEL,
            "xl/workbook.xml" to """<workbook xmlns:r="urn:r"><sheets><sheet name="Budget" r:id="r1"/></sheets></workbook>""",
            "xl/_rels/workbook.xml.rels" to """<Relationships><Relationship Id="r1" Target="/xl/worksheets/sheet1.xml"/></Relationships>""",
            "xl/sharedStrings.xml" to """<sst><si><r><t>Total</t></r><r><t xml:space="preserve"> due</t></r></si></sst>""",
            "xl/worksheets/sheet1.xml" to """<worksheet><sheetData><row r="8"><c r="B8" t="s"><v>0</v></c><c r="D8"><f>SUM(D1:D7)</f><v>12</v></c><c r="F8"><f>3+4</f></c></row></sheetData></worksheet>""",
        )
        assertEquals(
            listOf("Sheet: Budget", "Cell B8: Total due", "Cell D8: 12", "Cell F8: Formula 3+4. No saved result."),
            blocks.map { it.text },
        )
    }

    @Test fun wordMergedCellsKeepPlainTextAndStructuralSpansIncludingEmptyCells() {
        val blocks = document(DocumentFormat.WORD,"word/document.xml" to """<w:document xmlns:w="urn:w"><w:body><w:tbl><w:tblPr><w:bidiVisual/></w:tblPr>
            <w:tr><w:trPr><w:tblHeader/></w:trPr><w:tc><w:tcPr><w:gridSpan w:val="2"/></w:tcPr><w:p><w:r><w:t>Combined heading</w:t></w:r></w:p></w:tc></w:tr>
            <w:tr><w:tc><w:tcPr><w:vMerge w:val="restart"/></w:tcPr><w:p><w:r><w:t>Long cell</w:t></w:r></w:p></w:tc><w:tc><w:p/></w:tc></w:tr>
            <w:tr><w:tc><w:tcPr><w:vMerge/></w:tcPr><w:p/></w:tc><w:tc><w:p><w:r><w:t>Last cell</w:t></w:r></w:p></w:tc></w:tr>
            </w:tbl></w:body></w:document>""")
        assertEquals(listOf("Combined heading","Long cell","","Last cell"),blocks.map { it.text })
        assertEquals(2,blocks[0].cell!!.columnSpan);assertTrue(blocks[0].cell!!.header);assertTrue(blocks[0].cell!!.rtl)
        assertEquals(2,blocks[1].cell!!.rowSpan);assertEquals(3,blocks[1].cell!!.rows)
        assertEquals(1,blocks.last().cell!!.column);assertEquals(2,blocks.last().cell!!.row)
        assertTrue(blocks.none { it.text.contains("Row 1,") })
    }

    @Test fun presentationFollowsPackageMainPartAndDecodesSlideTargets() {
        val blocks = document(DocumentFormat.POWERPOINT,
            "_rels/.rels" to """<Relationships><Relationship Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="custom/presentation.xml"/></Relationships>""",
            "custom/presentation.xml" to """<presentation xmlns:r="urn:r"><sldIdLst><sldId r:id="slide"/></sldIdLst></presentation>""",
            "custom/_rels/presentation.xml.rels" to """<Relationships><Relationship Id="slide" Target="../slides/slide%20one.xml"/></Relationships>""",
            "slides/slide one.xml" to """<sld><spTree><sp><txBody><p><r><t>Readable custom slide</t></r></p></txBody></sp></spTree></sld>""",
        )
        assertTrue(blocks.any { it.text == "Readable custom slide" })
        assertEquals("Slide 1 of 1", blocks.first().text)
    }

    @Test fun presentationCanReadALiteralPercentInASlidePartName() {
        val blocks = document(DocumentFormat.POWERPOINT,
            "ppt/presentation.xml" to """<presentation xmlns:r="urn:r"><sldIdLst><sldId r:id="slide"/></sldIdLst></presentation>""",
            "ppt/_rels/presentation.xml.rels" to """<Relationships><Relationship Id="slide" Target="slides/100%done.xml"/></Relationships>""",
            "ppt/slides/100%done.xml" to """<sld><spTree><sp><txBody><p><r><t>Percent slide</t></r></p></txBody></sp></spTree></sld>""",
        )
        assertTrue(blocks.any { it.text == "Percent slide" })
    }

    @Test fun customWorkbookUsesItsRelatedSharedStringsPart() {
        val blocks = document(DocumentFormat.EXCEL,
            "_rels/.rels" to """<Relationships><Relationship Type="urn:relationships/officeDocument" Target="custom/book.xml"/></Relationships>""",
            "custom/book.xml" to """<workbook xmlns:r="urn:r"><sheets><sheet name="Data" r:id="sheet"/></sheets></workbook>""",
            "custom/_rels/book.xml.rels" to """<Relationships><Relationship Id="sheet" Target="sheet.xml"/><Relationship Type="urn:relationships/sharedStrings" Target="strings.xml"/></Relationships>""",
            "custom/strings.xml" to """<sst><si><t>Actual shared text</t></si></sst>""",
            "custom/sheet.xml" to """<worksheet><sheetData><row r="1"><c r="A1" t="s"><v>0</v></c></row></sheetData></worksheet>""",
        )
        assertTrue(blocks.any { it.text == "Cell A1: Actual shared text" })
    }

    @Test fun wordImageDescriptionsAreSeparateFromParagraphFocusTargets() {
        val blocks = document(DocumentFormat.WORD, "word/document.xml" to """<document><body><p><r><t>Paragraph</t></r><drawing><docPr descr="A diagram"/></drawing></p></body></document>""")
        assertEquals(listOf("Paragraph", "Image: A diagram"), blocks.map { it.text })
    }

    @Test fun rejectsExcessivelyDeepOfficeXml() {
        val depth = 180
        assertThrows(DocumentLimitException::class.java) {
            document(DocumentFormat.WORD, "word/document.xml" to "<a>".repeat(depth) + "</a>".repeat(depth))
        }
    }
}
