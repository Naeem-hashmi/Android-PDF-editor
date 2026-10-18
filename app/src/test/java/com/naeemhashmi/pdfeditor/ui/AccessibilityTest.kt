package com.naeemhashmi.pdfeditor.ui

import android.app.Application
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.ui.components.ChoiceChips
import com.naeemhashmi.pdfeditor.ui.home.HomeScreen
import com.naeemhashmi.pdfeditor.ui.theme.PdfEditorTheme
import com.naeemhashmi.pdfeditor.ui.tools.PageGrid
import com.naeemhashmi.pdfeditor.ui.tools.ToolViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollAction

@RunWith(RobolectricTestRunner::class)
class AccessibilityTest {

    @get:Rule val compose = createComposeRule()

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    @Test fun homeListsEveryToolAsAClickableCardUnderHeadings() {
        val opened = mutableListOf<Tool>()
        compose.setContent { PdfEditorTheme(dynamicColor = false) { HomeScreen(null, {}, { opened += it }) } }

        compose.onNode(hasText("PDF Editor") and isHeading).assertExists()
        for (tool in Tool.entries) {
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(tool.title))
            compose.onNodeWithText(tool.title).assertHasClickAction()
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Security"))
        compose.onNode(hasText("Security") and isHeading).assertExists()

        compose.onNode(hasScrollAction()).performScrollToNode(hasText(Tool.COMPRESS.title))
        compose.onNodeWithText(Tool.COMPRESS.title).performClick()
        assertEquals(listOf(Tool.COMPRESS), opened)
    }

    @Test fun choiceChipsAreRadioButtonsWithSelectedState() {
        compose.setContent {
            var choice by mutableStateOf("A4")
            PdfEditorTheme(dynamicColor = false) {
                ChoiceChips("Page size", listOf("A4", "Letter"), choice, { choice = it }) { it }
            }
        }
        val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        compose.onNode(hasText("A4") and radio, useUnmergedTree = false).assertIsSelected()
        compose.onNode(hasText("Letter") and radio).assertIsNotSelected().performClick()
        compose.onNode(hasText("Letter") and radio).assertIsSelected()
        compose.onNode(hasText("Page size") and isHeading).assertExists()
    }

    @Test fun pagesCanBeReorderedWithoutDraggingThroughAccessibilityActions() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = ToolViewModel(app, Tool.ORGANIZE)
        repeat(3) { vm.addBlankPage() }
        val ids = vm.pages.map { it.id }
        compose.setContent { PdfEditorTheme(dynamicColor = false) { PageGrid(vm, reorderable = true, contentPadding = PaddingValues()) } }

        val first = compose.onNode(hasContentDescription("Page 1 of 3, blank page"))
        first.assert(SemanticsMatcher("has move actions") { node ->
            val labels = node.config.getOrNull(SemanticsActions.CustomActions).orEmpty().map { it.label }
            labels.containsAll(listOf("Move later", "Move to end", "Rotate right", "Delete page")) && "Move earlier" !in labels
        })
        first.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Not selected"))

        // Run "Move to end" exactly as TalkBack would.
        val action = first.fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == "Move to end" }
        compose.runOnIdle { assertTrue(action.action()) }
        assertEquals(listOf(ids[1], ids[2], ids[0]), vm.pages.map { it.id })

        // Tapping (or double-tapping with TalkBack) selects.
        compose.onNodeWithContentDescription("Page 1 of 3, blank page").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithContentDescription("Page 1 of 3, blank page")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Selected"))
        assertEquals(1, vm.selectedCount)
        assertEquals(1, compose.onAllNodesWithText("3").fetchSemanticsNodes().size)
    }
}
