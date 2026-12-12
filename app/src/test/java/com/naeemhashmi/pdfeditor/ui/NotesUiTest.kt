package com.naeemhashmi.pdfeditor.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.core.notes.*
import com.naeemhashmi.pdfeditor.ui.notes.NotesScreen
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotesUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun createSearchOpenSourceAndDeleteKeepTheDocumentAnchor() {
        val app = ApplicationProvider.getApplicationContext<PdfEditorApp>()
        val origin = NoteOrigin("Source PDF",taskId = "source-task",page = 3)
        val sourceNote = DocumentNote(title = "Anchored note",body = "Text from page four",origin = origin)
        app.notes.save(sourceNote)
        var opened: NoteOrigin? = null
        try {
            compose.setContent { NotesScreen(onOpenOrigin = { opened = it }) }
            compose.waitUntil(5000) { compose.onAllNodesWithText("Anchored note").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Anchored note").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithContentDescription("Open source document").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Source PDF · Page 4").assertExists()
            compose.onNodeWithContentDescription("Open source document").performClick()
            assertEquals(origin,opened)
            compose.onNodeWithContentDescription("Create note").performClick()
            compose.onNodeWithContentDescription("Save note").assertIsNotEnabled()
            compose.onNodeWithText("Title").performTextInput("New note")
            compose.onNodeWithText("Note text").performTextInput("A searchable unique phrase")
            compose.onNodeWithContentDescription("Save note").performClick()
            compose.waitUntil(5000) { app.notes.notes.value.any { it.title == "New note" } }
            compose.waitUntil(5000) { compose.onAllNodesWithContentDescription("Save note").fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithContentDescription("Search notes").performClick()
            compose.onNodeWithContentDescription("Search notes").performTextInput("unique phrase")
            compose.waitUntil(5000) { compose.onAllNodesWithText("Anchored note").fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithText("New note").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithContentDescription("Delete note").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Delete note").performClick()
            compose.onNodeWithText("The source document is kept.").assertExists()
            compose.onNodeWithText("Delete",useUnmergedTree = true).performClick()
            compose.waitUntil(5000) { app.notes.notes.value.none { it.title == "New note" } }
            assertEquals(origin,app.notes.read(sourceNote.id).origin)
        } finally { app.notes.notes.value.toList().forEach { app.notes.delete(it.id) } }
    }
}
