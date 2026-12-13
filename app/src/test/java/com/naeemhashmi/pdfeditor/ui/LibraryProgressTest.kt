package com.naeemhashmi.pdfeditor.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.naeemhashmi.pdfeditor.core.ocr.OcrLanguage
import com.naeemhashmi.pdfeditor.core.tasks.*
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LibraryProgressTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun ocrProgressFailureRetryAndReviewAreAccessible() {
        val spec =
            ExtractTextSpec(
                "PDF_TO_TEXT",
                "Sample",
                "sample.pdf",
                "AUTO",
                "URDU",
                "READER",
                "sample",
            )
        val state =
            mutableStateOf(TaskRecord("sample", spec, TaskStatus.RUNNING, 0.5f, "Page 3 of 6"))
        var retried = false
        var reviewed = false
        var continued = false
        compose.setContent {
            Column {
                PublishSource(
                    OcrLanguage.URDU,
                    {},
                    {},
                    false,
                    "",
                    state.value,
                    { retried = true },
                    { reviewed = true },
                    { continued = true },
                )
            }
        }
        compose.onNodeWithText("Offline OCR · Page 3 of 6").assertExists()
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(0.5f, 0f..1f))).assertExists()
        compose.onNodeWithText("Continue to book details").assertDoesNotExist()
        compose.runOnIdle {
            state.value = state.value.copy(status = TaskStatus.FAILED, error = "PDF is locked")
        }
        compose.onNodeWithText("PDF is locked").assertExists()
        compose.onNodeWithText("Retry OCR").performClick()
        compose.runOnIdle { state.value = state.value.copy(status = TaskStatus.DONE, error = null) }
        compose.onNodeWithText("Review text").performClick()
        compose.onNodeWithText("Continue to book details").performClick()
        compose.runOnIdle { assertTrue(retried && reviewed && continued) }
    }
}
