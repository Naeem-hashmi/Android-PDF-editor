package com.naeemhashmi.pdfeditor.core.ai

import android.content.Context
import android.graphics.Bitmap
import com.naeemhashmi.pdfeditor.core.convert.PdfConverter
import com.naeemhashmi.pdfeditor.core.document.DocumentFormat
import com.naeemhashmi.pdfeditor.core.document.parseDocumentSource
import com.naeemhashmi.pdfeditor.core.ocr.OcrLanguage
import com.naeemhashmi.pdfeditor.core.ocr.OcrMode
import com.naeemhashmi.pdfeditor.core.reader.ReaderStore
import com.naeemhashmi.pdfeditor.core.render.PdfPageRenderer
import com.naeemhashmi.pdfeditor.core.text.*
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

/** Checkpointed interactive batches. No fabricated word boxes or confidence values. */
internal class CloudOcrRunner(private val context: Context, private val client: AiOcrClient = AiOcrClient(), private val keyFor: suspend (AiProvider) -> String? = { ProviderKeyVault(context).read(it) }) {
    suspend fun extract(input: File, directory: File, config: AiOcrConfig, mode: OcrMode,
                        step: (Int, Int, String) -> Unit): ExtractedDocument {
        require(mode != OcrMode.NEVER) { "AI OCR is disabled for this task." }
        val store = ReaderStore(directory)
        val statusDir = File(directory, "ai-status").apply { mkdirs() }
        val job = currentCoroutineContext()
        val alreadySaved = store.readyPages()
        val digital = PdfConverter(context, false).extract(input, OcrMode.NEVER, OcrLanguage.ENGLISH, progress = { d, t, _ -> step(alreadySaved.coerceAtMost(t), t, "Reading document structure: $d of $t") })
        val total = digital.pages.size
        store.setTotal(total)
        val completed = mutableSetOf<Int>()
        for (page in digital.pages) {
            job.ensureActive()
            if (store.page(page.index) != null) completed += page.index
            else if (mode == OcrMode.AUTO && page.blocks.isNotEmpty()) { store.save(page, total); completed += page.index }
        }
        val requested = File(directory, "ai-retry-pages.json").takeIf { it.exists() }?.let { file ->
            runCatching { org.json.JSONArray(file.readText()).let { list -> (0 until list.length()).map { list.getInt(it) }.toSet() } }.getOrNull()
        }
        val pending = (0 until total).filter { it !in completed && (requested == null || it in requested) }
        fun status(index: Int, message: String?) {
            val target = File(statusDir, "$index.json")
            if (message == null) { target.delete(); return }
            val temporary = File.createTempFile("error-", ".tmp", statusDir)
            try {
                temporary.writeText(JSONObject().put("page", index).put("error", message).toString())
                check(temporary.renameTo(target))
            } finally { temporary.delete() }
        }
        suspend fun recognize(pages: List<AiPageImage>): AiOcrResponse {
            repeat(3) { attempt ->
                try {
                    val key = keyFor(config.provider) ?: throw AiConnectionException("Save an API key for ${config.provider.label} in AI OCR settings, then resume this task.")
                    return client.recognize(config, key, pages)
                } catch (failure: AiApiException) {
                    if (failure.status != 429 && failure.status !in 500..599 || attempt == 2) throw failure
                    val seconds = failure.retryAfterSeconds ?: (5L shl attempt)
                    step(completed.size, total, "${config.provider.label} is busy. Retrying in $seconds seconds; saved pages are retained.")
                    delay(seconds * 1000)
                }
            }
            error("Retry limit reached")
        }
        fun save(result: AiOcrResponse) {
            for (page in result.pages) {
                job.ensureActive()
                val blocks = parseDocumentSource(page.text, DocumentFormat.TEXT).map { block ->
                    val heading = Regex("^(#{1,6})\\s+(.+)").matchEntire(block.text)
                    if (heading == null) TextBlock.Paragraph(block.text) else TextBlock.Heading(heading.groupValues[2], heading.groupValues[1].length)
                }
                store.save(ExtractedPage(page.number - 1, blocks, if (blocks.isEmpty()) TextSource.EMPTY else TextSource.AI), total)
                completed += page.number - 1
                status(page.number - 1, null)
                step(completed.size, total, "AI OCR: ${completed.size} of $total pages saved")
            }
        }
        if (pending.isNotEmpty()) PdfPageRenderer(input).use { renderer ->
            var cursor = 0
            var consecutiveInvalid = 0
            while (cursor < pending.size) {
                job.ensureActive()
                val images = mutableListOf<AiPageImage>()
                var bytes = 0
                while (cursor < pending.size && images.size < config.pagesPerRequest && bytes < 4 * 1024 * 1024) {
                    val index = pending[cursor++]
                    val bitmap = renderer.renderFit(index, config.imageEdge, true)
                    val image = try {
                        ByteArrayOutputStream().use { output -> check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)); output.toByteArray() }
                    } finally { bitmap.recycle() }
                    require(image.size <= 8 * 1024 * 1024) { "Page ${index + 1} is too large. Reduce the AI image resolution and retry." }
                    images += AiPageImage(index + 1, image); bytes += image.size
                }
                step(completed.size, total, "AI OCR: sending pages ${images.first().number}–${images.last().number} to ${config.provider.label}")
                try { save(recognize(images)); consecutiveInvalid = 0 }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (failure: Exception) {
                    if (failure is java.io.IOException && failure !is AiResponseException && failure !is AiApiException || failure is AiApiException && (failure.status in setOf(401, 403, 429) || failure.status >= 500)) {
                        images.forEach { status(it.number - 1, failure.message) }; throw failure
                    }
                    if (images.size == 1) {
                        status(images.single().number - 1, failure.message ?: "Invalid OCR response")
                        consecutiveInvalid++
                    }
                    else for (page in images) {
                        job.ensureActive()
                        try { save(recognize(listOf(page))); consecutiveInvalid = 0 }
                        catch (cancelled: CancellationException) { throw cancelled }
                        catch (single: Exception) {
                            status(page.number - 1, single.message ?: "Invalid OCR response")
                            if (single is AiApiException || single is java.io.IOException && single !is AiResponseException) throw single
                            consecutiveInvalid++
                            check(consecutiveInvalid < 3) { "Three pages returned invalid OCR responses. Processing paused to avoid further charges. Check the model and resume; saved pages are retained." }
                        }
                    }
                }
                check(consecutiveInvalid < 3) { "Three pages returned invalid OCR responses. Processing paused to avoid further charges. Check the model and resume; saved pages are retained." }
            }
        }
        File(directory, "ai-retry-pages.json").delete()
        val missing = total - completed.size
        check(missing == 0) { "$missing pages remain unfinished. Completed pages are saved. Resume to retry unfinished pages, or retry a specific page from task details." }
        return store.document()
    }
}
