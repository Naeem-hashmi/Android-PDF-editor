package com.naeemhashmi.pdfeditor.ui

import android.app.Application
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.ui.components.ChoiceChips
import com.naeemhashmi.pdfeditor.ui.components.ToolScaffold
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

@RunWith(RobolectricTestRunner::class)
class AccessibilityTest {

    @get:Rule val compose = createComposeRule()

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    private fun actionLabels(matcher: SemanticsMatcher) =
        compose.onNode(matcher).fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty().map { it.label }

    @Test fun everyToolIsAClickableCardUnderACategoryHeading() {
        val opened = mutableListOf<Tool>()
        compose.setContent { PdfEditorTheme(dynamicColor = false) { HomeScreen(emptyList(), { opened += it }, {}) } }

        compose.onNode(hasText("Pagewell") and isHeading).assertExists()
        for (tool in Tool.entries) {
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(tool.title))
            compose.onNodeWithText(tool.title).assertHasClickAction()
        }
        for (category in ToolCategory.entries) {
            compose.onNode(hasScrollAction()).performScrollToNode(hasText(category.title))
            compose.onNode(hasText(category.title) and isHeading).assertExists()
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(Tool.COMPRESS.title))
        compose.onNodeWithText(Tool.COMPRESS.title).performClick()
        assertEquals(listOf(Tool.COMPRESS), opened)
    }

    @Test fun choiceChipsAreRadioButtonsWithSelectedState() {
        compose.setContent {
            var choice by mutableStateOf("A4")
            PdfEditorTheme(dynamicColor = false) { ChoiceChips("Page size", listOf("A4", "Letter"), choice, { choice = it }) { it } }
        }
        val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        compose.onNode(hasText("A4") and radio).assertIsSelected()
        compose.onNode(hasText("Letter") and radio).assertIsNotSelected().performClick()
        compose.onNode(hasText("Letter") and radio).assertIsSelected()
        compose.onNode(hasText("Page size") and isHeading).assertExists()
    }

    @Test fun pagesCanBePreviewedSelectedAndReorderedWithoutGestures() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = ToolViewModel(app, Tool.ORGANIZE)
        repeat(3) { vm.addBlankPage() }
        val ids = vm.pages.map { it.id }
        compose.setContent { PdfEditorTheme(dynamicColor = false) { PageGrid(vm, reorderable = true, contentPadding = PaddingValues()) } }

        val first = hasContentDescription("Page 1 of 3, blank page")
        val labels = actionLabels(first)
        assertTrue(labels.toString(), labels.containsAll(listOf("Select", "Move later", "Move to end", "Rotate right", "Delete page")))
        assertTrue("Move earlier" !in labels)
        compose.onNode(first).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Not selected"))
        // Double-tap with TalkBack previews the page.
        assertEquals("Preview", compose.onNode(first).fetchSemanticsNode().config[SemanticsActions.OnClick].label)

        // Select through the actions menu, exactly as TalkBack does.
        compose.runOnIdle { compose.onNode(first).fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == "Select" }.action() }
        compose.onNode(first).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Selected"))
        assertEquals(1, vm.selectedCount)

        compose.runOnIdle { compose.onNode(first).fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == "Move to end" }.action() }
        assertEquals(listOf(ids[1], ids[2], ids[0]), vm.pages.map { it.id })
    }

    @Test fun tappingAPageOpensTheFullScreenPreview() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = ToolViewModel(app, Tool.ORGANIZE)
        repeat(2) { vm.addBlankPage() }
        compose.setContent { PdfEditorTheme(dynamicColor = false) { PageGrid(vm, reorderable = true, contentPadding = PaddingValues()) } }
        compose.onNode(hasContentDescription("Page 2 of 2, blank page")).performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Page 2 of 2").assertExists()
        compose.onNode(hasContentDescription("Close preview")).assertHasClickAction()
        compose.onNode(hasContentDescription("Rotate right")).performClick()
        assertEquals(90, vm.pages[1].rotation)
    }

    @Test fun searchOpensInsideTheHeaderAndFilters() {
        compose.setContent { PdfEditorTheme(dynamicColor = false) { HomeScreen(emptyList(), {}, {}) } }
        compose.onNode(hasContentDescription("Search tools")).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("compress")
        compose.onNodeWithText(Tool.COMPRESS.title).assertExists()
        compose.onNodeWithText(Tool.MERGE.title).assertDoesNotExist()
        compose.onNode(hasContentDescription("Close search")).performClick()
        compose.onNode(hasText("Pagewell") and isHeading).assertExists()
    }

    @Test fun everyToolHeaderHasAHelpDialogWithSteps() {
        for (tool in Tool.entries) assertTrue("${tool.name} has no steps", tool.help.steps.isNotEmpty())
        compose.setContent {
            PdfEditorTheme(dynamicColor = false) {
                ToolScaffold(title = Tool.MERGE.title, onBack = {}, help = Tool.MERGE.help) { PaddingValues() }
            }
        }
        compose.onNode(hasContentDescription("How to use ${Tool.MERGE.title}")).performClick()
        compose.onNodeWithText(Tool.MERGE.help.steps.first(), substring = true).assertExists()
    }

    @Test fun welcomeScreenGreetsArzoAndStarts() {
        var started = false
        compose.setContent { PdfEditorTheme(dynamicColor = false) { WelcomeScreen { started = true } } }
        compose.onNode(hasText("Welcome, my dear Arzo") and isHeading).assertExists()
        compose.onNodeWithText("This is for you. Only for you.").assertExists()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Let's begin"))
        compose.onNodeWithText("Let's begin").performClick()
        assertTrue(started)
    }
}
