package com.naeemhashmi.pdfeditor.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.naeemhashmi.pdfeditor.ui.document.AccessibleSourceEditor
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GranularEditingTest {
    @get:Rule val compose = createComposeRule()

    @Test fun lineEditingChangesOnlyTheChosenUnitAndCancelKeepsTheSource() {
        val source = mutableStateOf("First\r\nSecond\r\nThird")
        compose.setContent { AccessibleSourceEditor(source.value, { source.value = it }) }
        compose.onNodeWithContentDescription("Editing mode").performClick()
        compose.onNodeWithText("Lines").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("2. Second").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("2. Second").performClick()
        compose.onNodeWithText("Text").performTextReplacement("Changed")
        compose.onNodeWithText("Apply").performClick()
        compose.runOnIdle { assertEquals("First\r\nChanged\r\nThird", source.value) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("2. Changed").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("2. Changed").performClick()
        compose.onNodeWithText("Text").performTextReplacement("Discarded")
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertEquals("First\r\nChanged\r\nThird", source.value) }
    }
}
