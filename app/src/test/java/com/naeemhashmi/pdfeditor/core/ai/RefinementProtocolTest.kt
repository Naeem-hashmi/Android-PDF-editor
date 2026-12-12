package com.naeemhashmi.pdfeditor.core.ai

import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.PdfEditorApp
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RefinementProtocolTest {
    @Test fun diagnosticsRequireOptInRedactCredentialsAndBoundStorage() {
        OcrDiagnostics.initialize(ApplicationProvider.getApplicationContext<PdfEditorApp>())
        OcrDiagnostics.clear();OcrDiagnostics.setEnabled(false)
        OcrDiagnostics.record(AiProvider.GEMINI,"models/test","HTTP 400",4,"secret-key","secret-key private text")
        assertEquals("",OcrDiagnostics.text())
        try {
            OcrDiagnostics.setEnabled(true)
            OcrDiagnostics.record(AiProvider.GEMINI,"models/test","HTTP 400",4,"secret-key","secret-key private text")
            assertFalse(OcrDiagnostics.text().contains("private text"))
            OcrDiagnostics.setRawResponses(true)
            repeat(90) { OcrDiagnostics.record(AiProvider.GEMINI,"models/test","HTTP 400 secret-key",4,"secret-key","secret-key " + "sample ".repeat(4000)) }
            val log = OcrDiagnostics.text()
            assertFalse(log.contains("secret-key"));assertTrue(log.contains("[REDACTED]"))
            assertTrue(log.lines().size <= 64);assertTrue(log.toByteArray().size <= 256_000)
            OcrDiagnostics.setEnabled(false);OcrDiagnostics.setEnabled(true)
            assertFalse(OcrDiagnostics.rawResponses())
        } finally { OcrDiagnostics.clear();OcrDiagnostics.setEnabled(false) }
    }
    @Test fun providerErrorDetailsAreNotMetadataWithoutExplicitResponseOptIn() = runBlocking {
        OcrDiagnostics.initialize(ApplicationProvider.getApplicationContext<PdfEditorApp>())
        OcrDiagnostics.clear();OcrDiagnostics.setEnabled(true);OcrDiagnostics.setRawResponses(false)
        try {
            val client = AiOcrClient { _,_,_,_ -> throw AiApiException(400,detail = "PRIVATE_DOCUMENT_TEXT") }
            try { client.models(AiProvider.GEMINI,"secret-key") } catch (_: AiApiException) { }
            assertTrue(OcrDiagnostics.text().contains("HTTP 400"))
            assertFalse(OcrDiagnostics.text().contains("PRIVATE_DOCUMENT_TEXT"))
            OcrDiagnostics.setRawResponses(true)
            try { client.models(AiProvider.GEMINI,"secret-key") } catch (_: AiApiException) { }
            assertTrue(OcrDiagnostics.text().contains("PRIVATE_DOCUMENT_TEXT"))
        } finally { OcrDiagnostics.clear();OcrDiagnostics.setEnabled(false) }
    }
    @Test fun geminiBatchUsesSchemaAndReportedOutputBudgetAndExplainsTruncation() = runBlocking {
        val client = AiOcrClient { _,_,_,body ->
            val generation = JSONObject(body!!).getJSONObject("generationConfig")
            assertEquals("application/json",generation.getString("responseMimeType"))
            assertEquals(65536,generation.getInt("maxOutputTokens"))
            assertTrue(generation.getJSONObject("responseJsonSchema").has("properties"))
            """{"candidates":[{"finishReason":"MAX_TOKENS"}]}"""
        }
        try { client.recognize(AiOcrConfig(AiProvider.GEMINI,"models/test",10,2400,65536),"test-key",(1..10).map { AiPageImage(it,byteArrayOf(1)) });fail("Must reject truncated output") }
        catch (e: AiResponseException) { assertTrue(e.message!!.contains("MAX_TOKENS"));assertTrue(e.message!!.contains("10-page")) }
    }
    @Test fun discoveryExcludesRetiredAndNonOcrModelsButKeepsUnknownGenerativeCandidates() = runBlocking {
        assertFalse(isOcrCandidate(AiProvider.GEMINI,"models/gemini-1.5-flash"))
        assertFalse(isOcrCandidate(AiProvider.GEMINI,"models/gemini-future-tts"))
        assertFalse(isOcrCandidate(AiProvider.GEMINI,"models/gemini-2.5-flash"))
        assertFalse(isOcrCandidate(AiProvider.GEMINI,"models/gemini-2.0-flash"))
        assertFalse(isOcrCandidate(AiProvider.GEMINI,"models/antigravity-preview"))
        assertTrue(isOcrCandidate(AiProvider.GEMINI,"models/gemini-2.5-flash-lite"))
        assertFalse(isOcrCandidate(AiProvider.OPENAI,"text-embedding-3-small"))
        val client = AiOcrClient { _,_,_,_ -> """{"models":[{"name":"models/gemini-future-flash","outputTokenLimit":65536,"supportedGenerationMethods":["generateContent"]},{"name":"models/gemini-1.5-flash","supportedGenerationMethods":["generateContent"]}]}""" }
        val models = client.models(AiProvider.GEMINI,"test-key")
        assertEquals(listOf("models/gemini-future-flash"),models.map { it.id });assertEquals(65536,models.single().outputTokenLimit)
    }
    @Test fun batchSmokeTestActuallySendsEverySelectedPageAndVerificationIsBatchSpecific() = runBlocking {
        val client = AiOcrClient { _,_,_,body ->
            val parts = JSONObject(body!!).getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
            assertEquals(21,parts.length())
            val pages = org.json.JSONArray().apply { (1..10).forEach { put(JSONObject().put("number",it).put("text","PAGEWELL 123")) } }
            JSONObject().put("candidates",org.json.JSONArray().put(JSONObject().put("finishReason","STOP").put("content",JSONObject().put("parts",org.json.JSONArray().put(JSONObject().put("text",JSONObject().put("pages",pages).toString())))))).toString()
        }
        client.testOcr(AiOcrConfig(AiProvider.GEMINI,"models/test",10),"test-key",10)
        val verification = OcrModelVerification(ApplicationProvider.getApplicationContext<PdfEditorApp>())
        verification.record(AiProvider.GEMINI,"models/test","test-key",1)
        assertNull(verification.testedAt(AiProvider.GEMINI,"models/test","test-key",10))
    }
    @Test fun localAttachmentNumbersMapBackToNoncontiguousDocumentPages() = runBlocking {
        val client = AiOcrClient { _,_,_,body ->
            val request = JSONObject(body!!)
            val parts = request.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
            assertEquals("Page 1",parts.getJSONObject(1).getString("text"))
            assertEquals("Page 2",parts.getJSONObject(3).getString("text"))
            assertEquals("Page 3",parts.getJSONObject(5).getString("text"))
            """{"candidates":[{"finishReason":"STOP","content":{"parts":[{"text":"{\"pages\":[{\"number\":3,\"text\":\"third\"},{\"number\":1,\"text\":\"first\"},{\"number\":2,\"text\":\"second\"}]}"}]}}]}"""
        }
        val result = client.recognize(AiOcrConfig(AiProvider.GEMINI,"models/test",3),"key",listOf(11,18,25).map { AiPageImage(it,byteArrayOf(1)) })
        assertEquals(listOf(11,18,25),result.pages.map { it.number })
        assertEquals(listOf("first","second","third"),result.pages.map { it.text })
    }

}
