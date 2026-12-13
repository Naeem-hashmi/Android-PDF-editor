package com.naeemhashmi.pdfeditor.ui

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.core.storage.AppSettings
import com.naeemhashmi.pdfeditor.core.storage.ReadingMode
import com.naeemhashmi.pdfeditor.core.text.ExtractedPage
import com.naeemhashmi.pdfeditor.core.text.TextBlock
import com.naeemhashmi.pdfeditor.core.text.TextSource
import com.naeemhashmi.pdfeditor.ui.reader.ReaderPageContent
import com.naeemhashmi.pdfeditor.ui.reader.ReaderPageNavigation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReaderAccessibilityTest {
    @get:Rule val compose = createComposeRule()

    private val page = ExtractedPage(
        0,
        listOf(TextBlock.Heading("Chapter", 1), TextBlock.Paragraph("First paragraph"), TextBlock.Paragraph("Second paragraph")),
        TextSource.DIGITAL,
    )

    @Test fun headingsAndParagraphsAreSeparateAndWholePageUsesOneNode() {
        val mode = mutableStateOf(ReadingMode.PARAGRAPHS)
        compose.setContent { ReaderPageContent(page, null, mode.value, 18f) }
        compose.onNodeWithText("Chapter").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText("First paragraph").assertExists()
        compose.onNodeWithText("Second paragraph").assertExists()
        compose.runOnIdle { mode.value = ReadingMode.FULL_PAGE }
        compose.onNodeWithText("First paragraph").assertDoesNotExist()
        compose.onNodeWithText("Chapter\n\nFirst paragraph\n\nSecond paragraph").assertExists()
    }

    @Test fun editedTextIsUsedInBothReadingModes() {
        val mode = mutableStateOf(ReadingMode.PARAGRAPHS)
        compose.setContent { ReaderPageContent(page, "Corrected text\n\nAnother paragraph", mode.value, 18f) }
        compose.onNodeWithText("Corrected text").assertExists()
        compose.onNodeWithText("Chapter").assertDoesNotExist()
        compose.runOnIdle { mode.value = ReadingMode.FULL_PAGE }
        compose.onNodeWithText("Corrected text\n\nAnother paragraph").assertExists()
    }

    @Test fun bottomGoToPageRejectsInvalidPageAndNavigatesToValidPage() {
        val page = mutableStateOf(0)
        compose.setContent { ReaderPageNavigation(page.value, 5) { page.value = it } }
        compose.onNodeWithText("1 / 5").performClick()
        compose.onNodeWithText("Page number, 1 to 5").performTextReplacement("9")
        compose.onNodeWithText("Go").assertIsNotEnabled()
        compose.onNodeWithText("Page number, 1 to 5").performTextReplacement("3")
        compose.onNodeWithText("Go").performClick()
        compose.onNodeWithText("3 / 5").assertExists()
    }

    @Test fun navigationEnablesOnlyValidPages() {
        val page = mutableStateOf(0)
        compose.setContent { ReaderPageNavigation(page.value, 2) { page.value = it } }
        compose.onNodeWithContentDescription("Previous page").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Next page").assertIsEnabled().performClick()
        compose.onNodeWithText("2 / 2").assertExists()
        compose.onNodeWithContentDescription("Next page").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Previous page").assertIsEnabled().performClick()
        compose.onNodeWithText("1 / 2").assertExists()
    }

    @Test fun pageButtonsStayAboveTheBottomInset() {
        compose.setContent {
            Box(Modifier.fillMaxSize().testTag("reader-window"), contentAlignment = Alignment.BottomCenter) {
                ReaderPageNavigation(0, 2, WindowInsets(bottom = 72)) {}
            }
        }
        val bottom = compose.onNodeWithTag("reader-window").fetchSemanticsNode().boundsInRoot.bottom
        val buttonBottom = compose.onNodeWithContentDescription("Next page").fetchSemanticsNode().boundsInRoot.bottom
        assertTrue("The Next button must clear the system navigation area", bottom - buttonBottom >= 72)
    }

    @Test fun largeTextKeepsPageButtonsAndCounterSeparate() {
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(1f, 2f),
            ) { ReaderPageNavigation(0, 2) {} }
        }
        val previous = compose.onNodeWithContentDescription("Previous page").fetchSemanticsNode().boundsInRoot
        val counter = compose.onNodeWithText("1 / 2").fetchSemanticsNode().boundsInRoot
        val next = compose.onNodeWithContentDescription("Next page").fetchSemanticsNode().boundsInRoot
        assertTrue(previous.right <= counter.left)
        assertTrue(counter.right <= next.left)
    }

    @Test fun readingPreferencePersistsAcrossSettingsInstances() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = AppSettings(context)
        val previous = settings.readingMode.value
        try {
            settings.setReadingMode(ReadingMode.FULL_PAGE)
            assertEquals(ReadingMode.FULL_PAGE, AppSettings(context).readingMode.value)
        } finally {
            settings.setReadingMode(previous)
        }
    }
}
