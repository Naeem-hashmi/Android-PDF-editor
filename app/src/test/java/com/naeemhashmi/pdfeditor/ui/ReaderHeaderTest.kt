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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReaderHeaderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun headerChangesToGranularEditingWithoutReadingControlsAndLoadsNoncontiguousPage() {
        val app = ApplicationProvider.getApplicationContext<PdfEditorApp>()
        val taskId = "header-test"
        app.tasks.repo.add(TaskRecord(taskId,ExtractTextSpec("PDF_TO_TEXT","Read sample","","AUTO","ENGLISH","READER","test"),TaskStatus.FAILED))
        ReaderStore(app.tasks.repo.dir(taskId)).save(ExtractedPage(1,listOf(TextBlock.Paragraph("Saved second page")),TextSource.AI),2)
        val model = AppViewModel(app)
        compose.setContent { ReaderScreen(model,taskId) {} }
        compose.onNodeWithText("Retry page 1").assertExists()
        compose.onNodeWithContentDescription("Editing mode").assertDoesNotExist()
        compose.onNodeWithContentDescription("Next page").performClick()
        compose.onNodeWithText("Saved second page").assertExists()
        compose.onNodeWithContentDescription("Reader options").performClick()
        compose.onNodeWithText("Edit file").performClick()
        compose.onNodeWithContentDescription("Editing mode").performClick()
        compose.onNodeWithText("Words").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("1. Saved").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Reader options").performClick()
        compose.onNodeWithText("Smaller text").assertDoesNotExist()
        compose.onNodeWithText("Larger text").assertDoesNotExist()
        compose.onNodeWithText("Read document").performClick()
        compose.onNodeWithText("Saved second page").assertExists()
    }
}
