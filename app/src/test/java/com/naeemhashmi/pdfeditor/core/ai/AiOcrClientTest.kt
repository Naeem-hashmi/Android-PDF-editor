package com.naeemhashmi.pdfeditor.core.ai

import com.naeemhashmi.pdfeditor.ui.toUserMessage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.json.JSONObject

@RunWith(RobolectricTestRunner::class)
class AiOcrClientTest {
    @Test fun providerErrorsDoNotTellTheUserTheirDocumentIsDamaged() {
        val failure = AiApiException(401)
        assertEquals(failure.message, failure.toUserMessage())
        assertEquals("Connection unavailable", AiConnectionException("Connection unavailable").toUserMessage())
    }
    @Test fun pageMappingRejectsMissingDuplicateAndFractionalResults() {
        assertEquals(listOf(1, 2), parseOcrPages("""{"pages":[{"number":2,"text":"second"},{"number":1,"text":"first"}]}""", listOf(1,2)).map { it.number })
        for (text in listOf("no text", """{"pages":[{"number":1,"text":"one"}]}""", """{"pages":[{"number":1,"text":"one"},{"number":1,"text":"two"}]}""", """{"pages":[{"number":1.5,"text":"one"}]}""")) {
            assertThrows(Exception::class.java) { parseOcrPages(text, listOf(1,2)) }
        }
    }
    @Test fun modelListsComeFromProviderResponsesAndFilterImageSupport() = runBlocking<Unit> {
        var calls = 0
        val client = AiOcrClient { provider, path, _, body ->
            calls++; assertEquals(AiProvider.OPENROUTER, provider); assertEquals("/models/user", path); assertNull(body)
            """{"data":[{"id":"vision-id","name":"Vision","architecture":{"input_modalities":["text","image"],"output_modalities":["text"]}},{"id":"text-id","architecture":{"input_modalities":["text"]}}]}"""
        }
        assertEquals(listOf(AiModel("vision-id", "Vision")), client.models(AiProvider.OPENROUTER,"example-key"))
        assertEquals(1,calls)
    }
    @Test fun geminiUsesRealPaginationAndOnlyGenerationModels() = runBlocking<Unit> {
        var calls = 0
        val client = AiOcrClient { _, path, _, _ ->
            if (++calls == 1) """{"models":[{"name":"models/vision","displayName":"Vision","supportedGenerationMethods":["generateContent"]},{"name":"models/embed","supportedGenerationMethods":["embedContent"]}],"nextPageToken":"next"}"""
            else { assertTrue(path.contains("pageToken=next")); """{"models":[{"name":"models/other","supportedGenerationMethods":["generateContent"]}]}""" }
        }
        assertEquals(2,client.models(AiProvider.GEMINI,"example-key").size)
    }
    @Test fun unsupportedQuotaIsUnknownAndNeverFabricatedAsZero() = runBlocking<Unit> {
        val client = AiOcrClient { _, _, _, _ -> """{"data":{"limit_remaining":null,"usage":1.25}}""" }
        assertNull(client.keyUsage(AiProvider.GEMINI,"example-key"))
        assertNull(client.keyUsage(AiProvider.OPENROUTER,"example-key")!!.remainingUsd)
        assertEquals(1.25,client.keyUsage(AiProvider.OPENROUTER,"example-key")!!.usageUsd!!,0.0)
    }
    @Test fun geminiOcrAssociatesImagesWithPagesAndParsesOnlyCompleteResponses() = runBlocking<Unit> {
        val client = AiOcrClient { _, path, _, body ->
            assertEquals("/models/vision:generateContent",path)
            val parts = JSONObject(body!!).getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
            assertEquals("Page 1",parts.getJSONObject(1).getString("text"))
            assertEquals("image/jpeg",parts.getJSONObject(2).getJSONObject("inline_data").getString("mime_type"))
            JSONObject().put("candidates", org.json.JSONArray().put(JSONObject().put("finishReason","STOP").put("content",JSONObject().put("parts",org.json.JSONArray().put(JSONObject().put("text","""{"pages":[{"number":1,"text":"Detected"}]}""")))))).toString()
        }
        assertEquals("Detected", client.recognize(AiOcrConfig(AiProvider.GEMINI,"models/vision"),"example-key",listOf(AiPageImage(3,byteArrayOf(1,2)))).pages.single().text)
    }
}
