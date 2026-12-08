package com.naeemhashmi.pdfeditor.ui

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.PdfEditorApp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OpenWithFlowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val folder = TemporaryFolder()
    private val app get() = ApplicationProvider.getApplicationContext<PdfEditorApp>()
    @Test fun oneSupportedFileOpensDirectlyWithoutAnotherChooser() {
        val file = folder.newFile("sample.txt").apply { writeText("Opened directly") }
        val model = AppViewModel(app)
        model.receive(IncomingFiles(listOf(Uri.fromFile(file)),FileKind.OFFICE,listOf(file.name),listOf("text/plain")))
        compose.setContent { AppNavigation(model) }
        compose.waitUntil(10000) { compose.onAllNodesWithText("Opened directly").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Read / preview").assertDoesNotExist()
        compose.onNodeWithText("Use a tool…").assertDoesNotExist()
        compose.onNodeWithContentDescription("Document options").assertExists()
        assertNull(model.incoming.value)
    }
    @Test fun multipleFilesUseOneFileListAndChosenFileOpens() {
        val files = listOf("first.txt","second.txt").map { name -> folder.newFile(name).apply { writeText("Contents of $name") } }
        val model = AppViewModel(app)
        model.receive(IncomingFiles(files.map(Uri::fromFile),FileKind.OFFICE,files.map { it.name },listOf("text/plain","text/plain")))
        compose.setContent { AppNavigation(model) }
        compose.onNodeWithText("Choose a file").assertExists()
        compose.onNodeWithText("Read / preview").assertDoesNotExist()
        compose.onNodeWithText("second.txt").performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Contents of second.txt").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Choose a file").assertDoesNotExist()
    }
    @Test fun unsupportedFileHasClearExplanationAndCloseAction() {
        val model = AppViewModel(app)
        model.receive(IncomingFiles(listOf(Uri.parse("content://files/unknown")),FileKind.OTHER,listOf("unknown.bin"),listOf("application/octet-stream")))
        compose.setContent { AppNavigation(model) }
        compose.onNodeWithText("Unsupported file").assertExists()
        compose.onNodeWithText("Pagewell can't open this format.",substring = true).assertExists()
        compose.onNodeWithContentDescription("Close menu").performClick()
        compose.onNodeWithText("Unsupported file").assertDoesNotExist()
        assertNull(model.incoming.value)
    }

}
