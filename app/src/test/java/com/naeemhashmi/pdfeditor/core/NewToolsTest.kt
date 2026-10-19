package com.naeemhashmi.pdfeditor.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.core.image.Deskew
import com.naeemhashmi.pdfeditor.core.image.ImageFilter
import com.naeemhashmi.pdfeditor.core.image.ImageFilters
import com.naeemhashmi.pdfeditor.core.ocr.OcrLine
import com.naeemhashmi.pdfeditor.core.ocr.OcrPage
import com.naeemhashmi.pdfeditor.core.ocr.OcrParagraph
import com.naeemhashmi.pdfeditor.core.ocr.OcrWord
import com.naeemhashmi.pdfeditor.core.office.BitmapPageSink
import com.naeemhashmi.pdfeditor.core.office.DocxWriter
import com.naeemhashmi.pdfeditor.core.office.OfficeToPdf
import com.naeemhashmi.pdfeditor.core.office.XlsxWriter
import com.naeemhashmi.pdfeditor.core.pdf.PdfEditor
import com.naeemhashmi.pdfeditor.core.pdf.PdfForms
import com.naeemhashmi.pdfeditor.core.pdf.PdfPageTools
import com.naeemhashmi.pdfeditor.core.pdf.TextLayer
import com.naeemhashmi.pdfeditor.core.pdf.WordDiff
import com.naeemhashmi.pdfeditor.core.reader.ReaderStore
import com.naeemhashmi.pdfeditor.core.storage.OutputStore
import com.naeemhashmi.pdfeditor.core.storage.SavedFile
import com.naeemhashmi.pdfeditor.core.tasks.BoxDto
import com.naeemhashmi.pdfeditor.core.tasks.CompressSpec
import com.naeemhashmi.pdfeditor.core.tasks.EditItem
import com.naeemhashmi.pdfeditor.core.tasks.ExtractTextSpec
import com.naeemhashmi.pdfeditor.core.tasks.MergeSpec
import com.naeemhashmi.pdfeditor.core.tasks.TaskRecord
import com.naeemhashmi.pdfeditor.core.tasks.TaskRunner
import com.naeemhashmi.pdfeditor.core.tasks.TaskSpec
import com.naeemhashmi.pdfeditor.core.text.ExtractedDocument
import com.naeemhashmi.pdfeditor.core.text.ExtractedPage
import com.naeemhashmi.pdfeditor.core.text.PositionedWord
import com.naeemhashmi.pdfeditor.core.text.TableDetector
import com.naeemhashmi.pdfeditor.core.text.TextBlock
import com.naeemhashmi.pdfeditor.core.text.TextSource
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.zip.ZipFile
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
class NewToolsTest {

    @get:Rule val tmp = TemporaryFolder()
    private lateinit var context: Context

    @Before fun setUp() { context = ApplicationProvider.getApplicationContext() }

    private fun out(name: String) = File(tmp.root, name)

    /** A "photo" of a page: grey, unevenly lit paper with dark text bars. */
    private fun paperPhoto(w: Int = 800, h: Int = 1000, angle: Float = 0f): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        for (y in 0 until h) {
            val shade = 200 - (y * 60 / h) // darker towards the bottom, like a shadow
            c.drawRect(0f, y.toFloat(), w.toFloat(), y + 1f, Paint().apply { color = Color.rgb(shade, shade, shade - 10) })
        }
        c.save()
        c.rotate(angle, w / 2f, h / 2f)
        val ink = Paint().apply { color = Color.rgb(30, 30, 40) }
        var y = 80f
        while (y < h - 80) {
            var x = 60f
            while (x < w - 120) { c.drawRect(x, y, x + 50f, y + 14f, ink); x += 70f }
            y += 40f
        }
        c.restore()
        return bmp
    }

    // ---------- Image filters & deskew ----------

    @Test fun cleanPaperFilterTurnsShadowedPaperWhiteAndKeepsInk() {
        val photo = paperPhoto()
        val clean = ImageFilters.apply(photo, ImageFilter.WHITEN)
        val paper = clean.getPixel(30, 950) // shadowed paper, no ink
        val ink = clean.getPixel(70, 85)
        assertTrue("paper should become white, was ${Color.red(paper)}", Color.red(paper) >= 245)
        assertTrue("ink should stay dark, was ${Color.red(ink)}", Color.red(ink) < 90)
    }

    /** Shaded paper with real lines of text and, optionally, a printed grey photo. */
    private fun textPhoto(withPhoto: Boolean = false): Bitmap {
        val w = 800; val h = 1000
        val bmp = paperPhoto(w, h).also { it.eraseColor(Color.TRANSPARENT) }.copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(bmp)
        for (y in 0 until h) {
            val shade = 205 - (y * 60 / h)
            c.drawRect(0f, y.toFloat(), w.toFloat(), y + 1f, Paint().apply { color = Color.rgb(shade, shade, shade - 10) })
        }
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 30, 40); textSize = 20f }
        for (row in 0 until 18) c.drawText("Allama Iqbal Open University assignment ${row + 1}: research notes", 50f, 70f + row * 30f, ink)
        if (withPhoto) {
            for (x in 0 until 300) c.drawRect(250f + x, 650f, 251f + x, 900f, Paint().apply { val v = 60 + x / 2; color = Color.rgb(v, v, v) })
        }
        return bmp
    }

    @Test fun blackAndWhiteIsBlackAndWhiteWithSoftEdgesOnly() {
        val bw = ImageFilters.apply(textPhoto(), ImageFilter.BLACK_WHITE)
        val px = IntArray(bw.width * bw.height).also { bw.getPixels(it, 0, bw.width, 0, 0, bw.width, bw.height) }
        assertTrue(px.all { Color.red(it) == Color.green(it) && Color.green(it) == Color.blue(it) })
        // Only the one-pixel anti-aliased edges of strokes are grey.
        assertTrue("too much grey: ${px.count { Color.red(it) in 16..239 }}", px.count { Color.red(it) in 16..239 } < px.size / 20)
        assertTrue(px.count { Color.red(it) < 16 } > px.size / 100)
    }

    @Test fun blackAndWhiteKeepsPicturesAsGreyscale() {
        val bw = ImageFilters.apply(textPhoto(withPhoto = true), ImageFilter.BLACK_WHITE)
        // Inside the printed photo the grey ramp survives instead of turning into black and white
        // specks. (Its far end is as light as the paper itself, so there it may turn white.)
        val greys = (270 until 320 step 10).map { Color.red(bw.getPixel(it, 775)) }
        assertTrue("photo should keep mid-greys: $greys", greys.all { it in 40..215 })
        assertTrue("photo should get lighter left to right: $greys", greys.zipWithNext().all { (a, b) -> b >= a - 3 })
    }

    @Test fun recommendsBlackAndWhiteForPlainTextAndColorForColoredInk() {
        assertEquals(ImageFilter.BLACK_WHITE, ImageFilters.recommend(paperPhoto()))
        val colored = paperPhoto().copy(Bitmap.Config.ARGB_8888, true)
        Canvas(colored).drawRect(Rect(100, 300, 500, 600), Paint().apply { color = Color.rgb(30, 90, 200) })
        assertEquals(ImageFilter.WHITEN, ImageFilters.recommend(colored))
    }

    @Test fun deskewFindsAndCorrectsTilt() {
        val tilted = ImageFilters.apply(paperPhoto(angle = 4f), ImageFilter.GRAYSCALE)
        val angle = Deskew.estimateAngle(tilted)
        assertTrue("expected about 4 degrees, got $angle", abs(abs(angle) - 4f) <= 0.6f)
        val straight = Deskew.rotate(tilted, -angle)
        assertTrue(abs(Deskew.estimateAngle(straight)) <= 0.6f)
    }

    // ---------- Document edges & perspective ----------

    /** A light sheet with text, photographed at an angle on a dark desk. */
    private fun deskPhoto(): Pair<Bitmap, List<Float>> {
        val w = 900; val h = 1200
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(90, 62, 40))
        val corners = listOf(130f, 110f, 790f, 150f, 820f, 1100f, 90f, 1060f)
        val path = android.graphics.Path().apply {
            moveTo(corners[0], corners[1]); lineTo(corners[2], corners[3]); lineTo(corners[4], corners[5]); lineTo(corners[6], corners[7]); close()
        }
        c.drawPath(path, Paint().apply { color = Color.rgb(228, 222, 210) })
        val ink = Paint().apply { color = Color.rgb(35, 35, 35) }
        for (row in 0 until 20) c.drawRect(200f, 220f + row * 40f, 700f, 232f + row * 40f, ink)
        return bmp to corners.mapIndexed { i, v -> v / if (i % 2 == 0) w else h }
    }

    @Test fun documentDetectorFindsThePageCorners() {
        val (photo, expected) = deskPhoto()
        val found = com.naeemhashmi.pdfeditor.core.image.DocumentDetector.detect(photo)
        assertNotNull(found)
        found!!.zip(expected).forEach { (a, b) -> assertTrue("corner off: $found vs $expected", abs(a - b) < 0.03f) }
        // A photo with no sheet in it gives no outline.
        val plain = Bitmap.createBitmap(400, 500, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(120, 90, 60)) }
        assertNull(com.naeemhashmi.pdfeditor.core.image.DocumentDetector.detect(plain))
    }

    @Test fun perspectiveFlattensThePageIntoARectangle() {
        val (photo, corners) = deskPhoto()
        val flat = com.naeemhashmi.pdfeditor.core.image.Perspective.warp(photo, corners)
        // Portrait sheet about 700 x 950 px; the desk is gone, so the border is paper-light.
        assertTrue("${flat.width} x ${flat.height}", flat.width in 640..760 && flat.height in 900..1000)
        val edge = flat.getPixel(flat.width / 2, 6)
        assertTrue("edge should be paper, was ${Color.red(edge)}", Color.red(edge) > 180)
    }

    @Test fun photoPagesKeepTheirFilterAndCropWhenAssembled() = runTest {
        val (photo, corners) = deskPhoto()
        val file = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "desk.jpg")
        file.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        val out = File(file.parentFile, "assembled_photo.pdf")
        com.naeemhashmi.pdfeditor.core.pdf.PdfEngine.assemble(
            emptyList(),
            listOf(
                com.naeemhashmi.pdfeditor.core.pdf.PageSpec.Image(file, 0, ImageFilter.BLACK_WHITE, corners),
                com.naeemhashmi.pdfeditor.core.pdf.PageSpec.Image(file, 90, ImageFilter.WHITEN, null),
            ),
            out,
        )
        com.tom_roush.pdfbox.pdmodel.PDDocument.load(out).use { doc ->
            assertEquals(2, doc.numberOfPages)
            val first = doc.getPage(0).mediaBox
            assertTrue("cropped page is portrait: ${first.width} x ${first.height}", first.height > first.width)
            val second = doc.getPage(1).mediaBox
            assertTrue("rotated photo is landscape: ${second.width} x ${second.height}", second.width > second.height)
        }
    }

    // ---------- Tables & Excel ----------

    @Test fun tableDetectorRebuildsRowsAndColumns() {
        val words = listOf(
            PositionedWord("Name", 50f, 100f, 40f, 10f), PositionedWord("Qty", 200f, 100f, 25f, 10f), PositionedWord("Price", 300f, 100f, 35f, 10f),
            PositionedWord("Green", 50f, 120f, 40f, 10f), PositionedWord("tea", 93f, 120f, 25f, 10f), PositionedWord("3", 205f, 120f, 8f, 10f), PositionedWord("4.50", 300f, 120f, 30f, 10f),
            PositionedWord("Milk", 50f, 140f, 30f, 10f), PositionedWord("12", 203f, 140f, 14f, 10f), PositionedWord("1,200", 300f, 140f, 35f, 10f),
        )
        assertEquals(
            listOf(listOf("Name", "Qty", "Price"), listOf("Green tea", "3", "4.50"), listOf("Milk", "12", "1,200")),
            TableDetector.detect(words),
        )
    }

    @Test fun xlsxHasSheetsTypedNumbersAndValidStructure() {
        val file = out("table.xlsx")
        XlsxWriter.write(listOf(XlsxWriter.Sheet("Page 1", listOf(listOf("Item", "Price"), listOf("Tea & milk", "1,200")))), file)
        copyForInspection(file)
        ZipFile(file).use { zip ->
            val sheet = zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml")).reader().readText()
            assertTrue(sheet.contains("<v>1200</v>"))
            assertTrue(sheet.contains("Tea &amp; milk"))
        }
        assertEquals("AA", XlsxWriter.columnName(26))
    }

    // ---------- Office to PDF ----------

    private fun savePages(sink: BitmapPageSink, prefix: String) {
        val dir = File(System.getProperty("user.dir"), "build/test-office-output").apply { mkdirs() }
        sink.pages.forEachIndexed { i, bmp -> File(dir, "${prefix}_${i + 1}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    private fun inkFraction(bmp: Bitmap): Float {
        val px = IntArray(bmp.width * bmp.height).also { bmp.getPixels(it, 0, bmp.width, 0, 0, bmp.width, bmp.height) }
        return px.count { Color.red(it) < 128 }.toFloat() / px.size
    }

    @Test fun wordDocumentIsLaidOutOnPages() = runTest {
        val docx = out("letter.docx")
        val paragraphs = (1..40).map { TextBlock.Paragraph("Paragraph $it. Sales grew strongly this year and the team expanded into three new cities.") }
        DocxWriter.write(
            ExtractedDocument(listOf(ExtractedPage(0, listOf(TextBlock.Heading("Annual Report", 1)) + paragraphs + TextBlock.Paragraph("یہ اردو کا پیراگراف ہے"), TextSource.DIGITAL))),
            docx,
        )
        val sink = BitmapPageSink()
        OfficeToPdf.render(docx, "letter.docx", sink)
        savePages(sink, "docx")
        assertTrue("40 paragraphs should flow onto several pages, got ${sink.pageCount}", sink.pageCount >= 2)
        assertTrue(inkFraction(sink.pages[0]) > 0.005f)
    }

    @Test fun excelIsLaidOutAsPagedTables() = runTest {
        val xlsx = out("sheet.xlsx")
        XlsxWriter.write(listOf(XlsxWriter.Sheet("Prices", (1..120).map { listOf("Item $it", "$it", "${it * 3}") })), xlsx)
        val sink = BitmapPageSink()
        OfficeToPdf.render(xlsx, "sheet.xlsx", sink)
        savePages(sink, "xlsx")
        assertTrue("120 rows need more than one page", sink.pageCount >= 2)
    }

    @Test fun powerPointSlidesAreRendered() = runTest {
        val jpeg = tmp.newFile("bg.jpeg").also { f -> TestPdfs.noisyBitmap(400, 300).compress(Bitmap.CompressFormat.JPEG, 80, f.outputStream()) }
        val pptx = out("deck.pptx")
        com.naeemhashmi.pdfeditor.core.office.PptxWriter.write(
            listOf(com.naeemhashmi.pdfeditor.core.office.SlideContent(jpeg, 720f, 540f, listOf(
                com.naeemhashmi.pdfeditor.core.office.SlideText("Quarterly results", 60f, 40f, 500f, 50f, 32f, bold = true, rtl = false, whiteFill = true),
            ))),
            pptx,
        )
        val sink = BitmapPageSink()
        OfficeToPdf.render(pptx, "deck.pptx", sink)
        savePages(sink, "pptx")
        assertEquals(1, sink.pageCount)
        assertEquals(720, sink.pages[0].width)
    }

    @Test(expected = IllegalArgumentException::class)
    fun oldOfficeFormatsGiveAClearError() = runTest { OfficeToPdf.convert(out("x.doc").apply { writeText("x") }, "x.doc", out("x.pdf")) }

    // ---------- OCR text layer ----------

    @Test fun invisibleTextLayerMakesAScanSearchable() {
        val scan = TestPdfs.imagePdf(tmp.newFile("scan.pdf"), size = 600)
        val page = OcrPage(
            listOf(OcrParagraph(listOf(OcrLine(listOf(OcrWord("Invoice", Rect(50, 50, 250, 90), 0.95f), OcrWord("رسید", Rect(300, 50, 420, 90), 0.8f)))))),
            1000, 1414,
        )
        val searchable = out("searchable.pdf")
        PDDocument.load(scan).use { doc ->
            TextLayer(context, doc).add(doc.getPage(0), page)
            doc.save(searchable)
        }
        val text = TestPdfs.pageTexts(searchable)[0]
        assertTrue(text, text.contains("Invoice"))
        assertTrue(text, text.contains("رسید") || text.contains("دیسر"))
    }

    // ---------- Edit, forms, crop, redact ----------

    @Test fun editsAreDrawnOntoThePage() = runTest {
        val input = TestPdfs.textPdf(tmp.newFile("in.pdf"), 2, "Page")
        val sig = tmp.newFile("sig.png").also { f -> TestPdfs.noisyBitmap(120, 40).compress(Bitmap.CompressFormat.PNG, 100, f.outputStream()) }
        val out = out("edited.pdf")
        PdfEditor.apply(
            input, out,
            listOf(
                EditItem.Text(0, 0.1f, 0.5f, "Approved", 18f, 0xFF1E4FD8, bold = true),
                EditItem.Text(1, 0.1f, 0.2f, "منظور شدہ", 18f, 0xFF000000),
                EditItem.Image(0, sig.path, BoxDto(0, 0.6f, 0.8f, 0.9f, 0.88f)),
                EditItem.Shape(0, "ellipse", BoxDto(0, 0.1f, 0.1f, 0.3f, 0.2f), 0xFFD32F2F, 2f),
                EditItem.Shape(0, "arrow", BoxDto(0, 0.4f, 0.4f, 0.6f, 0.5f), 0xFFD32F2F, 2f),
                EditItem.Ink(1, listOf(0.1f, 0.1f, 0.2f, 0.15f, 0.3f, 0.1f), 0xFFFFD600, 12f, highlighter = true),
            ),
        )
        assertTrue(TestPdfs.pageTexts(out)[0].contains("Approved"))
        PDDocument.load(out).use { doc -> assertTrue(doc.getPage(1).resources.xObjectNames.toList().isNotEmpty()) }
    }

    private fun formPdf(file: File): File {
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            val form = PDAcroForm(doc)
            doc.documentCatalog.acroForm = form
            val resources = PDResources().apply { put(COSName.getPDFName("Helv"), PDType1Font.HELVETICA) }
            form.defaultResources = resources
            form.defaultAppearance = "/Helv 0 Tf 0 g"
            val name = PDTextField(form).apply { partialName = "full_name"; alternateFieldName = "Full name" }
            name.widgets.first().apply { rectangle = PDRectangle(50f, 700f, 200f, 20f); setPage(page) }
            page.annotations.add(name.widgets.first())
            val agree = PDCheckBox(form).apply { partialName = "agree" }
            val widget: PDAnnotationWidget = agree.widgets.first()
            widget.rectangle = PDRectangle(50f, 650f, 15f, 15f)
            widget.setPage(page)
            page.annotations.add(widget)
            form.fields.addAll(listOf(name, agree))
            doc.save(file)
        }
        return file
    }

    @Test fun formFieldsAreReadAndFilled() = runTest {
        val input = formPdf(tmp.newFile("form.pdf"))
        val fields = PdfForms.read(input)
        assertEquals(listOf("full_name", "agree"), fields.map { it.name })
        assertEquals("Full name", fields[0].label)
        val out = out("filled.pdf")
        PdfForms.fill(input, out, mapOf("full_name" to "Ayesha Khan"), flatten = false)
        assertEquals("Ayesha Khan", PdfForms.read(out).first { it.name == "full_name" }.value)
    }

    @Test fun cropShrinksTheVisibleArea() = runTest {
        val input = TestPdfs.textPdf(tmp.newFile("c.pdf"), 2)
        val out = out("cropped.pdf")
        PdfPageTools.crop(input, out, 0.1f, 0.1f, 0.1f, 0.1f, pages = listOf(0))
        PDDocument.load(out).use { doc ->
            assertEquals(PDRectangle.A4.width * 0.8f, doc.getPage(0).cropBox.width, 1f)
            assertEquals(PDRectangle.A4.width, doc.getPage(1).cropBox.width, 1f)
        }
    }

    @Test fun findTextLocatesEveryOccurrenceForRedaction() {
        val input = TestPdfs.textPdf(tmp.newFile("r.pdf"), 3, "Secret")
        val boxes = PdfPageTools.findText(input, "secret")
        assertEquals(listOf(0, 1, 2), boxes.map { it.page })
        boxes.forEach { b -> assertTrue(b.left in 0f..1f && b.right > b.left && b.bottom > b.top) }
    }

    // ---------- Repair, metadata, PDF/A, compare ----------

    @Test fun repairRecoversAFileWithABrokenCrossReferenceTable() = runTest {
        val good = TestPdfs.textPdf(tmp.newFile("good.pdf"), 2)
        val bytes = good.readBytes()
        val xref = String(bytes, Charsets.ISO_8859_1).lastIndexOf("xref")
        val broken = tmp.newFile("broken.pdf").apply { writeBytes(bytes.copyOfRange(0, xref) + "xref\ngarbage\n%%EOF".toByteArray()) }
        val out = out("repaired.pdf")
        assertEquals(2, PdfPageTools.repair(broken, out))
        assertEquals(listOf("Page 1", "Page 2"), TestPdfs.pageTexts(out))
    }

    @Test fun metadataCanBeSetAndRemoved() = runTest {
        val input = TestPdfs.textPdf(tmp.newFile("m.pdf"), 1)
        val set = out("meta.pdf")
        PdfPageTools.setMetadata(input, set, "Contract", "Ali", "Lease", "rent", removeAll = false)
        assertEquals("Contract", PdfPageTools.readMetadata(set)["title"])
        val cleared = out("clean.pdf")
        PdfPageTools.setMetadata(set, cleared, "", "", "", "", removeAll = true)
        assertEquals("", PdfPageTools.readMetadata(cleared)["author"])
    }

    @Test fun pdfAAddsArchiveMetadataAndOutputIntent() = runTest {
        val input = TestPdfs.textPdf(tmp.newFile("a.pdf"), 1)
        val out = out("archive.pdf")
        PdfPageTools.toPdfA(input, out, context.assets.open("srgb.icc").use { it.readBytes() }, strict = false)
        PDDocument.load(out).use { doc ->
            val xmp = doc.documentCatalog.metadata.exportXMPMetadata().reader().readText()
            assertTrue(xmp.contains("<pdfaid:part>2</pdfaid:part>"))
            assertNotNull(doc.documentCatalog.cosObject.getCOSArray(COSName.getPDFName("OutputIntents")))
        }
    }

    @Test fun wordDiffFindsAddedAndRemovedWords() {
        val diff = WordDiff.diff("the quick brown fox".split(" "), "the slow brown fox jumps".split(" "))
        assertEquals(listOf("quick"), diff.filter { it.first < 0 }.map { it.second })
        assertEquals(listOf("slow", "jumps"), diff.filter { it.first > 0 }.map { it.second })
    }

    // ---------- Tasks ----------

    @Test fun taskSpecsSurviveSerialisation() {
        val json = Json { encodeDefaults = true }
        val specs: List<TaskSpec> = listOf(
            CompressSpec("COMPRESS", "Compress a.pdf", "/x/a.pdf", "RECOMMENDED", "a_compressed.pdf"),
            MergeSpec("MERGE", "Merge", listOf("/a", "/b"), "m.pdf"),
        )
        val records = specs.map { TaskRecord("id-${it.title}", it) }
        val decoded = json.decodeFromString<List<TaskRecord>>(json.encodeToString(records))
        assertEquals(records, decoded)
    }

    /** Publishes into a temp folder instead of MediaStore. */
    private inner class FakeOutputs : OutputStore(context, "Pagewell") {
        val published = mutableListOf<File>()
        override suspend fun publish(file: File, folder: String, displayName: String, mimeType: String): SavedFile {
            val target = File(tmp.root, "published/$folder/$displayName").apply { parentFile!!.mkdirs() }
            file.copyTo(target, overwrite = true)
            published += target
            return SavedFile(target.toURI().toString(), displayName, mimeType, target.length(), "Documents/Pagewell/$folder/")
        }
    }

    @Test fun runnerCompressesAndPublishesIntoTheToolFolder() = runTest {
        val input = TestPdfs.imagePdf(tmp.newFile("photo.pdf"))
        val outputs = FakeOutputs()
        val progress = mutableListOf<String>()
        val result = TaskRunner(context, outputs).run(
            "t1", CompressSpec("COMPRESS", "Compress", input.path, "RECOMMENDED", "photo_compressed.pdf"), tmp.newFolder("t1"),
        ) { _, m -> progress += m }
        assertEquals("Compressed", File(outputs.published.single().parent).name)
        assertTrue(result.summary, result.summary.contains("smaller"))
        assertTrue(progress.isNotEmpty())
    }

    @Test fun readerTaskWritesPagesProgressively() = runTest {
        val input = TestPdfs.structuredPdf(tmp.newFile("report.pdf"))
        val dir = tmp.newFolder("t2")
        val result = TaskRunner(context, FakeOutputs()).run(
            "t2", ExtractTextSpec("PDF_TO_TEXT", "Read", input.path, "AUTO", "ENGLISH", "READER", "report"), dir,
        ) { _, _ -> }
        assertTrue(result.outputs.isEmpty())
        val store = ReaderStore(dir)
        assertEquals(1, store.readyPages())
        assertTrue(store.page(0)!!.text.startsWith("Annual Report"))
        store.saveEdit(0, "Corrected text")
        assertEquals("Corrected text", store.document().pages.single().text)
        assertFalse(store.document().pages.isEmpty())
    }

    private fun copyForInspection(file: File) {
        val dir = File(System.getProperty("user.dir"), "build/test-office-output").apply { mkdirs() }
        file.copyTo(File(dir, file.name), overwrite = true)
    }
}
