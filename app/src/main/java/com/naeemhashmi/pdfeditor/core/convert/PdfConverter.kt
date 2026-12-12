package com.naeemhashmi.pdfeditor.core.convert

import android.content.Context
import android.graphics.Bitmap
import com.naeemhashmi.pdfeditor.core.image.ImageFilters
import com.naeemhashmi.pdfeditor.core.ocr.OcrEngine
import com.naeemhashmi.pdfeditor.core.ocr.OcrLanguage
import com.naeemhashmi.pdfeditor.core.ocr.OcrMode
import com.naeemhashmi.pdfeditor.core.ocr.OcrPage
import com.naeemhashmi.pdfeditor.core.office.PptxWriter
import com.naeemhashmi.pdfeditor.core.office.SlideContent
import com.naeemhashmi.pdfeditor.core.office.SlideText
import com.naeemhashmi.pdfeditor.core.office.XlsxWriter
import com.naeemhashmi.pdfeditor.core.pdf.PdfEngine
import com.naeemhashmi.pdfeditor.core.pdf.TextLayer
import com.naeemhashmi.pdfeditor.core.render.PdfPageRenderer
import com.naeemhashmi.pdfeditor.core.text.ExtractedDocument
import com.naeemhashmi.pdfeditor.core.text.ExtractedPage
import com.naeemhashmi.pdfeditor.core.text.PdfTextExtractor
import com.naeemhashmi.pdfeditor.core.text.PositionedWord
import com.naeemhashmi.pdfeditor.core.text.TableDetector
import com.naeemhashmi.pdfeditor.core.text.TextBlock
import com.naeemhashmi.pdfeditor.core.text.TextSource
import com.naeemhashmi.pdfeditor.core.text.isRightToLeft
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File

/** Reports progress with a short, screen-reader friendly message. */
typealias StepProgress = (done: Int, total: Int, message: String) -> Unit

enum class ImageFormat(val extension: String, val mimeType: String) {
    JPG("jpg", "image/jpeg"), PNG("png", "image/png"),
}

/** Conversions out of PDF. Everything here runs on the device. */
class PdfConverter(private val context: Context, private val accurateOcr: Boolean = true) {

    /** Lazily created OCR engine + renderer for one input file. */
    private inner class OcrSession(private val input: File, private val language: OcrLanguage) : AutoCloseable {
        private var engine: OcrEngine? = null
        private var renderer: PdfPageRenderer? = null
        private val dpi = OcrEngine.dpiFor(language, accurateOcr)

        /** Renders, cleans, straightens and reads a page. */
        suspend fun read(pageIndex: Int): OcrPage {
            val r = renderer ?: PdfPageRenderer(input).also { renderer = it }
            val e = engine ?: OcrEngine.create(context, language).also { engine = it }
            val raw = r.renderDpi(pageIndex, dpi, maxSidePx = 5200)
            val clean = try { ImageFilters.prepareForOcr(raw, OcrEngine.cleansPaper(language)) } finally { raw.recycle() }
            return try { e.recognize(clean) } finally { clean.recycle() }
        }

        override fun close() {
            engine?.close()
            renderer?.close()
        }
    }

    /**
     * Pulls text out of every page. Pages with stored text are read exactly (path A); pages that
     * are only an image – scans – are cleaned up and read with OCR (path B). [onPage] receives
     * each page as soon as it is ready, so a reader can show the first pages immediately.
     */
    suspend fun extract(
        input: File,
        mode: OcrMode,
        language: OcrLanguage,
        progress: StepProgress,
        cachedPage: (Int) -> ExtractedPage? = { null },
        onPage: suspend (ExtractedPage, total: Int) -> Unit = { _, _ -> },
    ): ExtractedDocument {
        val pages = mutableListOf<ExtractedPage>()
        OcrSession(input, language).use { ocr ->
            PdfEngine.load(input).use { doc ->
                val extractor = PdfTextExtractor(doc)
                val total = doc.numberOfPages
                for (i in 0 until total) {
                    currentCoroutineContext().ensureActive()
                    val saved = cachedPage(i)
                    val page = if (saved != null) {
                        require(saved.index == i) { "Saved page number does not match the document." }
                        progress(i,total,"Keeping saved page ${i + 1} of $total")
                        saved
                    } else if (needsOcr(extractor, i, mode)) {
                        progress(i, total, "Scanned page ${i + 1} of $total: recognising text")
                        val blocks = ocrBlocks(ocr.read(i))
                        ExtractedPage(i, blocks, if (blocks.isEmpty()) TextSource.EMPTY else TextSource.OCR)
                    } else {
                        progress(i, total, "Reading text on page ${i + 1} of $total")
                        val blocks = extractor.extractPage(i)
                        ExtractedPage(i, blocks, if (blocks.isEmpty()) TextSource.EMPTY else TextSource.DIGITAL)
                    }
                    pages += page
                    onPage(page, total)
                    progress(i + 1, total, "Page ${i + 1} of $total done")
                }
            }
        }
        return ExtractedDocument(pages)
    }

    private fun needsOcr(extractor: PdfTextExtractor, page: Int, mode: OcrMode): Boolean = when (mode) {
        OcrMode.NEVER -> false
        OcrMode.ALWAYS -> true
        OcrMode.AUTO -> extractor.countTextCharacters(page) < MIN_TEXT_CHARS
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

    /**
     * PowerPoint. Picture mode: one exact picture per slide. Editable mode: the page drawn without
     * its text as the background, plus a real text box for every line (from stored text, or from
     * OCR on scanned pages, where the box gets a white fill to cover the scanned words).
     */
    suspend fun toPowerPoint(input: File, output: File, workDir: File, editable: Boolean, language: OcrLanguage, progress: StepProgress) {
        val slides = mutableListOf<SlideContent>()
        val textless = if (editable) File(workDir, "textless.pdf").also { PdfEngine.removeText(input, it) } else null
        var original: PdfPageRenderer? = null
        try { OcrSession(input, language).use { ocr ->
            PdfEngine.load(input).use { doc ->
                val extractor = PdfTextExtractor(doc)
                PdfPageRenderer(textless ?: input).use { renderer ->
                    val total = renderer.pageCount
                    for (i in 0 until total) {
                        currentCoroutineContext().ensureActive()
                        progress(i, total, "Creating slide ${i + 1} of $total")
                        val (w, h) = renderer.pageSize(i)
                        val texts = when {
                            !editable -> emptyList()
                            !needsOcr(extractor, i, OcrMode.AUTO) -> extractor.extractLines(i).map {
                                SlideText(it.text, it.x, it.top, it.width, it.fontSize * 1.25f, it.fontSize, it.bold, it.text.isRightToLeft(), whiteFill = false)
                            }
                            else -> {
                                progress(i, total, "Slide ${i + 1} of $total: reading scanned text")
                                val page = ocr.read(i)
                                val sx = w.toFloat() / page.width
                                val sy = h.toFloat() / page.height
                                page.paragraphs.flatMap { it.lines }.map { line ->
                                    val b = line.box
                                    SlideText(
                                        line.text, b.left * sx, b.top * sy, b.width() * sx, b.height() * sy,
                                        (b.height() * sy * 0.72f).coerceIn(6f, 72f), bold = false,
                                        rtl = line.text.isRightToLeft(), whiteFill = true,
                                    )
                                }
                            }
                        }
                        // Scanned pages keep their full image (text is part of it); others use the text-free render.
                        val source = if (texts.any { it.whiteFill }) {
                            (original ?: PdfPageRenderer(input).also { original = it }).renderDpi(i, SLIDE_DPI, maxSidePx = 2600)
                        } else renderer.renderDpi(i, SLIDE_DPI, maxSidePx = 2600)
                        val jpeg = File(workDir, "slide_$i.jpeg")
                        try {
                            jpeg.outputStream().buffered().use { source.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                        } finally {
                            source.recycle()
                        }
                        slides += SlideContent(jpeg, w.toFloat(), h.toFloat(), texts)
                    }
                }
            }
        } } finally {
            original?.close()
        }
        currentCoroutineContext().ensureActive()
        PptxWriter.write(slides, output)
        slides.forEach { it.background.delete() }
        textless?.delete()
        progress(slides.size, slides.size, "Done")
    }

    /** Excel: detects table columns from word positions on each page (OCR for scans). One sheet per page. */
    suspend fun toExcel(input: File, output: File, mode: OcrMode, language: OcrLanguage, progress: StepProgress): Int {
        val sheets = mutableListOf<XlsxWriter.Sheet>()
        OcrSession(input, language).use { ocr ->
            PdfEngine.load(input).use { doc ->
                val extractor = PdfTextExtractor(doc)
                val total = doc.numberOfPages
                for (i in 0 until total) {
                    currentCoroutineContext().ensureActive()
                    progress(i, total, "Finding tables on page ${i + 1} of $total")
                    val words = if (needsOcr(extractor, i, mode)) {
                        val page = ocr.read(i)
                        page.words.map { PositionedWord(it.text, it.box.left.toFloat(), it.box.top.toFloat(), it.box.width().toFloat(), it.box.height().toFloat()) }
                    } else extractor.extractWords(i)
                    val rows = TableDetector.detect(words)
                    if (rows.isNotEmpty()) sheets += XlsxWriter.Sheet("Page ${i + 1}", rows)
                }
            }
        }
        if (sheets.isEmpty()) throw IllegalArgumentException("No text or tables were found in this PDF")
        XlsxWriter.write(sheets, output)
        return sheets.sumOf { it.rows.size }
    }

    /**
     * Searchable PDF: keeps every page exactly as it looks and adds invisible, selectable text
     * on scanned pages, so the PDF can be searched, copied and read aloud by screen readers.
     */
    suspend fun toSearchablePdf(input: File, output: File, mode: OcrMode, language: OcrLanguage, progress: StepProgress): Int {
        var recognised = 0
        OcrSession(input, language).use { ocr ->
            PdfEngine.load(input).use { doc ->
                val extractor = PdfTextExtractor(doc)
                val layer = TextLayer(context, doc)
                val total = doc.numberOfPages
                for (i in 0 until total) {
                    currentCoroutineContext().ensureActive()
                    if (mode == OcrMode.ALWAYS || extractor.countTextCharacters(i) < MIN_TEXT_CHARS) {
                        progress(i, total, "Recognising text on page ${i + 1} of $total")
                        layer.add(doc.getPage(i), ocr.read(i))
                        recognised++
                    }
                    progress(i + 1, total, "Page ${i + 1} of $total done")
                }
                doc.save(output)
            }
        }
        return recognised
    }

    companion object {
        /** A page with fewer stored characters than this is treated as a scan. */
        const val MIN_TEXT_CHARS = 16
        const val SLIDE_DPI = 200

        /** OCR paragraphs as text blocks, marking low-confidence words for review. */
        fun ocrBlocks(page: OcrPage): List<TextBlock> = page.paragraphs.map { paragraph ->
            val sb = StringBuilder()
            val uncertain = mutableListOf<IntRange>()
            for (word in paragraph.lines.flatMap { it.words }) {
                if (sb.isNotEmpty()) sb.append(' ')
                val start = sb.length
                sb.append(word.text)
                if (word.confidence < OcrEngine.LOW_CONFIDENCE) uncertain += start until sb.length
            }
            TextBlock.Paragraph(sb.toString(), uncertain = uncertain)
        }.filter { it.text.isNotBlank() }
    }
}
