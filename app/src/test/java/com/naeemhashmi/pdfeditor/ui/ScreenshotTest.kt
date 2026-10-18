package com.naeemhashmi.pdfeditor.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.core.files.OutputFile
import com.naeemhashmi.pdfeditor.ui.home.HomeScreen
import com.naeemhashmi.pdfeditor.ui.result.ResultScreen
import com.naeemhashmi.pdfeditor.ui.theme.PdfEditorTheme
import com.naeemhashmi.pdfeditor.ui.tools.CompressScreen
import com.naeemhashmi.pdfeditor.ui.tools.OrganizeScreen
import com.naeemhashmi.pdfeditor.ui.tools.ToolViewModel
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

    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun save(name: String) {
        val dir = File(System.getProperty("user.dir"), "build/screenshots").apply { mkdirs() }
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun home() {
        compose.setContent { PdfEditorTheme(dynamicColor = false) { HomeScreen(null, {}, {}) } }
        save("home_light")
    }

    @Test @Config(qualifiers = "w400dp-h860dp-night-xhdpi")
    fun homeDark() {
        compose.setContent { PdfEditorTheme(darkTheme = true, dynamicColor = false) { HomeScreen(null, {}, {}) } }
        save("home_dark")
    }

    @Test fun organize() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = ToolViewModel(app, Tool.ORGANIZE)
        // Give the screen a "document" so the editor (not the picker) is shown.
        val pdf = File(app.cacheDir, "sample.pdf").apply { writeBytes(ByteArray(10)) }
        vm.pdfs += com.naeemhashmi.pdfeditor.ui.tools.PdfItem(1, com.naeemhashmi.pdfeditor.core.files.PickedFile(pdf, "Report.pdf", 1200), 6, false)
        repeat(6) { vm.addBlankPage() }
        vm.toggle(vm.pages[1].id)
        vm.rotate(90, vm.pages[3].id)
        compose.setContent {
            PdfEditorTheme(dynamicColor = false) {
                OrganizeScreen(androidx.lifecycle.viewmodel.compose.viewModel(), vm) {}
            }
        }
        save("organize")
    }

    @Test fun compressPicker() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = ToolViewModel(app, Tool.COMPRESS)
        compose.setContent { PdfEditorTheme(dynamicColor = false) { CompressScreen(androidx.lifecycle.viewmodel.compose.viewModel(), vm) {} } }
        save("compress_empty")
    }

    @Test fun compressOptions() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = ToolViewModel(app, Tool.COMPRESS)
        val pdf = File(app.cacheDir, "scan.pdf").apply { writeBytes(ByteArray(10)) }
        vm.pdfs += com.naeemhashmi.pdfeditor.ui.tools.PdfItem(1, com.naeemhashmi.pdfeditor.core.files.PickedFile(pdf, "Scanned contract.pdf", 8_400_000), 12, false)
        compose.setContent { PdfEditorTheme(dynamicColor = false) { CompressScreen(androidx.lifecycle.viewmodel.compose.viewModel(), vm) {} } }
        save("compress_options")
    }

    @Test fun result() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val file = File(app.filesDir, "outputs/Report_compressed.pdf").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(1_250_000)) }
        val result = JobResult("PDF compressed", "Reduced from 8.0 MB to 1.2 MB, 85% smaller.", listOf(OutputFile(file, "application/pdf")))
        compose.setContent { PdfEditorTheme(dynamicColor = false) { ResultScreen(result, (app as com.naeemhashmi.pdfeditor.PdfEditorApp).fileStore) {} } }
        save("result")
    }
}
