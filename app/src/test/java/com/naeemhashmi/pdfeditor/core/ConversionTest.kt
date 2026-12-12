package com.naeemhashmi.pdfeditor.core

import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.core.office.DocxWriter
import com.naeemhashmi.pdfeditor.core.office.PptxWriter
import com.naeemhashmi.pdfeditor.core.office.SlideContent
import com.naeemhashmi.pdfeditor.core.office.SlideText
import com.naeemhashmi.pdfeditor.core.office.TextWriter
import com.naeemhashmi.pdfeditor.core.pdf.PdfEngine
import com.naeemhashmi.pdfeditor.core.text.ExtractedDocument
import com.naeemhashmi.pdfeditor.core.text.ExtractedPage
import com.naeemhashmi.pdfeditor.core.text.PdfTextExtractor
import com.naeemhashmi.pdfeditor.core.text.TextBlock
import com.naeemhashmi.pdfeditor.core.text.TextSource
import com.naeemhashmi.pdfeditor.core.text.isRightToLeft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
class ConversionTest {

    @get:Rule val tmp = TemporaryFolder()

    @Before fun setUp() { ApplicationProvider.getApplicationContext<android.content.Context>() }

    @Test fun digitalTextIsGroupedIntoHeadingsAndParagraphs() {
        val pdf = TestPdfs.structuredPdf(tmp.newFile("report.pdf"))
        val blocks = PdfEngine.load(pdf).use { PdfTextExtractor(it).extractPage(0) }
        assertEquals(TextBlock.Heading("Annual Report", 1), blocks.first())
        val paragraphs = blocks.filterIsInstance<TextBlock.Paragraph>()
        assertEquals(2, paragraphs.size)
        assertTrue(paragraphs[0].text.startsWith("This is the first paragraph"))
        assertTrue(paragraphs[0].text.endsWith("second line of the page."))
        assertTrue(paragraphs[1].text.startsWith("A second paragraph"))
    }

    @Test fun digitalPdfConvertsToWordWithoutOcr() = kotlinx.coroutines.test.runTest {
        val pdf = TestPdfs.structuredPdf(tmp.newFile("in.pdf"))
        val converter = com.naeemhashmi.pdfeditor.core.convert.PdfConverter(ApplicationProvider.getApplicationContext())
        val messages = mutableListOf<String>()
        val doc = converter.extract(pdf, com.naeemhashmi.pdfeditor.core.ocr.OcrMode.AUTO, com.naeemhashmi.pdfeditor.core.ocr.OcrLanguage.URDU, progress = { _, _, m -> messages += m })
        assertEquals(TextSource.DIGITAL, doc.pages.single().source)
        assertEquals(0, doc.ocrPageCount)
        assertTrue(messages.any { it.contains("Reading text on page 1 of 1") })
        val out = File(tmp.root, "in.docx")
        DocxWriter.write(doc, out)
        ZipFile(out).use { zip ->
            val xml = zip.getInputStream(zip.getEntry("word/document.xml")).reader().readText()
            assertTrue(xml.contains("Annual Report"))
        }
    }

    @Test fun offlineResumeKeepsCachedRecognitionInsteadOfRunningOcrAgain() = kotlinx.coroutines.test.runTest {
        val pdf = TestPdfs.structuredPdf(tmp.newFile("resume.pdf"))
        val saved = ExtractedPage(0,listOf(TextBlock.Paragraph("Verified AI text")),TextSource.AI)
        val converter = com.naeemhashmi.pdfeditor.core.convert.PdfConverter(ApplicationProvider.getApplicationContext())
        val result = converter.extract(pdf,com.naeemhashmi.pdfeditor.core.ocr.OcrMode.ALWAYS,com.naeemhashmi.pdfeditor.core.ocr.OcrLanguage.ENGLISH,
            progress = { _,_,_ -> },cachedPage = { saved })
        assertEquals(saved,result.pages.single())
    }

    @Test fun pagesWithoutStoredTextAreDetectedAsScans() {
        val scan = TestPdfs.imagePdf(tmp.newFile("scan.pdf"), size = 400)
        val digital = TestPdfs.textPdf(tmp.newFile("digital.pdf"), 1, "Some real text on the page")
        PdfEngine.load(scan).use { assertEquals(0, PdfTextExtractor(it).countTextCharacters(0)) }
        PdfEngine.load(digital).use { assertTrue(PdfTextExtractor(it).countTextCharacters(0) > 16) }
    }

    @Test fun joinLinesRepairsHyphenation() {
        assertEquals("information about", PdfTextExtractor.joinLines(listOf("infor-", "mation about")))
        assertEquals("well- Known", PdfTextExtractor.joinLines(listOf("well-", "Known")))
    }

    @Test fun urduIsDetectedAsRightToLeft() {
        assertTrue("یہ ایک جملہ ہے".isRightToLeft())
        assertTrue("PDF فائل کو تبدیل کریں".isRightToLeft())
        assertFalse("Hello world".isRightToLeft())
    }

    private fun sampleDocument() = ExtractedDocument(
        listOf(
            ExtractedPage(0, listOf(TextBlock.Heading("Title & <More>", 1), TextBlock.Paragraph("English body text.")), TextSource.DIGITAL),
            ExtractedPage(1, listOf(TextBlock.Paragraph("یہ اردو کا پیراگراف ہے۔")), TextSource.OCR),
        ),
    )

    @Test fun docxContainsStylesRtlAndPageBreak() {
        val out = File(tmp.root, "out.docx")
        DocxWriter.write(sampleDocument(), out)
        copyForInspection(out)
        ZipFile(out).use { zip ->
            val xml = zip.getInputStream(zip.getEntry("word/document.xml")).reader().readText()
            assertTrue(xml.contains("<w:pStyle w:val=\"Heading1\"/>"))
            assertTrue(xml.contains("Title &amp; &lt;More&gt;"))
            assertTrue(xml.contains("<w:br w:type=\"page\"/>"))
            assertTrue(xml.contains("<w:bidi/>"))
            assertTrue(xml.contains("یہ اردو کا پیراگراف ہے۔"))
            listOf("[Content_Types].xml", "_rels/.rels", "word/_rels/document.xml.rels", "word/styles.xml").forEach {
                assertTrue(it, zip.getEntry(it) != null)
            }
        }
    }

    @Test fun textAndMarkdownOutput() {
        val txt = File(tmp.root, "out.txt")
        TextWriter.write(sampleDocument(), txt)
        assertTrue(txt.readText().contains("English body text."))
        val md = File(tmp.root, "out.md")
        TextWriter.write(sampleDocument(), md, markdown = true)
        assertTrue(md.readText().startsWith("# Title & <More>"))
    }

    @Test fun pptxHasOneSlidePerImage() {
        val jpeg = tmp.newFile("p.jpeg").also { f ->
            TestPdfs.noisyBitmap(200, 280).compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, f.outputStream())
        }
        val out = File(tmp.root, "out.pptx")
        PptxWriter.write(
            listOf(
                SlideContent(jpeg, 595f, 842f, listOf(SlideText("Editable title", 72f, 60f, 300f, 30f, 24f, bold = true, rtl = false, whiteFill = false))),
                SlideContent(jpeg, 842f, 595f, listOf(SlideText("اردو متن", 100f, 100f, 200f, 24f, 16f, bold = false, rtl = true, whiteFill = true))),
            ),
            out,
        )
        copyForInspection(out)
        ZipFile(out).use { zip ->
            assertTrue(zip.getEntry("ppt/slides/slide1.xml") != null)
            assertTrue(zip.getEntry("ppt/slides/slide2.xml") != null)
            assertTrue(zip.getEntry("ppt/media/image2.jpeg") != null)
            val pres = zip.getInputStream(zip.getEntry("ppt/presentation.xml")).reader().readText()
            assertTrue(pres.contains("<p:sldSz cx=\"${595 * 12700}\" cy=\"${842 * 12700}\"/>"))
            val slide2 = zip.getInputStream(zip.getEntry("ppt/slides/slide2.xml")).reader().readText()
            assertTrue(slide2.contains("rtl=\"1\""))
            assertTrue(slide2.contains("اردو متن"))
        }
    }

    /** Leaves generated Office files in build/ so they can be opened with real Office tools. */
    private fun copyForInspection(file: File) {
        val dir = File(System.getProperty("user.dir"), "build/test-office-output").apply { mkdirs() }
        file.copyTo(File(dir, file.name), overwrite = true)
    }
}
