package com.naeemhashmi.pdfeditor.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import android.net.Uri
import java.io.File
import com.naeemhashmi.pdfeditor.core.document.DocumentFormat
import com.naeemhashmi.pdfeditor.ui.document.DocumentFile
import com.naeemhashmi.pdfeditor.ui.document.DocumentViewerScreen
import com.naeemhashmi.pdfeditor.ui.common.AddPagesButton
import com.naeemhashmi.pdfeditor.ui.common.AddPagesAction
import com.naeemhashmi.pdfeditor.ui.common.CopyDocumentDialog
import com.naeemhashmi.pdfeditor.ui.common.findTextMatches
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TextActionsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun copyDefaultsToAllAndChangesToCheckedParagraphs() {
        var copied = ""
        compose.setContent {
            CopyDocumentDialog(loadText = { "First\n\nSecond" }, onClose = {}, onCopy = { copied = it; true })
        }
        compose.waitUntil(10000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("First")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Copy all").performClick()
        compose.waitUntil(10000) { copied == "First\n\nSecond" }
        compose.runOnIdle { assertEquals("First\n\nSecond", copied) }
        compose.onNodeWithText("Second").performClick()
        compose.onNodeWithContentDescription("Copy selected (1)").performClick()
        compose.waitUntil(10000) { copied == "Second" }
        compose.runOnIdle { assertEquals("Second", copied) }
        compose.onNodeWithText("Clear").performClick()
        compose.onNodeWithContentDescription("Copy all").assertExists()
        compose.onNodeWithText("Words").performClick()
        compose.onNodeWithContentDescription("Close copy selection").assertExists()
    }

    @Test fun filteringRetainsSelectedItemsAndCopyUsesTheirOriginalIndexes() {
        var copied = ""
        compose.setContent {
            CopyDocumentDialog(loadText = { "First\n\nSecond" }, onClose = {}, onCopy = { copied = it; true })
        }
        compose.waitUntil(10000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("Second")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Second").performClick()
        compose.onNodeWithContentDescription("Search selection").performClick()
        compose.onNodeWithText("Filter text").performTextInput("First")
        compose.waitUntil(10000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("Second")).fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithContentDescription("Copy selected (1)").performClick()
        compose.waitUntil(10000) { copied == "Second" }
        compose.onNodeWithText("1 selected item copied").assertExists()
        compose.onNodeWithText("Clear").performClick()
        compose.onNodeWithContentDescription("Copy all").performClick()
        compose.waitUntil(10000) { copied == "First\n\nSecond" }
    }

    @Test fun menuOutsideAreaCanBeActivatedToClose() {
        compose.setContent { AddPagesButton {} }
        compose.onNodeWithContentDescription("Add pages").performClick()
        compose.onNodeWithContentDescription("Outside menu. Double tap to close").performClick()
        compose.onNodeWithText("Scan pages").assertDoesNotExist()
    }

    @Test fun addPagesButtonHasLabelAndModalCanCloseAndSelect() {
        var picked: AddPagesAction? = null
        compose.setContent { AddPagesButton { picked = it } }
        compose.onNodeWithContentDescription("Add pages").performClick()
        compose.onNodeWithContentDescription("Close menu").performClick()
        compose.onNodeWithText("Scan pages").assertDoesNotExist()
        compose.onNodeWithContentDescription("Add pages").performClick()
        compose.onNodeWithText("Blank page").performClick()
        compose.runOnIdle { assertEquals(AddPagesAction.BLANK, picked) }
        compose.onNodeWithContentDescription("Close menu").assertDoesNotExist()
    }

    @Test fun markdownCanEditSourceAndPreviewChanges() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File.createTempFile("reader-edit-", ".md", context.cacheDir)
        try {
            file.writeText("# Original")
            compose.setContent {
                DocumentViewerScreen(
                    DocumentFile(Uri.fromFile(file), file.name, "text/markdown"),
                    DocumentFormat.MARKDOWN,
                    onBack = {},
                    onOpenAnother = {},
                )
            }
            compose.waitUntil(10000) {
                compose.onAllNodes(androidx.compose.ui.test.hasText("Original")).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("Document options").performClick()
            compose.onNodeWithText("Edit file").performClick()
            compose.onNodeWithText("Markdown source").performTextReplacement("# Updated")
            compose.onNodeWithContentDescription("Save as").assertDoesNotExist()
            compose.onNodeWithContentDescription("Document options").performClick()
            compose.onNodeWithText("Save as").performScrollTo().assertExists()
            compose.onNodeWithContentDescription("Close menu").performClick()
            compose.onNodeWithContentDescription("Text view").performClick()
            compose.waitUntil(10000) {
                compose.onAllNodes(androidx.compose.ui.test.hasText("Updated")).fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals("# Original", file.readText())
        } finally {
            file.delete()
        }
    }

    @Test fun searchKeepsTargetIndexesAndBoundsResults() {
        val found = findTextMatches(sequenceOf(4 to "Hello world", 7 to "Other WORLD"), "world") {}
        assertEquals(listOf(4, 7), found.map { it.index })
        assertEquals(200, findTextMatches((0..1000).asSequence().map { it to "match" }, "match") {}.size)
        assertTrue(findTextMatches(sequenceOf(0 to "text"), "missing") {}.isEmpty())
    }
}
