package com.naeemhashmi.pdfeditor.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.core.reader.ReaderStore
import com.naeemhashmi.pdfeditor.core.tasks.*
import com.naeemhashmi.pdfeditor.core.text.*
import com.naeemhashmi.pdfeditor.ui.reader.ReaderScreen
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReaderRecoveryTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<PdfEditorApp>()
    private val spec get() = ExtractTextSpec("PDF_TO_TEXT","Sample","","AUTO","ENGLISH","READER","sample")
    @Test fun androidBackSavesEditsBeforeLeaving() {
        val id = "back-save"
        app.tasks.repo.add(TaskRecord(id,spec,TaskStatus.DONE))
        val store = ReaderStore(app.tasks.repo.dir(id))
        store.save(ExtractedPage(0,listOf(TextBlock.Paragraph("Original")),TextSource.OCR),1)
        var left = false
        val model = AppViewModel(app)
        compose.setContent { ReaderScreen(model,id) { left = true } }
        compose.onNodeWithContentDescription("Reader options").performClick()
        compose.onNodeWithText("Edit file").performClick()
        compose.onNodeWithText("Page 1 text").performTextReplacement("Saved by Back")
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        assertTrue(left)
        assertEquals("Saved by Back",store.edited(0))
    }
    @Test fun failedPageShowsItsActualErrorAndRetryInsideReader() {
        val id = "page-error"
        app.tasks.repo.add(TaskRecord(id,spec,TaskStatus.FAILED,error = "One unfinished page"))
        ReaderStore(app.tasks.repo.dir(id)).setTotal(1)
        File(app.tasks.repo.dir(id),"ai-status").mkdirs()
        File(app.tasks.repo.dir(id),"ai-status/0.json").writeText("""{"error":"Model does not support image input"}""")
        val model = AppViewModel(app)
        compose.setContent { ReaderScreen(model,id) {} }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Model does not support image input",substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Retry page 1").assertIsEnabled()
        compose.onNodeWithText("Last error: One unfinished page").assertDoesNotExist()
    }
}
