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
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.material3.Text
import androidx.compose.material.icons.outlined.Share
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
import com.naeemhashmi.pdfeditor.ui.tools.SelectionBar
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

    @Test fun eachPageHasItsOwnCheckboxAndCanBeReorderedWithoutGestures() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = ToolViewModel(app, Tool.ORGANIZE)
        repeat(3) { vm.addBlankPage() }
        val ids = vm.pages.map { it.id }
        compose.setContent {
            PdfEditorTheme(dynamicColor = false) {
                androidx.compose.foundation.layout.Column {
                    SelectionBar(vm)
                    PageGrid(vm, reorderable = true, contentPadding = PaddingValues())
                }
            }
        }

        val first = hasContentDescription("Page 1 of 3, blank page")
        val labels = actionLabels(first)
        assertTrue(labels.toString(), labels.containsAll(listOf("Move later", "Move to end", "Rotate right", "Delete page")))
        assertTrue("Move earlier" !in labels)
        // Double-tap with TalkBack opens the page.
        assertEquals("Open page", compose.onNode(first).fetchSemanticsNode().config[SemanticsActions.OnClick].label)

        // The checkbox is its own TalkBack stop.
        val checkbox = hasContentDescription("Select page 1") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)
        compose.onNode(checkbox).assertIsOff().performClick()
        compose.onNode(checkbox).assertIsOn()
        assertEquals(1, vm.selectedCount)

        // Select all, then clear.
        compose.onNode(hasText("Select all")).performClick()
        assertEquals(3, vm.selectedCount)
        compose.onNodeWithText("Clear").performClick()
        assertEquals(0, vm.selectedCount)

        compose.runOnIdle { compose.onNode(first).fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == "Move to end" }.action() }
        assertEquals(listOf(ids[1], ids[2], ids[0]), vm.pages.map { it.id })
    }

    @Test fun tappingAPageOpensThePageViewer() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = ToolViewModel(app, Tool.ORGANIZE)
        repeat(2) { vm.addBlankPage() }
        compose.setContent { PdfEditorTheme(dynamicColor = false) { PageGrid(vm, reorderable = true, contentPadding = PaddingValues()) } }
        compose.onNode(hasContentDescription("Page 2 of 2, blank page")).performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Page 2 of 2").assertExists()
        compose.onNode(hasContentDescription("Close page view")).assertHasClickAction()
        compose.onNode(hasContentDescription("Rotate page right")).performClick()
        assertEquals(90, vm.pages[1].rotation)
        compose.onNode(hasText("Previous")).performClick()
        compose.onNodeWithText("Page 1 of 2").assertExists()
        // Per-page filters: the strip is a group of radio buttons.
        compose.onNode(hasContentDescription("Filter: Original")).performClick()
        compose.onNode(hasContentDescription("Auto enhance", substring = true)).performClick()
        assertEquals(com.naeemhashmi.pdfeditor.core.image.ImageFilter.ENHANCE, vm.pages[0].filter)
        assertEquals(com.naeemhashmi.pdfeditor.core.image.ImageFilter.ORIGINAL, vm.pages[1].filter)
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

    @Test fun fileRowsOfferTheirActionsToTalkBackAndSelectOnLongPress() {
        val done = mutableListOf<String>()
        var selected by mutableStateOf(false)
        compose.setContent {
            PdfEditorTheme(dynamicColor = false) {
                com.naeemhashmi.pdfeditor.ui.common.SelectableCard(
                    selected = selected, selecting = selected, openLabel = "Open", moreDescription = "More actions for Notes.pdf",
                    actions = listOf(
                        com.naeemhashmi.pdfeditor.ui.common.ItemAction("Open with another app", androidx.compose.material.icons.Icons.Outlined.Share) { done += "open with" },
                        com.naeemhashmi.pdfeditor.ui.common.ItemAction("Delete from phone", androidx.compose.material.icons.Icons.Outlined.Share, destructive = true) { done += "delete" },
                    ),
                    onOpen = { done += "open" }, onToggle = { selected = !selected },
                    leading = {},
                ) { Text("Notes.pdf") }
            }
        }
        val row = hasText("Notes.pdf")
        val labels = actionLabels(row)
        assertTrue(labels.toString(), labels.containsAll(listOf("Open with another app", "Delete from phone", "Select")))
        assertEquals("Open", compose.onNode(row).fetchSemanticsNode().config[SemanticsActions.OnClick].label)
        compose.runOnIdle { compose.onNode(row).fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == "Open with another app" }.action() }
        assertEquals(listOf("open with"), done)
        // Long-press selects; then a tap toggles instead of opening.
        compose.onNode(row).performSemanticsAction(SemanticsActions.OnLongClick)
        assertTrue(selected)
        compose.onNode(row).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Selected"))
        compose.onNode(row).performClick()
        assertTrue(!selected)
        // The ⋮ menu is its own button.
        compose.onNode(hasContentDescription("More actions for Notes.pdf")).assertHasClickAction()
    }

    @Test fun imagesToPdfOpensTheFullPageViewer() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = ToolViewModel(app, Tool.IMAGES_TO_PDF)
        listOf("Notes page.jpg", "Chart.jpg").forEachIndexed { i, n ->
            val f = java.io.File(app.cacheDir, "photo$i.jpg")
            android.graphics.Bitmap.createBitmap(120, 160, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.LTGRAY) }
                .let { b -> f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) } }
            vm.pages += com.naeemhashmi.pdfeditor.ui.tools.PageItem(i + 1L, -2, 0, image = f, name = n)
        }
        compose.setContent {
            PdfEditorTheme(dynamicColor = false) {
                com.naeemhashmi.pdfeditor.ui.tools.ImagesToPdfScreen(com.naeemhashmi.pdfeditor.ui.tools.ToolHost(AppViewModel(app), {}, {}), vm)
            }
        }
        compose.onNode(hasText("Notes page.jpg")).performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Page 1 of 2").assertExists()
        compose.onNode(hasText("Next")).performClick()
        compose.onNodeWithText("Page 2 of 2").assertExists()
        compose.onNode(hasContentDescription("Rotate page right")).performClick()
        assertEquals(90, vm.pages[1].rotation)
        compose.onNode(hasContentDescription("Crop and straighten page")).assertHasClickAction()
    }
}
