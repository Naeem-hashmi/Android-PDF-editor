package com.naeemhashmi.pdfeditor.core.ai

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.core.TestPdfs
import com.naeemhashmi.pdfeditor.core.ocr.OcrMode
import com.naeemhashmi.pdfeditor.core.reader.ReaderStore
import com.naeemhashmi.pdfeditor.ui.NavigationPdfPage
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [BatchPdfRenderer::class,NavigationPdfPage::class])
class ContinuousBatchTest {
    @get:Rule val folder = TemporaryFolder()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val config = AiOcrConfig(AiProvider.OPENAI,"vision-example",10,1200)
    private fun requested(body: String): List<Int> {
        val content = JSONObject(body).getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        return (0 until content.length()).mapNotNull { i -> Regex("^Page (\\d+)$").matchEntire(content.getJSONObject(i).optString("text"))?.groupValues?.get(1)?.toInt() }
    }
    private fun response(pages: List<Int>): String {
        val value = JSONObject().put("pages",JSONArray().apply { pages.forEach { put(JSONObject().put("number",it).put("text","Recognized page $it")) } })
        return JSONObject().put("choices",JSONArray().put(JSONObject().put("finish_reason","stop").put("message",JSONObject().put("content",value.toString())))).toString()
    }
    @Test fun everyRequestUsesTheSelectedBatchSizeIncludingAfterResume() = runBlocking {
        val input = TestPdfs.textPdf(folder.newFile("batch.pdf"),25)
        val dir = folder.newFolder()
        val firstCalls = mutableListOf<List<Int>>()
        val first = CloudOcrRunner(context,AiOcrClient { _,_,_,body ->
            val pages = requested(body!!);firstCalls += pages
            if (firstCalls.size == 2) throw AiApiException(401)
            response(pages)
        }) { "test-key" }
        try { first.extract(input,dir,config,OcrMode.ALWAYS) { _,_,_ -> };fail("Expected interrupted batch") }
        catch (failure: AiApiException) { assertEquals(401,failure.status) }
        assertEquals(listOf(10,10),firstCalls.map { it.size })
        assertEquals(10,ReaderStore(dir).readyPages())
        val resumedCalls = mutableListOf<List<Int>>()
        val resumed = CloudOcrRunner(context,AiOcrClient { _,_,_,body ->
            val pages = requested(body!!);resumedCalls += pages;response(pages)
        }) { "test-key" }
        val document = resumed.extract(input,dir,config,OcrMode.ALWAYS) { _,_,_ -> }
        assertEquals(listOf(10,5),resumedCalls.map { it.size })
        assertEquals((11..25).toList(),resumedCalls.flatten())
        assertEquals(25,document.pages.size)
    }
    @Test fun invalidBatchPausesWithoutSilentlySendingIndividualPages() = runBlocking {
        val input = TestPdfs.textPdf(folder.newFile("invalid.pdf"),25)
        val dir = folder.newFolder();var calls = 0
        val runner = CloudOcrRunner(context,AiOcrClient { _,_,_,body ->
            calls++;assertEquals(10,requested(body!!).size);response(listOf(1))
        }) { "test-key" }
        try { runner.extract(input,dir,config,OcrMode.ALWAYS) { _,_,_ -> };fail("Expected invalid batch") }
        catch (failure: AiResponseException) { assertTrue(failure.message!!.contains("10-page batch")) }
        assertEquals(1,calls)
        assertEquals(0,ReaderStore(dir).readyPages())
        assertEquals(10,java.io.File(dir,"ai-status").listFiles()!!.count { it.extension=="json" })
    }
}
@Implements(PdfRenderer::class)
class BatchPdfRenderer {
    @Implementation fun __constructor__(descriptor: ParcelFileDescriptor) {}
    @Implementation fun getPageCount() = 25
    @Implementation fun openPage(index: Int): PdfRenderer.Page = org.robolectric.shadow.api.Shadow.newInstanceOf(PdfRenderer.Page::class.java)
    @Implementation fun close() {}
}
