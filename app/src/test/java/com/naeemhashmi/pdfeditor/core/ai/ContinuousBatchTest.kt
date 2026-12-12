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
    @Test fun aiAutoRecognizesImagesEvenWhenDigitalFooterTextExistsAndKeepsEdits() = runBlocking {
        val input = TestPdfs.textPdf(folder.newFile("digital-footer.pdf"),25)
        val dir = folder.newFolder()
        val store = ReaderStore(dir)
        store.save(com.naeemhashmi.pdfeditor.core.text.ExtractedPage(0,listOf(com.naeemhashmi.pdfeditor.core.text.TextBlock.Paragraph("Footer")),com.naeemhashmi.pdfeditor.core.text.TextSource.DIGITAL),25)
        store.saveEdit(0,"My corrected page")
        store.save(com.naeemhashmi.pdfeditor.core.text.ExtractedPage(1,listOf(com.naeemhashmi.pdfeditor.core.text.TextBlock.Paragraph("Footer only")),com.naeemhashmi.pdfeditor.core.text.TextSource.DIGITAL),25)
        val calls = mutableListOf<Int>()
        val runner = CloudOcrRunner(context,AiOcrClient { _,_,_,body -> val ids = requested(body!!);calls += ids.size;response(ids) }) { "test-key" }
        val result = runner.extract(input,dir,config,OcrMode.AUTO) { _,_,_ -> }
        assertEquals(listOf(10,10,4),calls)
        assertEquals("My corrected page",result.pages.first().text)
        assertEquals(com.naeemhashmi.pdfeditor.core.text.TextSource.AI,store.page(1)!!.source)
        assertFalse(store.page(1)!!.text.contains("Footer only"))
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
        assertEquals((1..10).toList() + (1..5).toList(),resumedCalls.flatten())
        assertEquals((0..24).toList(),document.pages.map { it.index })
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
    @Test fun failedGroupRecoversIndividuallyThenReturnsToConfiguredBatches() = runBlocking {
        val input = TestPdfs.textPdf(folder.newFile("recover.pdf"),25)
        val dir = folder.newFolder();val calls = mutableListOf<Int>()
        val runner = CloudOcrRunner(context,AiOcrClient { _,_,_,body ->
            val ids = requested(body!!);calls += ids.size
            if (calls.size == 1) response(listOf(1)) else response(ids)
        }) { "test-key" }
        val document = runner.extract(input,dir,config.copy(recoverFailedBatches = true),OcrMode.ALWAYS) { _,_,_ -> }
        assertEquals(listOf(10) + List(10) { 1 } + listOf(10,5),calls)
        assertEquals((0..24).toList(),document.pages.map { it.index })
        assertFalse(java.io.File(dir,"ai-recovery-pages.json").exists())
        assertTrue(java.io.File(dir,"ai-status").listFiles().orEmpty().isEmpty())
    }
    @Test fun repeatedBatchFailuresOnlyRecoverTheirGroupBeforeTryingTheNextBatch() = runBlocking {
        val input = TestPdfs.textPdf(folder.newFile("repeat.pdf"),25)
        val dir = folder.newFolder();val calls = mutableListOf<Int>()
        val runner = CloudOcrRunner(context,AiOcrClient { _,_,_,body ->
            val ids = requested(body!!);calls += ids.size
            if (ids.size > 1) throw AiResponseException("MAX_TOKENS") else response(ids)
        }) { "test-key" }
        runner.extract(input,dir,config.copy(recoverFailedBatches = true),OcrMode.ALWAYS) { _,_,_ -> }
        assertEquals(listOf(10) + List(10) { 1 } + listOf(10) + List(10) { 1 } + listOf(5) + List(5) { 1 },calls)
        assertEquals(25,ReaderStore(dir).readyPages())
    }
    @Test fun pauseDuringRecoveryResumesOnlyUnfinishedRecoveryPagesThenBatches() = runBlocking {
        val input = TestPdfs.textPdf(folder.newFile("paused-recovery.pdf"),25)
        val dir = folder.newFolder();var singleCalls = 0
        val first = CloudOcrRunner(context,AiOcrClient { _,_,_,body ->
            val ids = requested(body!!)
            if (ids.size > 1) throw AiResponseException("Invalid batch")
            if (++singleCalls == 4) throw kotlinx.coroutines.CancellationException("Paused")
            response(ids)
        }) { "test-key" }
        try { first.extract(input,dir,config.copy(recoverFailedBatches = true),OcrMode.ALWAYS) { _,_,_ -> };fail("Expected pause") }
        catch (_: kotlinx.coroutines.CancellationException) { }
        assertEquals(3,ReaderStore(dir).readyPages())
        ReaderStore(dir).saveEdit(0,"User correction")
        val calls = mutableListOf<Int>()
        val resumed = CloudOcrRunner(context,AiOcrClient { _,_,_,body ->
            val ids = requested(body!!);calls += ids.size;response(ids)
        }) { "test-key" }
        val document = resumed.extract(input,dir,config.copy(recoverFailedBatches = true),OcrMode.ALWAYS) { _,_,_ -> }
        assertEquals(List(7) { 1 } + listOf(10,5),calls)
        assertEquals("User correction",document.pages.first().blocks.single().text)
        assertEquals((0..24).toList(),document.pages.map { it.index })
    }
    @Test fun credentialsAndInvalidRetrySelectionsDoNotFanOutOrSilentlyUploadOtherPages() = runBlocking {
        val input = TestPdfs.textPdf(folder.newFile("invalid-retry.pdf"),25)
        val dir = folder.newFolder();var calls = 0
        val runner = CloudOcrRunner(context,AiOcrClient { _,_,_,_ -> calls++;throw AiApiException(401) }) { "test-key" }
        java.io.File(dir,"ai-retry-pages.json").writeText("[99]")
        try { runner.extract(input,dir,config.copy(recoverFailedBatches = true),OcrMode.ALWAYS) { _,_,_ -> };fail("Invalid retry must stop") }
        catch (failure: AiResponseException) { assertTrue(failure.message!!.contains("Resume unfinished pages")) }
        assertEquals(0,calls)
        java.io.File(dir,"ai-retry-pages.json").delete()
        try { runner.extract(input,dir,config.copy(recoverFailedBatches = true),OcrMode.ALWAYS) { _,_,_ -> };fail("Credentials must stop") }
        catch (failure: AiApiException) { assertEquals(401,failure.status) }
        assertEquals(1,calls)
        assertFalse(java.io.File(dir,"ai-recovery-pages.json").exists())
    }

}
@Implements(PdfRenderer::class)
class BatchPdfRenderer {
    @Implementation fun __constructor__(descriptor: ParcelFileDescriptor) {}
    @Implementation fun getPageCount() = 25
    @Implementation fun openPage(index: Int): PdfRenderer.Page = org.robolectric.shadow.api.Shadow.newInstanceOf(PdfRenderer.Page::class.java)
    @Implementation fun close() {}
}
