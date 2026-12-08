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
            while (cursor < pending.size) {
                job.ensureActive()
                val images = mutableListOf<AiPageImage>()
                var bytes = 0
                val end = minOf(cursor + config.pagesPerRequest, pending.size)
                val imageBudget = (12 * 1024 * 1024) / (end - cursor)
                while (cursor < end) {
                    val index = pending[cursor++]
                    var edge = config.imageEdge
                    var encoded: ByteArray? = null
                    while (edge >= 800 && encoded == null) {
                        job.ensureActive()
                        val bitmap = renderer.renderFit(index, edge, true)
                        try {
                            for (quality in listOf(90,75,60)) {
                                val candidate = ByteArrayOutputStream().use { output ->
                                    check(bitmap.compress(Bitmap.CompressFormat.JPEG,quality,output)); output.toByteArray()
                                }
                                if (candidate.size <= imageBudget) { encoded = candidate; break }
                            }
                        } finally { bitmap.recycle() }
                        edge = (edge * 0.75).toInt()
                    }
                    if (edge < (config.imageEdge * 0.75).toInt()) step(completed.size,total,"Fitting page ${index + 1} to the batch image limit")
                    val image = requireNotNull(encoded) { "This ${config.pagesPerRequest}-page batch exceeds the image limit. Choose fewer pages per request or lower resolution, then resume. Saved pages are retained." }
                    images += AiPageImage(index + 1,image)
                    bytes += image.size
                }
                step(completed.size, total, "Recognizing pages ${images.first().number}–${images.last().number}")
                try { save(recognize(images)) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (failure: Exception) {
                    if (failure is java.io.IOException && failure !is AiResponseException && failure !is AiApiException || failure is AiApiException && (failure.status in setOf(401, 403, 429) || failure.status >= 500)) {
                        images.forEach { status(it.number - 1, failure.message) }; throw failure
                    }
                    images.forEach { status(it.number - 1, failure.message ?: "Invalid batch response") }
                    throw AiResponseException("The ${images.size}-page batch was not accepted: ${failure.message ?: "invalid response"}. Saved pages are retained. Retry this batch or choose a smaller batch/model in Settings.")
                }

            }
        }
        File(directory, "ai-retry-pages.json").delete()
        val missing = total - completed.size
        check(missing == 0) { "$missing pages remain unfinished. Completed pages are saved. Resume to retry unfinished pages, or retry a specific page from task details." }
        return store.document()
    }
}
