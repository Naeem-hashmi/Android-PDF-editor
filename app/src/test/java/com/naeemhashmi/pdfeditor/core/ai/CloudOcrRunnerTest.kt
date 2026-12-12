package com.naeemhashmi.pdfeditor.core.ai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.core.TestPdfs
import com.naeemhashmi.pdfeditor.core.ocr.OcrMode
import com.naeemhashmi.pdfeditor.core.reader.ReaderStore
import com.naeemhashmi.pdfeditor.ui.NavigationPdfRenderer
import com.naeemhashmi.pdfeditor.ui.NavigationPdfPage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.json.JSONObject
import org.json.JSONArray

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [NavigationPdfRenderer::class, NavigationPdfPage::class])
class CloudOcrRunnerTest {
    @get:Rule val folder = TemporaryFolder()
    private fun response(number: Int): String = JSONObject().put("choices", JSONArray().put(JSONObject()
        .put("finish_reason","stop").put("message",JSONObject().put("content", """{"pages":[{"number":$number,"text":"Page $number text"}]}""")))).toString()
    @Test fun interruptedTaskResumesWithoutUploadingAnAlreadySavedPage() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val input = TestPdfs.textPdf(folder.newFile("two.pdf"),2)
        val output = folder.newFolder()
        var calls = 0
        val first = CloudOcrRunner(context,AiOcrClient { _,_,_,_ ->
            if (++calls == 1) response(1) else throw AiApiException(401)
        }) { "example-key" }
        val config = AiOcrConfig(AiProvider.OPENAI,"vision-example",1,1200)
        try { first.extract(input,output,config,OcrMode.ALWAYS) { _,_,_ -> }; fail("Expected authentication failure") }
        catch (failure: AiApiException) { assertEquals(401,failure.status) }
        assertNotNull(ReaderStore(output).page(0))
        assertNull(ReaderStore(output).page(1))
        var resumedCalls = 0
        val resumed = CloudOcrRunner(context,AiOcrClient { _,_,_,body ->
            resumedCalls++
            assertTrue(body!!.contains("Page 1"))
            response(1)
        }) { "replacement-key" }
        assertEquals(2,resumed.extract(input,output,config,OcrMode.ALWAYS) { _,_,_ -> }.pages.size)
        assertEquals(1,resumedCalls)
    }
}
