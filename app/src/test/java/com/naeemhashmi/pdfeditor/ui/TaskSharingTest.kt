package com.naeemhashmi.pdfeditor.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.core.tasks.CompressSpec
import com.naeemhashmi.pdfeditor.core.tasks.TaskRecord
import com.naeemhashmi.pdfeditor.core.tasks.TaskStatus
import com.naeemhashmi.pdfeditor.ui.tasks.TasksScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TaskSharingTest {
    @org.junit.Before fun initializeWorkManager() {
        val context = ApplicationProvider.getApplicationContext<PdfEditorApp>()
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(context,
            androidx.work.Configuration.Builder().setMinimumLoggingLevel(android.util.Log.ERROR).build())
    }

    @get:Rule val compose = createComposeRule()

    @Test fun tasksWithoutSavedOutputsDoNotOfferShareActions() {
        val app = AppViewModel(ApplicationProvider.getApplicationContext<PdfEditorApp>())
        app.tasks.repo.add(TaskRecord("no-output", CompressSpec("COMPRESS", "No output task", "", "RECOMMENDED", ""), TaskStatus.DONE))
        compose.setContent { TasksScreen(app, {}) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("No output task").fetchSemanticsNodes().isNotEmpty() }
        val row = compose.onNodeWithText("No output task")
        row.assert(SemanticsMatcher("No share action without a file") { node ->
            node.config[SemanticsActions.CustomActions].none { it.label.startsWith("Share") }
        })
        row.performSemanticsAction(SemanticsActions.OnLongClick) { it() }
        compose.onNodeWithContentDescription("Share files").assertDoesNotExist()
        compose.onNodeWithContentDescription("Delete selected tasks").assertExists()
        compose.onNodeWithContentDescription("Remove from list (keep files)").assertExists()
    }
    @Test fun partialSelectionDeletesOnlyTheSelectedTaskWithoutOutputFiles() {
        val application = ApplicationProvider.getApplicationContext<PdfEditorApp>()
        val model = AppViewModel(application)
        val spec = CompressSpec("COMPRESS","Selected task","","RECOMMENDED","")
        application.tasks.repo.add(TaskRecord("selected-delete",spec,TaskStatus.FAILED))
        application.tasks.repo.add(TaskRecord("keep-task",spec.copy(title = "Keep task"),TaskStatus.DONE))
        val directory = application.tasks.repo.dir("selected-delete")
        java.io.File(directory,"private-result.txt").writeText("Recognized text")
        try {
            compose.setContent { TasksScreen(model,{}) }
            compose.onNodeWithText("Selected task").performSemanticsAction(SemanticsActions.OnLongClick) { it() }
            compose.onNodeWithContentDescription("Select all 2").assertExists()
            compose.onNodeWithContentDescription("Delete selected tasks").performClick()
            compose.onNodeWithText("Delete").performClick()
            compose.waitUntil(5000) { application.tasks.repo.get("selected-delete") == null }
            org.junit.Assert.assertNotNull(application.tasks.repo.get("keep-task"))
            org.junit.Assert.assertFalse(directory.exists())
        } finally { application.tasks.repo.remove("selected-delete");application.tasks.repo.remove("keep-task") }
    }

    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @Test fun recognitionDataDeletionRequiresConfirmationAndKeepsTheOriginalAndNotes() {
        val application = ApplicationProvider.getApplicationContext<PdfEditorApp>()
        val model = AppViewModel(application)
        val id = "delete-recognition"
        val original = java.io.File(application.cacheDir,"original.pdf").apply { writeText("Original") }
        val taskDir = application.tasks.repo.dir(id).apply { mkdirs() }
        java.io.File(taskDir,"private-input.pdf").writeText("Private copy")
        application.tasks.repo.add(TaskRecord(id,com.naeemhashmi.pdfeditor.core.tasks.ExtractTextSpec("PDF_TO_TEXT","Recognized PDF","","AUTO","ENGLISH","READER","sample"),TaskStatus.FAILED))
        val note = com.naeemhashmi.pdfeditor.core.notes.DocumentNote(title = "Keep note",body = "Keep this correction note",origin = com.naeemhashmi.pdfeditor.core.notes.NoteOrigin(taskId = id))
        application.notes.save(note)
        try {
            compose.setContent { TasksScreen(model,{}) }
            val row = compose.onNodeWithText("Recognized PDF")
            compose.waitUntil(5000) { compose.onAllNodesWithText("Recognized PDF").fetchSemanticsNodes().isNotEmpty() }
            row.performCustomAccessibilityActionWithLabel("Delete task data")
            compose.onNodeWithText("Delete task data?").assertExists()
            compose.onNodeWithText("Cancel").performClick()
            org.junit.Assert.assertNotNull(application.tasks.repo.get(id))
            row.performCustomAccessibilityActionWithLabel("Delete task data")
            compose.onNodeWithText("Delete").performClick()
            compose.waitUntil(5000) { application.tasks.repo.get(id) == null }
            org.junit.Assert.assertFalse(taskDir.exists())
            org.junit.Assert.assertEquals("Original",original.readText())
            org.junit.Assert.assertEquals(note.body,application.notes.read(note.id).body)
        } finally { application.tasks.repo.remove(id);application.notes.delete(note.id);original.delete() }
    }

}
