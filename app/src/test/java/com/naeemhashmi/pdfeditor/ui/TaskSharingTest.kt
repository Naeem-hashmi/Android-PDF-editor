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
        compose.onNodeWithContentDescription("Remove from list (keep files)").assertExists()
    }
}
