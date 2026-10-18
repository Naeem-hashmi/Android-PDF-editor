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
import com.naeemhashmi.pdfeditor.ui.tools.ImageItem
import com.naeemhashmi.pdfeditor.ui.tools.ImagesToPdfScreen
import com.naeemhashmi.pdfeditor.ui.tools.OrganizeScreen
import com.naeemhashmi.pdfeditor.ui.tools.PdfItem
import com.naeemhashmi.pdfeditor.ui.tools.ToolHost
import com.naeemhashmi.pdfeditor.ui.tools.ToolViewModel
import com.naeemhashmi.pdfeditor.ui.tools.WatermarkScreen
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

    private fun host(appVm: AppViewModel) = ToolHost(appVm, {}, {})

    private fun image(name: String, w: Int, h: Int): File =
        File(app.cacheDir, name).apply { outputStream().use { TestPdfs.noisyBitmap(w, h).compress(Bitmap.CompressFormat.JPEG, 80, it) } }

    @Test fun home() {
        val tasks = listOf(TaskRecord("r", CompressSpec("COMPRESS", "Compress Annual report.pdf", "", "RECOMMENDED", ""), TaskStatus.RUNNING, 0.42f, "Optimising page 5 of 12"))
        shoot("01_tools") { HomeScreen(tasks, {}, {}) }
    }

    @Test @Config(qualifiers = "w400dp-h860dp-night-xhdpi")
    fun homeDark() = shoot("02_tools_dark", dark = true) { HomeScreen(emptyList(), {}, {}) }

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
            vm.images += ImageItem(i.toLong(), PickedFile(f, n, f.length()), rotation = if (i == 1) 90 else 0)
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
        shoot("06_tasks") { TasksScreen(viewModel()) {} }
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

    @Test fun settings() = shoot("09_settings") { SettingsScreen(viewModel(), {}, {}) }

    @Test fun scanReview() {
        val appVm = compose.activity.let { androidx.lifecycle.ViewModelProvider(it)[AppViewModel::class.java] }
        appVm.pendingScan = listOf(Uri.fromFile(image("scan1.jpg", 900, 1200)), Uri.fromFile(image("scan2.jpg", 900, 1200)))
        shoot("10_scan_review", waitMs = 3000) { ScanReviewScreen(appVm, {}, {}) }
    }

    @Test fun scanFinish() {
        val provider = androidx.lifecycle.ViewModelProvider(compose.activity)
        val appVm = provider[AppViewModel::class.java]
        provider[com.naeemhashmi.pdfeditor.ui.scan.ScanViewModel::class.java].choosingLook = false
        appVm.pendingScan = listOf(Uri.fromFile(image("scan3.jpg", 900, 1200)), Uri.fromFile(image("scan4.jpg", 900, 1200)))
        shoot("11_scan_finish", waitMs = 3000) { ScanReviewScreen(appVm, {}, {}) }
    }

    @Test fun welcome() = shoot("12_welcome") { WelcomeScreen {} }
}
