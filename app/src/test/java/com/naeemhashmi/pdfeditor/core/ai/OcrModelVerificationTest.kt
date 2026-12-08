package com.naeemhashmi.pdfeditor.core.ai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OcrModelVerificationTest {
    @Test fun successfulTestsAreBoundToModelProviderAndKey() {
        val store = OcrModelVerification(ApplicationProvider.getApplicationContext<Context>())
        store.record(AiProvider.GEMINI,"models/example","first-key")
        assertNotNull(store.testedAt(AiProvider.GEMINI,"models/example","first-key"))
        assertNull(store.testedAt(AiProvider.GEMINI,"models/example","other-key"))
        assertNull(store.testedAt(AiProvider.OPENAI,"models/example","first-key"))
        assertNull(store.testedAt(AiProvider.GEMINI,"models/different","first-key"))
        store.invalidate(AiProvider.GEMINI,"models/example","first-key")
        assertNull(store.testedAt(AiProvider.GEMINI,"models/example","first-key"))
    }
    private fun response(text: String) = JSONObject().put("choices",JSONArray().put(JSONObject().put("finish_reason","stop")
        .put("message",JSONObject().put("content",JSONObject().put("pages",JSONArray().put(JSONObject().put("number",1).put("text",text))).toString())))).toString()
    @Test fun imageOcrProbeRequiresCorrectTextAndPropagatesProviderFailure() = runBlocking<Unit> {
        var calls = 0
        val good = AiOcrClient { _,_,_,body ->
            calls++
            val url = JSONObject(body!!).getJSONArray("messages").getJSONObject(0).getJSONArray("content").getJSONObject(2).getJSONObject("image_url").getString("url")
            assertTrue(url.startsWith("data:image/jpeg;base64,"))
            response("PAGEWELL 123")
        }
        val config = AiOcrConfig(AiProvider.OPENAI,"vision-test")
        good.testOcr(config,"test-key")
        assertEquals(1,calls)
        try { AiOcrClient { _,_,_,_ -> response("wrong") }.testOcr(config,"test-key"); fail("Wrong OCR must fail verification") }
        catch (_: IllegalStateException) { }
        try { AiOcrClient { _,_,_,_ -> throw AiApiException(404) }.testOcr(config,"test-key"); fail("Retired model must fail verification") }
        catch (failure: AiApiException) { assertEquals(404,failure.status) }
    }
    @Test fun routerCatalogExcludesNonTextOutputsAndExpiredModels() = runBlocking<Unit> {
        val client = AiOcrClient { _,_,_,_ -> """{"data":[
          {"id":"current-vision","architecture":{"input_modalities":["image"],"output_modalities":["text"]}},
          {"id":"image-generator","architecture":{"input_modalities":["image"],"output_modalities":["image"]}},
          {"id":"retired","expiration_date":"2020-01-01","architecture":{"input_modalities":["image"],"output_modalities":["text"]}},
          {"id":"unknown-capability"}] }""" }
        assertEquals(listOf("current-vision"),client.models(AiProvider.OPENROUTER,"test-key").map { it.id })
    }
}
