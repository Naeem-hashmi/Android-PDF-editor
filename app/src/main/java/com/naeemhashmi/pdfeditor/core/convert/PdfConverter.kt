package com.naeemhashmi.pdfeditor.core.convert

import android.content.Context
import android.graphics.Bitmap
import com.naeemhashmi.pdfeditor.core.ocr.OcrEngine
import com.naeemhashmi.pdfeditor.core.ocr.OcrLanguage
import com.naeemhashmi.pdfeditor.core.ocr.OcrMode
import com.naeemhashmi.pdfeditor.core.office.PptxWriter
import com.naeemhashmi.pdfeditor.core.office.SlideImage
import com.naeemhashmi.pdfeditor.core.pdf.PdfEngine
import com.naeemhashmi.pdfeditor.core.render.PdfPageRenderer
import com.naeemhashmi.pdfeditor.core.text.ExtractedDocument
import com.naeemhashmi.pdfeditor.core.text.ExtractedPage
import com.naeemhashmi.pdfeditor.core.text.PdfTextExtractor
import com.naeemhashmi.pdfeditor.core.text.TextBlock
import com.naeemhashmi.pdfeditor.core.text.TextSource
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File

/** Reports progress with a short, screen-reader friendly message. */
typealias StepProgress = (done: Int, total: Int, message: String) -> Unit

enum class ImageFormat(val extension: String, val mimeType: String) {
    JPG("jpg", "image/jpeg"), PNG("png", "image/png"),
}

/** Conversions out of PDF. Everything here runs on the device. */
class PdfConverter(private val context: Context) {

    /**
     * Pulls text out of every page. Pages with stored text are read exactly (path A); pages that
     * are only an image – scans – are rendered at 300 DPI and read with OCR (path B).
     */
    suspend fun extract(input: File, mode: OcrMode, language: OcrLanguage, progress: StepProgress): ExtractedDocument {
        val pages = mutableListOf<ExtractedPage>()
        var ocr: OcrEngine? = null
        var renderer: PdfPageRenderer? = null
        try {
            PdfEngine.load(input).use { doc ->
                val extractor = PdfTextExtractor(doc)
                val total = doc.numberOfPages
                for (i in 0 until total) {
                    currentCoroutineContext().ensureActive()
                    val hasText = mode != OcrMode.ALWAYS && extractor.countTextCharacters(i) >= MIN_TEXT_CHARS
                    if (hasText || mode == OcrMode.NEVER) {
                        progress(i, total, "Reading text on page ${i + 1} of $total")
                        val blocks = extractor.extractPage(i)
                        pages += ExtractedPage(i, blocks, if (blocks.isEmpty()) TextSource.EMPTY else TextSource.DIGITAL)
                    } else {
                        progress(i, total, "Scanned page ${i + 1} of $total: recognising text")
                        val engine = ocr ?: OcrEngine.create(context, language).also { ocr = it }
                        val pageRenderer = renderer ?: PdfPageRenderer(input).also { renderer = it }
                        val bitmap = pageRenderer.renderDpi(i, OCR_DPI)
                        val paragraphs = try { engine.recognize(bitmap) } finally { bitmap.recycle() }
                        val blocks = paragraphs.map { TextBlock.Paragraph(it) }
                        pages += ExtractedPage(i, blocks, if (blocks.isEmpty()) TextSource.EMPTY else TextSource.OCR)
                    }
                    progress(i + 1, total, "Page ${i + 1} of $total done")
                }
            }
        } finally {
            ocr?.close()
            renderer?.close()
        }
        return ExtractedDocument(pages)
    }

    /** Renders every page to an image file in [outDir]. */
    suspend fun toImages(input: File, outDir: File, baseName: String, format: ImageFormat, dpi: Int, progress: StepProgress): List<File> {
        val files = mutableListOf<File>()
        PdfPageRenderer(input).use { renderer ->
            val total = renderer.pageCount
            for (i in 0 until total) {
                currentCoroutineContext().ensureActive()
                progress(i, total, "Converting page ${i + 1} of $total")
                val bitmap = renderer.renderDpi(i, dpi)
                val file = File(outDir, "${baseName}_page_${(i + 1).toString().padStart(total.toString().length, '0')}.${format.extension}")
                try {
                    file.outputStream().buffered().use {
                        bitmap.compress(if (format == ImageFormat.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 90, it)
                    }
                } finally {
                    bitmap.recycle()
                }
                files += file
            }
            progress(total, total, "Done")
        }
        return files
    }

    /** One picture slide per page, so the deck looks exactly like the PDF. */
    suspend fun toPowerPoint(input: File, output: File, workDir: File, progress: StepProgress) {
        val slides = mutableListOf<SlideImage>()
        PdfPageRenderer(input).use { renderer ->
            val total = renderer.pageCount
            for (i in 0 until total) {
                currentCoroutineContext().ensureActive()
                progress(i, total, "Creating slide ${i + 1} of $total")
                val (w, h) = renderer.pageSize(i)
                val bitmap = renderer.renderDpi(i, SLIDE_DPI, maxSidePx = 2600)
                val jpeg = File(workDir, "slide_$i.jpeg")
                try {
                    jpeg.outputStream().buffered().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                } finally {
                    bitmap.recycle()
                }
                slides += SlideImage(jpeg, w.toFloat(), h.toFloat())
            }
        }
        currentCoroutineContext().ensureActive()
        PptxWriter.write(slides, output)
        slides.forEach { it.jpeg.delete() }
        progress(slides.size, slides.size, "Done")
    }

    companion object {
        /** A page with fewer stored characters than this is treated as a scan. */
        const val MIN_TEXT_CHARS = 16
        const val OCR_DPI = 300
        const val SLIDE_DPI = 200
    }
}
