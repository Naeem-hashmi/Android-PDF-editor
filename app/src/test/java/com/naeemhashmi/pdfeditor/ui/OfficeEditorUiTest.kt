package com.naeemhashmi.pdfeditor.ui

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import com.naeemhashmi.pdfeditor.core.document.DocumentFormat
import com.naeemhashmi.pdfeditor.ui.document.DocumentFile
import com.naeemhashmi.pdfeditor.ui.document.DocumentViewerScreen
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OfficeEditorUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val folder = TemporaryFolder()

    @Test fun officeEditingOpensFromViewerAndProtectsUnsavedEdits() {
        val file = folder.newFile("sample.docx")
        ZipOutputStream(file.outputStream()).use {
            it.putNextEntry(ZipEntry("word/document.xml"))
            it.write("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>Original paragraph</w:t></w:r></w:p></w:body></w:document>""".toByteArray())
            it.closeEntry()
        }
        val original = file.readBytes()
        compose.setContent {
            DocumentViewerScreen(
                DocumentFile(Uri.fromFile(file), file.name, DocumentFormat.WORD.mime),
                DocumentFormat.WORD, {}, {},
            )
        }
        compose.waitUntil(10000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("Original paragraph")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Edit file").assertIsEnabled().performClick()
        try {
            compose.waitUntil(10000) {
                compose.onAllNodes(androidx.compose.ui.test.hasText("Paragraph 1")).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (failure: androidx.compose.ui.test.ComposeTimeoutException) {
            fun describe(node: androidx.compose.ui.semantics.SemanticsNode): String =
                node.config.toString() + "\n" + node.children.joinToString("\n") { describe(it) }
            val state = compose.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().joinToString("\n") { describe(it) }
            val threads = Thread.getAllStackTraces().entries
                .filter { it.key.name.contains("DefaultDispatcher") }
                .joinToString("\n") { it.key.name + "\n" + it.value.joinToString("\n") }
            throw AssertionError("Office editor did not open.\n$state\n$threads", failure)
        }
        compose.onNodeWithContentDescription("Save as").assertDoesNotExist()
        compose.onNodeWithContentDescription("Editing options").performClick()
        compose.onNodeWithText("Save as").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Close menu").performClick()
        compose.onNodeWithText("Paragraph 1").performTextReplacement("Changed paragraph")
        compose.onNodeWithContentDescription("Editing options").performClick()
        compose.onNodeWithText("Save as").assertIsEnabled()
        compose.onNodeWithContentDescription("Close menu").performClick()
        compose.onNodeWithContentDescription("Preview edits").performClick()
        compose.waitUntil(10000) { compose.onAllNodes(androidx.compose.ui.test.hasText("Print preview")).fetchSemanticsNodes().isNotEmpty() }
        assertArrayEquals(original,file.readBytes())
        compose.onNodeWithContentDescription("Close print preview").performClick()
        compose.onNodeWithText("Changed paragraph").assertExists()
        compose.onNodeWithContentDescription("Close Office editor").performClick()
        compose.onNodeWithText("Keep editing").performClick()
        compose.onNodeWithText("Changed paragraph").assertExists()
        compose.onNodeWithContentDescription("Close Office editor").performClick()
        compose.onNodeWithText("Discard").performClick()
        compose.onNodeWithContentDescription("Close Office editor").assertDoesNotExist()
        assertArrayEquals(original, file.readBytes())
    }
}
