package com.naeemhashmi.pdfeditor.ui

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.naeemhashmi.pdfeditor.core.TestPdfs
import com.naeemhashmi.pdfeditor.ui.viewer.ViewerScreen
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(shadows = [NavigationPdfRenderer::class, NavigationPdfPage::class])
class PdfNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val folder = TemporaryFolder()

    @Test fun savedPdfPageRestoresAndUpdatesWithoutWaitingForAnInactiveLayout() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<com.naeemhashmi.pdfeditor.PdfEditorApp>()
        app.settings.setPdfSinglePage(true)
        val file = TestPdfs.textPdf(folder.newFile("remember-page.pdf"),2)
        val uri = Uri.fromFile(file)
        val positions = com.naeemhashmi.pdfeditor.core.storage.ReadingPositions(app)
        positions.save("pdf:$uri",1)
        compose.setContent { ViewerScreen(uri,file.name,{}, { _,_ -> },{ _,_ -> },{ _,_ -> }) }
        compose.waitUntil(10000) { compose.onAllNodesWithText("2 / 2").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Previous page").performClick()
        compose.waitUntil(5000) { positions.read("pdf:$uri").index == 0 }
        compose.onNodeWithText("1 / 2").assertExists()
    }

    @Test fun continuousPdfRestoresAndTracksTheVisiblePage() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<com.naeemhashmi.pdfeditor.PdfEditorApp>()
        app.settings.setPdfSinglePage(false)
        val file = TestPdfs.textPdf(folder.newFile("remember-continuous.pdf"),2)
        val uri = Uri.fromFile(file)
        val positions = com.naeemhashmi.pdfeditor.core.storage.ReadingPositions(app)
        positions.save("pdf:$uri",1)
        compose.setContent { ViewerScreen(uri,file.name,{}, { _,_ -> },{ _,_ -> },{ _,_ -> }) }
        compose.waitUntil(10000) {
            compose.onAllNodesWithTag("pdf_page_list").fetchSemanticsNodes().firstOrNull()?.let {
                it.config[androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange].value() > 0.5f
            } == true
        }
        compose.onNodeWithTag("pdf_page_list").performScrollToIndex(0)
        compose.waitUntil(5000) { positions.read("pdf:$uri").index == 0 }
    }

    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @Test fun zoomRemainsAvailableThroughAccessibilityActionsWithoutToolbarButtons() {
        val file = TestPdfs.textPdf(folder.newFile("accessible-zoom.pdf"),2)
        compose.setContent { ViewerScreen(Uri.fromFile(file),file.name,{}, { _,_ -> },{ _,_ -> },{ _,_ -> }) }
        compose.waitUntil(10000) { compose.onAllNodesWithContentDescription("Page 1 of 2",substring = true).fetchSemanticsNodes().isNotEmpty() }
        val page = compose.onNodeWithContentDescription("Page 1 of 2",substring = true)
        page.performCustomAccessibilityActionWithLabel("Zoom in")
        page.assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription,"Zoom 150 percent"))
        page.performCustomAccessibilityActionWithLabel("Reset zoom")
        page.assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription,"Zoom 100 percent"))
        compose.onNodeWithText("Zoom in").assertDoesNotExist()
    }

    @Test
    @org.robolectric.annotation.Config(qualifiers = "w700dp-h360dp-xhdpi")
    fun singlePageFitsTheBottomOfATallPageInALandscapeWindow() {
        val file = TestPdfs.textPdf(folder.newFile("landscape.pdf"), 2)
        compose.setContent { ViewerScreen(Uri.fromFile(file), file.name, {}, { _, _ -> }, { _, _ -> }, { _, _ -> }) }
        compose.waitUntil(10000) { compose.onAllNodesWithContentDescription("More options").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("One page at a time").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Close menu").performClick()
        // The native fixture paints the bottom of each page blue. It must stay visible in Fit mode.
        compose.waitUntil(5000) {
            var bottomVisible = false
            compose.runOnIdle {
                val view = compose.activity.window.decorView
                val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
                view.draw(android.graphics.Canvas(bitmap))
                loop@ for (y in 0 until bitmap.height step 4) for (x in 0 until bitmap.width step 4) {
                    if (bitmap.getPixel(x, y) == android.graphics.Color.BLUE) { bottomVisible = true; break@loop }
                }
                bitmap.recycle()
            }
            bottomVisible
        }
    }

    @Test fun continuousModeHasNoFooterAndSinglePageHasExactlyOneNavigationRow() {
        val file = TestPdfs.textPdf(folder.newFile("pages.pdf"), 2)
        compose.setContent { ViewerScreen(Uri.fromFile(file), file.name, {}, { _, _ -> }, { _, _ -> }, { _, _ -> }) }
        try {
            compose.waitUntil(10000) { compose.onAllNodesWithContentDescription("More options").fetchSemanticsNodes().isNotEmpty() }
        } catch (failure: ComposeTimeoutException) {
            throw AssertionError(compose.onRoot().printToString(), failure)
        }
        compose.onNodeWithContentDescription("Next page").assertDoesNotExist()
        compose.onNodeWithContentDescription("Previous page").assertDoesNotExist()
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("One page at a time").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Close menu").performClick()
        compose.onAllNodesWithText("1 / 2").assertCountEquals(1)
        compose.onNodeWithContentDescription("Previous page").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Next page").performClick()
        compose.onNodeWithText("2 / 2").assertExists()
        compose.onNodeWithContentDescription("Next page").assertIsNotEnabled()
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("One page at a time").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Close menu").performClick()
        compose.onNodeWithContentDescription("Next page").assertDoesNotExist()
        compose.onNodeWithContentDescription("Previous page").assertDoesNotExist()
    }
}

// Android PDFium requires Android FileDescriptor APIs absent from the host JDK.
// These shadows test real viewer loading/navigation with a simulated native renderer.
@org.robolectric.annotation.Implements(android.graphics.pdf.PdfRenderer::class)
class NavigationPdfRenderer {
    @org.robolectric.annotation.Implementation fun __constructor__(descriptor: android.os.ParcelFileDescriptor) { }
    @org.robolectric.annotation.Implementation fun getPageCount() = 2
    @org.robolectric.annotation.Implementation fun openPage(index: Int): android.graphics.pdf.PdfRenderer.Page =
        org.robolectric.shadow.api.Shadow.newInstanceOf(android.graphics.pdf.PdfRenderer.Page::class.java)
    @org.robolectric.annotation.Implementation fun close() { }
}

@org.robolectric.annotation.Implements(android.graphics.pdf.PdfRenderer.Page::class)
class NavigationPdfPage {
    @org.robolectric.annotation.Implementation fun getWidth() = 612
    @org.robolectric.annotation.Implementation fun getHeight() = 792
    @org.robolectric.annotation.Implementation fun render(bitmap: android.graphics.Bitmap, clip: android.graphics.Rect?, transform: android.graphics.Matrix?, mode: Int) {
        bitmap.eraseColor(android.graphics.Color.WHITE)
        android.graphics.Canvas(bitmap).drawRect(0f, bitmap.height * 0.9f, bitmap.width.toFloat(), bitmap.height.toFloat(),
            android.graphics.Paint().apply { color = android.graphics.Color.BLUE })
    }
    @org.robolectric.annotation.Implementation fun close() { }
}
