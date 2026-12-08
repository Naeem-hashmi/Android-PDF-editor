package com.naeemhashmi.pdfeditor.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.core.TestPdfs
import com.naeemhashmi.pdfeditor.core.reader.ReaderStore
import com.naeemhashmi.pdfeditor.core.storage.PickedFile
import com.naeemhashmi.pdfeditor.core.storage.SavedFile
import com.naeemhashmi.pdfeditor.core.tasks.CompressSpec
import com.naeemhashmi.pdfeditor.core.tasks.ExtractTextSpec
import com.naeemhashmi.pdfeditor.core.tasks.MergeSpec
import com.naeemhashmi.pdfeditor.core.tasks.TaskRecord
import com.naeemhashmi.pdfeditor.core.tasks.TaskStatus
import com.naeemhashmi.pdfeditor.core.text.ExtractedPage
import com.naeemhashmi.pdfeditor.core.text.TextBlock
import com.naeemhashmi.pdfeditor.core.text.TextSource
import com.naeemhashmi.pdfeditor.ui.home.HomeScreen
import com.naeemhashmi.pdfeditor.ui.reader.ReaderScreen
import com.naeemhashmi.pdfeditor.ui.scan.ScanReviewScreen
import com.naeemhashmi.pdfeditor.ui.settings.SettingsScreen
import com.naeemhashmi.pdfeditor.ui.tasks.TaskDetailScreen
import com.naeemhashmi.pdfeditor.ui.tasks.TasksScreen
import com.naeemhashmi.pdfeditor.ui.theme.PdfEditorTheme
import com.naeemhashmi.pdfeditor.ui.tools.ImagesToPdfScreen
import com.naeemhashmi.pdfeditor.ui.tools.OrganizeScreen
import com.naeemhashmi.pdfeditor.ui.tools.PdfItem
import com.naeemhashmi.pdfeditor.ui.tools.ToolHost
import com.naeemhashmi.pdfeditor.ui.tools.ToolViewModel
import com.naeemhashmi.pdfeditor.ui.tools.WatermarkScreen
import com.naeemhashmi.pdfeditor.ui.tools.PageItem
import com.naeemhashmi.pdfeditor.ui.tools.PageViewer
import com.naeemhashmi.pdfeditor.ui.tools.CropDialog
import com.naeemhashmi.pdfeditor.ui.files.FilesScreen
import com.naeemhashmi.pdfeditor.core.image.DocumentDetector
import com.naeemhashmi.pdfeditor.core.image.ImageFilter
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Renders key screens to build/screenshots for visual review (no emulator needed). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class ScreenshotTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<Application>() as PdfEditorApp

    private fun shoot(name: String, dark: Boolean = false, waitMs: Long = 300, content: @Composable () -> Unit) {
        compose.setContent { PdfEditorTheme(darkTheme = dark, dynamicColor = false) { content() } }
        compose.waitForIdle()
        // Let background bitmap work finish, then recompose.
        repeat((waitMs / 100).toInt()) { Thread.sleep(100); compose.mainClock.advanceTimeBy(100) }
        compose.waitForIdle()
        val dir = File(System.getProperty("user.dir"), "build/screenshots").apply { mkdirs() }
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Like [shoot], but captures the topmost window (a full-screen dialog) instead of the activity. */
    private fun shootTopWindow(name: String, waitMs: Long = 300, content: @Composable () -> Unit) {
        compose.setContent { PdfEditorTheme(dynamicColor = false) { content() } }
        compose.waitForIdle()
        repeat((waitMs / 100).toInt()) { Thread.sleep(100); compose.mainClock.advanceTimeBy(100) }
        compose.waitForIdle()
        val global = Class.forName("android.view.WindowManagerGlobal")
        val instance = global.getMethod("getInstance").invoke(null)
        @Suppress("UNCHECKED_CAST")
        val views = global.getDeclaredField("mViews").apply { isAccessible = true }.get(instance) as List<android.view.View>
        val view = views.last()
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        val dir = File(System.getProperty("user.dir"), "build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun host(appVm: AppViewModel) = ToolHost(appVm, {}, {})

    private fun image(name: String, w: Int, h: Int): File =
        File(app.cacheDir, name).apply { outputStream().use { TestPdfs.noisyBitmap(w, h).compress(Bitmap.CompressFormat.JPEG, 80, it) } }

    @Test fun home() {
        val tasks = listOf(TaskRecord("r", CompressSpec("COMPRESS", "Compress Annual report.pdf", "", "RECOMMENDED", ""), TaskStatus.RUNNING, 0.42f, "Optimising page 5 of 12"))
        shoot("01_tools") { HomeScreen(tasks, {}, {}) }
    }

    @Test @Config(qualifiers = "w400dp-h860dp-night-xhdpi")
    fun homeDark() = shoot("02_tools_dark", dark = true) { HomeScreen(emptyList(), {}, {}) }

    @Test fun documentText() {
        val file = File(app.cacheDir, "document-preview.html").apply {
            writeText("<h1>Project notes</h1><p>Read headings and paragraphs separately.</p><table><tr><th>Task</th><th>Status</th></tr><tr><td>Accessibility</td><td>In review</td></tr></table>")
        }
        shoot("15_document_text", waitMs = 1200) {
            com.naeemhashmi.pdfeditor.ui.document.DocumentViewerScreen(
                com.naeemhashmi.pdfeditor.ui.document.DocumentFile(Uri.fromFile(file), "Project notes.html", "text/html"),
                com.naeemhashmi.pdfeditor.core.document.DocumentFormat.HTML, {}, {},
            )
        }
    }

    @Test fun presentationSlide() {
        val blocks = listOf(
            com.naeemhashmi.pdfeditor.core.document.DocumentBlock("Slide 1 of 2: Overview", com.naeemhashmi.pdfeditor.core.document.DocumentRole.HEADING),
            com.naeemhashmi.pdfeditor.core.document.DocumentBlock("One slide at a time, with a single navigation row."),
            com.naeemhashmi.pdfeditor.core.document.DocumentBlock("Slide 2 of 2: Next steps", com.naeemhashmi.pdfeditor.core.document.DocumentRole.HEADING),
            com.naeemhashmi.pdfeditor.core.document.DocumentBlock("Next slide text"),
        )
        shoot("16_presentation_slide") {
            com.naeemhashmi.pdfeditor.ui.document.DocumentContent(blocks, format = com.naeemhashmi.pdfeditor.core.document.DocumentFormat.POWERPOINT)
        }
    }

    @Test fun organize() {
        val vm = ToolViewModel(app, Tool.ORGANIZE)
        val pdf = File(app.cacheDir, "sample.pdf").apply { writeBytes(ByteArray(10)) }
        vm.pdfs += PdfItem(1, PickedFile(pdf, "Report.pdf", 1200), 6, false)
        repeat(6) { vm.addBlankPage() }
        vm.toggle(vm.pages[1].id)
        vm.rotate(90, vm.pages[3].id)
        shoot("03_organize") { OrganizeScreen(host(viewModel()), vm) }
    }

    @Test fun imagesToPdfRows() {
        val vm = ToolViewModel(app, Tool.IMAGES_TO_PDF)
        listOf("WhatsApp Image 2026-10-18 at 21.04.33 (1).jpeg", "Electricity bill October.jpg", "IMG_20261018_101530.jpg").forEachIndexed { i, n ->
            val f = image("img$i.jpg", 600, 800)
            vm.pages += PageItem(i + 1L, -2, 0, rotation = if (i == 1) 90 else 0, image = f, name = n)
        }
        shoot("04_images_to_pdf") { ImagesToPdfScreen(host(viewModel()), vm) }
    }

    @Test fun watermark() {
        val vm = ToolViewModel(app, Tool.WATERMARK)
        vm.pdfs += PdfItem(1, PickedFile(File(app.cacheDir, "x.pdf").apply { writeBytes(ByteArray(10)) }, "Contract.pdf", 240_000), 4, false)
        shoot("05_watermark") { WatermarkScreen(host(viewModel()), vm) }
    }

    @Test fun tasksList() {
        val repo = app.tasks.repo
        repo.add(TaskRecord("a", MergeSpec("MERGE", "Merge 3 PDFs", emptyList(), "m.pdf"), TaskStatus.FAILED, error = "The file could not be read."))
        repo.add(TaskRecord("b", CompressSpec("COMPRESS", "Compress Scan 2026-10-18.pdf", "", "RECOMMENDED", ""), TaskStatus.DONE, 1f, "Done", "Reduced from 8.4 MB to 1.1 MB, 87% smaller.", finishedMillis = 1_760_800_000_000))
        repo.add(TaskRecord("c", ExtractTextSpec("PDF_TO_TEXT", "Read Urdu book.pdf", "", "AUTO", "URDU", "READER", "book"), TaskStatus.RUNNING, 0.3f, "Scanned page 4 of 12: recognising text"))
        shoot("06_tasks") { TasksScreen(viewModel(), onOpen = {}) }
    }

    @Test fun taskDone() {
        val saved = SavedFile(Uri.fromFile(File(app.cacheDir, "o.pdf")).toString(), "Scan 2026-10-18_compressed.pdf", "application/pdf", 1_150_000, "Documents/Pagewell/Compressed/")
        app.tasks.repo.add(TaskRecord("d", CompressSpec("COMPRESS", "Compress Scan 2026-10-18.pdf", "", "RECOMMENDED", ""), TaskStatus.DONE, 1f, "Done", "Reduced from 8.4 MB to 1.1 MB, 87% smaller.", outputs = listOf(saved)))
        shoot("07_task_done") { TaskDetailScreen(viewModel(), "d", {}, {}, {}) }
    }

    @Test fun reader() {
        val repo = app.tasks.repo
        repo.add(TaskRecord("e", ExtractTextSpec("PDF_TO_TEXT", "Read Urdu notice.pdf", "", "AUTO", "URDU", "READER", "notice"), TaskStatus.RUNNING, 0.4f, "Scanned page 3 of 5"))
        val store = ReaderStore(repo.dir("e"))
        store.save(
            ExtractedPage(0, listOf(
                TextBlock.Heading("اطلاع عام", 1),
                TextBlock.Paragraph("تمام طلبہ کو مطلع کیا جاتا ہے کہ امتحانات اگلے ہفتے سے شروع ہوں گے۔", uncertain = listOf(5..8)),
                TextBlock.Paragraph("Exam timetable is attached on the next page."),
            ), TextSource.OCR),
            5,
        )
        store.save(ExtractedPage(1, listOf(TextBlock.Paragraph("Page two")), TextSource.DIGITAL), 5)
        shoot("08_reader") { ReaderScreen(viewModel(), "e") {} }
    }

    @Test fun copySelection() = shootTopWindow("14_copy_selection", waitMs = 1000) {
        com.naeemhashmi.pdfeditor.ui.common.CopyDocumentDialog(
            loadText = { "Chapter one\n\nThis paragraph can be selected and copied.\n\nیہ دوسرا پیراگراف ہے۔" },
            onClose = {},
        )
    }

    @Test fun settings() = shoot("09_settings") { SettingsScreen(viewModel(), {}, {}) }

    /** A phone photo of a printed page lying on a desk, with a soft shadow. */
    private fun documentPhoto(name: String, title: String): File {
        val w = 900; val h = 1200
        val bmp = android.graphics.Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        c.drawColor(android.graphics.Color.rgb(92, 64, 44))
        val paper = android.graphics.Path().apply { moveTo(110f, 120f); lineTo(800f, 95f); lineTo(830f, 1110f); lineTo(80f, 1130f); close() }
        c.drawPath(paper, android.graphics.Paint().apply { color = android.graphics.Color.rgb(226, 218, 200) })
        val ink = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(40, 40, 40); textSize = 22f }
        val head = android.graphics.Paint(ink).apply { color = android.graphics.Color.rgb(170, 30, 40); textSize = 34f; isFakeBoldText = true }
        c.save(); c.rotate(-2f, 450f, 600f)
        c.drawText(title, 150f, 220f, head)
        val words = "Students should write their roll number course code and semester clearly on the first page of every assignment".split(" ")
        for (line in 0 until 26) c.drawText(words.shuffled(java.util.Random(line.toLong())).take(9).joinToString(" "), 150f, 280f + line * 30f, ink)
        c.restore()
        // A hand shadow over one corner.
        c.drawRect(0f, 0f, w.toFloat(), 520f, android.graphics.Paint().apply {
            shader = android.graphics.LinearGradient(w.toFloat(), 0f, 380f, 520f, android.graphics.Color.argb(120, 0, 0, 0), android.graphics.Color.TRANSPARENT, android.graphics.Shader.TileMode.CLAMP)
        })
        return File(app.cacheDir, name).apply { outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
    }

    /** The scan view model the screen will use, filled with three photographed pages. */
    private fun scanPages(): ToolViewModel {
        val vm = androidx.lifecycle.ViewModelProvider(compose.activity, object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T = ToolViewModel(app, Tool.SCAN) as T
        })["scan", ToolViewModel::class.java]
        listOf("Assignment 1" to ImageFilter.BLACK_WHITE, "Research notes" to ImageFilter.WHITEN, "Reading list" to ImageFilter.GRAYSCALE).forEachIndexed { i, (title, filter) ->
            val file = documentPhoto("doc$i.jpg", title)
            val corners = DocumentDetector.detect(com.naeemhashmi.pdfeditor.core.pdf.ImageDecoder.decode(file, 1000))
            vm.pages += PageItem(i + 1L, -2, 0, image = file, corners = corners, filter = filter, recommended = ImageFilter.BLACK_WHITE, selected = i == 1)
        }
        return vm
    }

    @Test fun scanPagesGrid() {
        scanPages()
        val appVm = androidx.lifecycle.ViewModelProvider(compose.activity)[AppViewModel::class.java]
        shoot("10_scan_pages", waitMs = 3000) { ScanReviewScreen(appVm, {}, {}) }
    }

    @Test fun pageViewerWithFilters() {
        val vm = scanPages()
        shootTopWindow("11_page_viewer", waitMs = 4000) { PageViewer(vm, 0, onDismiss = {}, showFiltersAtStart = true, onRetake = {}) }
    }

    @Test fun cropDialog() {
        val vm = scanPages()
        shootTopWindow("14_crop", waitMs = 2000) { CropDialog(vm.pages[0].image!!, vm.pages[0].corners, {}, {}) }
    }

    @Test fun files() = shoot("13_files") { FilesScreen(viewModel(), {}, { _, _ -> }) }


}
