package com.naeemhashmi.pdfeditor.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.core.speech.*
import com.naeemhashmi.pdfeditor.ui.speech.*
import com.naeemhashmi.pdfeditor.ui.theme.PdfEditorTheme
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SpeechTransportTest {
    @get:Rule val compose = createComposeRule()
    @Test fun goToPageRejectsOutOfRangeValuesAndUsesTheValidatedPage() {
        var target = -1
        var closed = false
        compose.setContent { PdfEditorTheme { GoToReadingPage(SpeechPages(0,4) { target = it }) { closed = true } } }
        compose.onNodeWithText("Page number, 1 to 4").performTextReplacement("9")
        compose.onNodeWithText("Go").assertIsNotEnabled()
        compose.onNodeWithText("Page number, 1 to 4").performTextReplacement("3")
        compose.onNodeWithText("Go").performClick()
        assertEquals(2,target);assertTrue(closed)
    }

    @Test fun fiveControlsShareOneRowAndSliderHasItsOwnAccessiblePosition() {
        val context = ApplicationProvider.getApplicationContext<PdfEditorApp>()
        val controller = SpeechController(context) { _,callback ->
            callback.ready("sample",emptyList(),listOf(SpeechVoiceInfo("en","en-US","English",false)),"en")
            object : SpeechBackend {
                override val inputLimit = 400
                override fun configure(voice: SpeechVoiceInfo?,rate: Float) = true
                override fun speak(text: String,id: String) = true
                override fun synthesize(text: String,id: String,file: java.io.File) = false
                override fun stop() {}
                override fun close() {}
            }
        }
        var page = -1
        controller.load("sample","One sentence. Another sentence.")
        try {
            compose.setContent { PdfEditorTheme { SpeechPlayer(controller,pages = SpeechPages(1,3) { page = it }) } }
            val labels = listOf("Previous page","Previous sentence","Play reading","Next sentence","Next page")
            val bounds = labels.map { compose.onNodeWithContentDescription(it).fetchSemanticsNode().boundsInRoot }
            assertTrue(bounds.all { kotlin.math.abs(it.center.y-bounds[0].center.y) < 2f })
            assertTrue(bounds.zipWithNext().all { (a,b) -> a.right <= b.left+1f })
            assertTrue(compose.onNodeWithContentDescription("Reading position").fetchSemanticsNode().boundsInRoot.bottom <= bounds[2].top+2f)
            compose.onNodeWithContentDescription("Next page").performClick();assertEquals(2,page)
            compose.onNodeWithContentDescription("Speech speed").assertDoesNotExist()
            compose.onNodeWithText("Next").assertDoesNotExist()
        } finally { controller.close() }
    }
}
