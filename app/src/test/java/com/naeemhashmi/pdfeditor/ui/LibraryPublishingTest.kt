package com.naeemhashmi.pdfeditor.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.core.ai.*
import java.net.SocketTimeoutException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LibraryPublishingTest {
    @Test
    fun timeoutsAndRejectionsGiveSpecificRecovery() {
        val timeout =
            publishingError(
                LibraryHttpError(500, "57014", "canceling statement due to statement timeout"),
                true,
            )
        assertTrue(timeout.contains("time") && timeout.contains("57014"))
        assertTrue(publishingError(SocketTimeoutException(), true).contains("My uploads"))
        assertTrue(
            publishingError(LibraryHttpError(400, "P0001", "Daily limit reached"))
                .contains("24 hours")
        )
        assertTrue(publishingError(AiApiException(429)).contains("429"))
        assertTrue(publishingError(AiApiException(401)).contains("key"))
        assertEquals(
            "reason_required",
            (runCatching { publicationResult("\"reason_required\"") }.exceptionOrNull()
                    as PublishProblem)
                .kind,
        )
        assertTrue(publicationResult("\"pending\"").contains("review"))
        assertTrue(publicationResult("\"published\"").contains("published"))
        assertTrue(runCatching { publicationResult("unexpected") }.isFailure)
    }

    @Test
    fun validatePagesFieldsAndSampleBoundary() {
        assertTrue(checkBookPage("اردو", 1, 2) > 8)
        assertTrue(runCatching { checkBookPage("a".repeat(100001), 2, 0) }.isFailure)
        assertTrue(runCatching { checkBookPage("page", 50, 7999999) }.isFailure)
        assertTrue(runCatching { checkBookPage("a\u0000", 1, 0) }.isFailure)
        val fields = mapOf("title" to "Title", "author" to "Author")
        assertNotNull(publicationValidation(fields, false, false, false))
        assertNotNull(publicationValidation(fields, true, true, false))
        assertNotNull(publicationValidation(fields, true, false, true))
        assertNull(publicationValidation(fields, true, false, false))
        assertEquals(mapOf(2 to "abc"), bookSample(listOf("", "abc")))
        assertTrue(bookSample(List(10) { "" } + "forbidden").isEmpty())
    }

    @Test
    fun publicationLogsContainOnlySafeStatusAndRespectOptIn() = runBlocking {
        OcrDiagnostics.initialize(ApplicationProvider.getApplicationContext<Context>())
        OcrDiagnostics.clear()
        OcrDiagnostics.setEnabled(false)
        publicationStep("Test") { Unit }
        assertEquals("", OcrDiagnostics.text())
        OcrDiagnostics.setEnabled(true)
        try {
            publicationStep("Prepare pages") { Unit }
            runCatching {
                publicationStep("Publish book") {
                    throw LibraryHttpError(500, "57014", "private-book-body")
                }
            }
            runCatching {
                publicationStep("AI summary", AiProvider.GEMINI) {
                    throw AiApiException(429, detail = "private-api-key")
                }
            }
            val log = OcrDiagnostics.text()
            assertTrue(log.contains("Completed") && log.contains("57014") && log.contains("429"))
            assertFalse(log.contains("private-"))
        } finally {
            OcrDiagnostics.clear()
            OcrDiagnostics.setEnabled(false)
        }
    }
}
