package com.naeemhashmi.pdfeditor.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.core.image.ImageFilter
import com.naeemhashmi.pdfeditor.ui.tools.PageImage
import com.naeemhashmi.pdfeditor.ui.tools.PageItem
import com.naeemhashmi.pdfeditor.ui.tools.ToolViewModel
import com.naeemhashmi.pdfeditor.ui.tools.rememberPageImage
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** Changing a page's filter must change the picture on screen (it used to keep the old one). */
@RunWith(RobolectricTestRunner::class)
class PageImageTest {

    @get:Rule val compose = createComposeRule()

    @Test fun choosingAFilterUpdatesThePagePicture() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val file = File(app.cacheDir, "page.jpg")
        Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(200, 185, 160)) // warm, grey paper
            Canvas(this).drawRect(40f, 60f, 260f, 80f, Paint().apply { color = Color.rgb(40, 40, 40) })
        }.let { b -> file.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) } }
        val vm = ToolViewModel(app, Tool.SCAN)
        vm.pages += PageItem(1, -2, 0, image = file)

        var shown: PageImage? = null
        compose.setContent { shown = rememberPageImage(vm, vm.pages[0], 300) }
        waitFor { shown?.current == true }
        val before = shown!!.bitmap!!.let { it.getPixel(it.width / 2, it.height * 3 / 4) }

        vm.setFilter(ImageFilter.WHITEN, vm.pages[0].id)
        waitFor { shown?.current == true && shown?.bitmap?.let { it.getPixel(it.width / 2, it.height * 3 / 4) } != before }
        val after = shown!!.bitmap!!.let { it.getPixel(it.width / 2, it.height * 3 / 4) }
        assertNotEquals(before, after)
        assertTrue("paper should turn white, was ${Color.red(after)}", Color.red(after) > 245)
    }

    /** Filters run on a background thread: give it real time, then let the UI catch up. */
    private fun waitFor(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < end) {
            compose.waitForIdle()
            if (condition()) return
            Thread.sleep(100)
        }
        throw AssertionError("timed out")
    }
}
