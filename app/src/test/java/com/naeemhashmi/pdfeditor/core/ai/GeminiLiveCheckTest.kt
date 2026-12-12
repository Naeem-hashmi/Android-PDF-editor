package com.naeemhashmi.pdfeditor.core.ai

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Explicit opt-in only: two billable image requests, using synthetic local JPEG input. */
@RunWith(RobolectricTestRunner::class)
class GeminiLiveCheckTest {
    @Test fun configuredKeyRecognizesOnePageAndTenResumedDocumentPages() = runBlocking {
        assumeTrue("Live Gemini check needs explicit opt-in",System.getenv("PAGEWELL_RUN_LIVE_OCR") == "1")
        val key = System.getenv("GEMINI_API_KEY").orEmpty()
        assumeTrue("GEMINI_API_KEY is unavailable",key.isNotBlank())
        OcrDiagnostics.setEnabled(false)
        try {
            val jpeg = File(System.getenv("PAGEWELL_LIVE_OCR_IMAGE") ?: "/tmp/pagewell-live-ocr/sample.jpg").readBytes()
            check(jpeg.size in 100..2_000_000 && jpeg[0] == 0xff.toByte() && jpeg[1] == 0xd8.toByte())
            val client = AiOcrClient()
            val models = client.models(AiProvider.GEMINI,key)
            val specified = System.getenv("GEMINI_OCR_MODEL")?.takeIf { it.isNotBlank() }
            val selected = if (specified != null) models.firstOrNull { it.id == specified }
                else models.filter { it.id.contains("flash",true) }.maxByOrNull { it.id }
            checkNotNull(selected) { "No requested compatible model in provider list" }
            val config = AiOcrConfig(AiProvider.GEMINI,selected.id,10,1200,selected.outputTokenLimit?.coerceAtMost(8192) ?: 8192)
            val single = client.recognize(config,key,listOf(AiPageImage(17,jpeg)))
            check(single.pages.single().number == 17)
            check(single.pages.single().text.uppercase().replace(Regex("[^A-Z0-9]"),"") == "PAGEWELL123")
            val batch = client.recognize(config,key,(11..20).map { AiPageImage(it,jpeg) })
            check(batch.pages.map { it.number } == (11..20).toList())
            check(batch.pages.all { it.text.uppercase().replace(Regex("[^A-Z0-9]"),"") == "PAGEWELL123" })
            println("Live Gemini check passed: one page and ten request-local attachments mapped to document pages 11–20.")
        } catch (failure: Exception) {
            // Never attach raw provider exceptions: proxy-secret values are opaque locally.
            val detail = when {
                failure is AiApiException -> "HTTP ${failure.status}"
                failure.message.orEmpty().contains("MAX_TOKENS") -> "MAX_TOKENS"
                else -> failure.javaClass.simpleName
            }
            throw AssertionError("Live Gemini check did not pass: $detail. No key or provider response was printed.")
        }
    }
}
