package com.naeemhashmi.pdfeditor.core.pdf

import android.graphics.Bitmap
import com.naeemhashmi.pdfeditor.core.image.ImageFilter
import com.naeemhashmi.pdfeditor.core.image.ImageFilters
import com.naeemhashmi.pdfeditor.core.render.PdfPageRenderer
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdfwriter.ContentStreamWriter
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.util.UUID

/** Reports progress as (completed, total). */
typealias Progress = (done: Int, total: Int) -> Unit

data class PdfInfo(val pageCount: Int, val needsPassword: Boolean)

class PdfPasswordException : Exception("This PDF is password-protected. Open it with Unlock PDF first.")

/**
 * Every PDF manipulation in the app, built on PdfBox-Android (Apache 2.0). All functions run
 * on the calling coroutine's dispatcher, check for cancellation between pages and never touch
 * the network.
 */
object PdfEngine {

    private fun memory(): MemoryUsageSetting = MemoryUsageSetting.setupMixed(64L * 1024 * 1024)

    fun load(file: File, password: String = ""): PDDocument = try {
        PDDocument.load(file, password, memory())
    } catch (e: InvalidPasswordException) {
        throw PdfPasswordException()
    }

    fun inspect(file: File): PdfInfo = try {
        PDDocument.load(file, "", memory()).use { PdfInfo(it.numberOfPages, needsPassword = false) }
    } catch (e: InvalidPasswordException) {
        PdfInfo(pageCount = 0, needsPassword = true)
    }

    /** Merges whole documents in order, keeping bookmarks and form fields where possible. */
    suspend fun merge(inputs: List<File>, output: File) {
        require(inputs.size >= 2) { "Choose at least two PDFs to merge" }
        inputs.forEach { if (inspect(it).needsPassword) throw PdfPasswordException() }
        currentCoroutineContext().ensureActive()
        PDFMergerUtility().apply {
            inputs.forEach { addSource(it) }
            destinationFileName = output.absolutePath
        }.mergeDocuments(memory())
    }

    /**
     * Builds a new PDF from [pages]: the general operation behind Organize, Remove pages,
     * Extract pages and Rotate. Source documents stay open until the result is saved, because
     * imported pages share their resources.
     */
    suspend fun assemble(sources: List<File>, pages: List<PageSpec>, output: File, progress: Progress = { _, _ -> }) {
        require(pages.isNotEmpty()) { "The new PDF must keep at least one page" }
        val docs = sources.map { load(it) }
        val renderers = mutableMapOf<Int, PdfPageRenderer>()
        try {
            PDDocument(memory()).use { out ->
                pages.forEachIndexed { i, spec ->
                    currentCoroutineContext().ensureActive()
                    if (spec is PageSpec.Source && spec.filter != ImageFilter.ORIGINAL) {
                        val renderer = renderers.getOrPut(spec.sourceIndex) { PdfPageRenderer(sources[spec.sourceIndex]) }
                        addFilteredPage(out, renderer, spec)
                    } else {
                        addPage(out, docs, spec)
                    }
                    progress(i + 1, pages.size)
                }
                out.save(output)
            }
        } finally {
            docs.forEach { it.close() }
            renderers.values.forEach { it.close() }
        }
    }

    /** Writes each group of 0-based page indexes into its own file. */
    suspend fun split(input: File, groups: List<List<Int>>, outputs: List<File>, progress: Progress = { _, _ -> }) {
        require(groups.size == outputs.size)
        load(input).use { src ->
            groups.forEachIndexed { g, indexes ->
                PDDocument(memory()).use { out ->
                    indexes.forEach { index ->
                        currentCoroutineContext().ensureActive()
                        addPage(out, listOf(src), PageSpec.Source(0, index))
                    }
                    out.save(outputs[g])
                }
                progress(g + 1, groups.size)
            }
        }
    }

    private fun addPage(out: PDDocument, docs: List<PDDocument>, spec: PageSpec) {
        when (spec) {
            is PageSpec.Source -> {
                val source = docs[spec.sourceIndex].getPage(spec.pageIndex)
                val imported = out.importPage(source)
                imported.rotation = normalizeRotation(source.rotation + spec.extraRotation)
            }
            is PageSpec.Blank -> out.addPage(PDPage(PDRectangle(spec.widthPt, spec.heightPt)))
            is PageSpec.Image -> addImagePage(out, ImageInput(spec.file, spec.extraRotation, spec.filter, spec.corners), ImagesToPdfOptions())
        }
    }

    /** Renders a PDF page at 200 dpi, cleans it with the page's filter and adds it at the same size. */
    private suspend fun addFilteredPage(out: PDDocument, renderer: PdfPageRenderer, spec: PageSpec.Source) {
        val dpi = 200
        val rendered = renderer.renderDpi(spec.pageIndex, dpi, maxSidePx = 3400)
        val filtered = ImageFilters.apply(rendered, spec.filter)
        if (filtered !== rendered) rendered.recycle()
        try {
            val scale = 72f / dpi
            val rect = PDRectangle(filtered.width * scale, filtered.height * scale)
            val page = PDPage(rect)
            page.rotation = normalizeRotation(spec.extraRotation)
            out.addPage(page)
            val image = pdfImage(out, filtered, spec.filter, 0.92f)
            PDPageContentStream(out, page).use { it.drawImage(image, 0f, 0f, rect.width, rect.height) }
        } finally {
            filtered.recycle()
        }
    }

    /** Black & white pages are stored losslessly (sharp text, small files); photos as JPEG. */
    private fun pdfImage(doc: PDDocument, bitmap: Bitmap, filter: ImageFilter, jpegQuality: Float) =
        if (bitmap.hasAlpha() || filter == ImageFilter.BLACK_WHITE) LosslessFactory.createFromImage(doc, bitmap)
        else JPEGFactory.createFromImage(doc, bitmap, jpegQuality)

    /**
     * One page per image. Each image is decoded upright, optionally filtered (scan clean-up), and
     * [onPage] can add more to the page while the bitmap is still in memory (e.g. an OCR text layer).
     */
    suspend fun imagesToPdf(
        images: List<ImageInput>,
        output: File,
        options: ImagesToPdfOptions,
        progress: Progress = { _, _ -> },
        onPage: suspend (PDDocument, PDPage, Bitmap) -> Unit = { _, _, _ -> },
    ) {
        require(images.isNotEmpty()) { "Choose at least one image" }
        PDDocument(memory()).use { doc ->
            images.forEachIndexed { i, input ->
                currentCoroutineContext().ensureActive()
                val decoded = ImageDecoder.decode(input.file, options.maxImageDimension, input.rotation, input.corners)
                val bitmap = ImageFilters.apply(decoded, input.filter)
                if (bitmap !== decoded) decoded.recycle()
                try {
                    val page = addImagePage(doc, bitmap, options, input.filter)
                    onPage(doc, page, bitmap)
                } finally {
                    bitmap.recycle()
                }
                progress(i + 1, images.size)
            }
            doc.save(output)
        }
    }

    private fun addImagePage(doc: PDDocument, input: ImageInput, options: ImagesToPdfOptions) {
        val decoded = ImageDecoder.decode(input.file, options.maxImageDimension, input.rotation, input.corners)
        val bitmap = ImageFilters.apply(decoded, input.filter)
        if (bitmap !== decoded) decoded.recycle()
        try {
            addImagePage(doc, bitmap, options, input.filter)
        } finally {
            bitmap.recycle()
        }
    }

    private fun addImagePage(doc: PDDocument, bitmap: Bitmap, options: ImagesToPdfOptions, filter: ImageFilter = ImageFilter.ORIGINAL): PDPage {
        val image = pdfImage(doc, bitmap, filter, options.jpegQuality)
        val iw = bitmap.width.toFloat()
        val ih = bitmap.height.toFloat()
        val landscape = when (options.orientation) {
            PageOrientation.AUTO -> iw > ih
            PageOrientation.PORTRAIT -> false
            PageOrientation.LANDSCAPE -> true
        }
        val pageRect = when (options.pageSize) {
            PageSize.FIT -> {
                // Treat the photo as 150 DPI; PDF caps page sides at 14,400 points.
                val scale = minOf(72f / 150f, 14_000f / maxOf(iw, ih))
                PDRectangle(iw * scale + 2 * options.marginPt, ih * scale + 2 * options.marginPt)
            }
            else -> {
                val base = if (options.pageSize == PageSize.A4) PDRectangle.A4 else PDRectangle.LETTER
                if (landscape) PDRectangle(base.height, base.width) else PDRectangle(base.width, base.height)
            }
        }
        val page = PDPage(pageRect)
        doc.addPage(page)
        val availW = pageRect.width - 2 * options.marginPt
        val availH = pageRect.height - 2 * options.marginPt
        val scale = minOf(availW / iw, availH / ih)
        val w = iw * scale
        val h = ih * scale
        PDPageContentStream(doc, page).use { cs ->
            cs.drawImage(image, (pageRect.width - w) / 2, (pageRect.height - h) / 2, w, h)
        }
        return page
    }

    suspend fun addPageNumbers(input: File, output: File, options: PageNumberOptions, progress: Progress = { _, _ -> }) {
        load(input).use { doc ->
            val total = doc.numberOfPages
            val font = PDType1Font.HELVETICA
            doc.pages.forEachIndexed { i, page ->
                currentCoroutineContext().ensureActive()
                val number = options.startAt + i
                val last = options.startAt + total - 1
                val text = when (options.format) {
                    NumberFormat.NUMBER -> "$number"
                    NumberFormat.PAGE_N -> "Page $number"
                    NumberFormat.PAGE_N_OF_TOTAL -> "Page $number of $last"
                    NumberFormat.N_SLASH_TOTAL -> "$number / $last"
                    NumberFormat.URDU -> "صفحہ ${TextStamp.urduDigits(number)} از ${TextStamp.urduDigits(last)}"
                }
                val (vw, vh) = visualSize(page)
                val margin = 28f
                if (!isStandardFontText(text)) {
                    val stamp = TextStamp.render(text, options.fontSize, 0xFF262626.toInt(), bold = false)
                    val w = stamp.widthPt
                    val x = when (options.position.horizontal) {
                        Horizontal.LEFT -> margin
                        Horizontal.CENTER -> (vw - w) / 2
                        Horizontal.RIGHT -> vw - margin - w
                    }
                    val y = if (options.position.top) vh - margin - stamp.heightPt else margin - stamp.heightPt * 0.2f
                    stamp.draw(doc, page, x, y, 1f, 0.0)
                    progress(i + 1, total)
                    return@forEachIndexed
                }
                val textWidth = font.getStringWidth(text) / 1000f * options.fontSize
                val x = when (options.position.horizontal) {
                    Horizontal.LEFT -> margin
                    Horizontal.CENTER -> (vw - textWidth) / 2
                    Horizontal.RIGHT -> vw - margin - textWidth
                }
                val y = if (options.position.top) vh - margin - options.fontSize else margin
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.transform(uprightMatrix(page))
                    cs.beginText()
                    cs.setFont(font, options.fontSize)
                    cs.setNonStrokingColor(0.15f, 0.15f, 0.15f)
                    cs.newLineAtOffset(x, y)
                    cs.showText(text)
                    cs.endText()
                }
                progress(i + 1, total)
            }
            doc.save(output)
        }
    }

    /** True when the built-in PDF fonts can draw [text] as real text (otherwise it is stamped as an image). */
    fun isStandardFontText(text: String): Boolean = runCatching { PDType1Font.HELVETICA_BOLD.encode(text) }.isSuccess

    suspend fun addWatermark(input: File, output: File, options: WatermarkOptions, progress: Progress = { _, _ -> }) {
        val text = options.text.trim()
        require(text.isNotEmpty()) { "Enter the watermark text" }
        if (!isStandardFontText(text)) return addImageWatermark(input, output, options, text, progress)
        load(input).use { doc ->
            val font: PDFont = PDType1Font.HELVETICA_BOLD
            val state = PDExtendedGraphicsState().apply {
                nonStrokingAlphaConstant = options.opacity
                strokingAlphaConstant = options.opacity
            }
            val total = doc.numberOfPages
            doc.pages.forEachIndexed { i, page ->
                currentCoroutineContext().ensureActive()
                val (vw, vh) = visualSize(page)
                var size = options.fontSize
                var width = font.getStringWidth(text) / 1000f * size
                // Keep long text inside the page.
                val maxWidth = if (options.position == WatermarkPosition.DIAGONAL) minOf(vw, vh) * 1.2f else vw * 0.9f
                if (width > maxWidth) {
                    size *= maxWidth / width
                    width = maxWidth
                }
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.transform(uprightMatrix(page))
                    cs.setGraphicsStateParameters(state)
                    cs.setNonStrokingColor(options.color.r, options.color.g, options.color.b)
                    cs.beginText()
                    cs.setFont(font, size)
                    val cx = vw / 2
                    val cy = when (options.position) {
                        WatermarkPosition.TOP -> vh - 40f - size
                        WatermarkPosition.BOTTOM -> 40f
                        else -> vh / 2
                    }
                    if (options.position == WatermarkPosition.DIAGONAL) {
                        val angle = Math.atan2(vh.toDouble(), vw.toDouble())
                        val m = Matrix.getRotateInstance(angle, cx, cy)
                        m.translate(-width / 2, -size / 3)
                        cs.setTextMatrix(m)
                    } else {
                        cs.newLineAtOffset(cx - width / 2, cy - if (options.position == WatermarkPosition.CENTER) size / 3 else 0f)
                    }
                    cs.showText(text)
                    cs.endText()
                }
                progress(i + 1, total)
            }
            doc.save(output)
        }
    }

    /**
     * Watermark for Urdu and other scripts the standard PDF fonts cannot draw: the text is shaped
     * by Android's text engine (proper Nastaliq joining) and stamped as a transparent image.
     */
    private suspend fun addImageWatermark(input: File, output: File, options: WatermarkOptions, text: String, progress: Progress) {
        val color = (0xFF shl 24) or ((options.color.r * 255).toInt() shl 16) or ((options.color.g * 255).toInt() shl 8) or (options.color.b * 255).toInt()
        val stamp = TextStamp.render(text, options.fontSize, color, bold = true)
        load(input).use { doc ->
            val total = doc.numberOfPages
            doc.pages.forEachIndexed { i, page ->
                currentCoroutineContext().ensureActive()
                val (vw, vh) = visualSize(page)
                val maxWidth = if (options.position == WatermarkPosition.DIAGONAL) minOf(vw, vh) * 1.2f else vw * 0.9f
                val scale = minOf(1f, maxWidth / stamp.widthPt)
                val w = stamp.widthPt * scale
                val h = stamp.heightPt * scale
                val (x, y, angle) = when (options.position) {
                    WatermarkPosition.DIAGONAL -> Triple(vw / 2, vh / 2, Math.atan2(vh.toDouble(), vw.toDouble()))
                    WatermarkPosition.CENTER -> Triple(vw / 2, vh / 2, 0.0)
                    WatermarkPosition.TOP -> Triple(vw / 2, vh - 40f - h / 2, 0.0)
                    WatermarkPosition.BOTTOM -> Triple(vw / 2, 40f + h / 2, 0.0)
                }
                stamp.drawCentered(doc, page, x, y, w, h, options.opacity, angle)
                progress(i + 1, total)
            }
            doc.save(output)
        }
    }

    /**
     * Writes a copy with all text-showing operators removed (graphics and images stay), used as
     * the background for editable PowerPoint slides.
     */
    fun removeText(input: File, output: File) {
        load(input).use { doc ->
            for (page in doc.pages) {
                val parser = PDFStreamParser(page)
                parser.parse()
                val kept = ArrayList<Any>()
                val operands = ArrayList<Any>()
                for (token in parser.tokens) {
                    if (token is Operator) {
                        if (token.name !in TEXT_SHOWING) { kept.addAll(operands); kept += token }
                        operands.clear()
                    } else {
                        operands += token
                    }
                }
                val stream = PDStream(doc)
                stream.createOutputStream(COSName.FLATE_DECODE).use { ContentStreamWriter(it).writeTokens(kept) }
                page.setContents(stream)
            }
            doc.save(output)
        }
    }

    private val TEXT_SHOWING = setOf("Tj", "TJ", "'", "\"")

    /** AES-256 encryption. Without an owner password a random one is used. */
    suspend fun protect(input: File, output: File, userPassword: String, allowPrinting: Boolean = true) {
        require(userPassword.isNotEmpty()) { "Enter a password" }
        currentCoroutineContext().ensureActive()
        load(input).use { doc ->
            val permissions = AccessPermission().apply { setCanPrint(allowPrinting) }
            val policy = StandardProtectionPolicy(UUID.randomUUID().toString(), userPassword, permissions)
            policy.encryptionKeyLength = 256
            doc.protect(policy)
            doc.save(output)
        }
    }

    /** Removes the password from a PDF the user can open. */
    suspend fun unlock(input: File, output: File, password: String) {
        currentCoroutineContext().ensureActive()
        val doc = try {
            PDDocument.load(input, password, memory())
        } catch (e: InvalidPasswordException) {
            throw IllegalArgumentException("That password is not correct")
        }
        doc.use {
            it.isAllSecurityToBeRemoved = true
            it.save(output)
        }
    }

    /** Width and height of the page as the reader sees it (after /Rotate). */
    internal fun visualSize(page: PDPage): Pair<Float, Float> {
        val box = page.cropBox
        return if (normalizeRotation(page.rotation) % 180 == 0) box.width to box.height else box.height to box.width
    }

    /**
     * Maps upright "visual" coordinates (origin at the bottom-left of the page as displayed)
     * into the page's user space, so stamps read correctly on rotated pages.
     */
    internal fun uprightMatrix(page: PDPage): Matrix {
        val b = page.cropBox
        val x0 = b.lowerLeftX
        val y0 = b.lowerLeftY
        return when (normalizeRotation(page.rotation)) {
            90 -> Matrix(0f, 1f, -1f, 0f, x0 + b.width, y0)
            180 -> Matrix(-1f, 0f, 0f, -1f, x0 + b.width, y0 + b.height)
            270 -> Matrix(0f, -1f, 1f, 0f, x0, y0 + b.height)
            else -> Matrix(1f, 0f, 0f, 1f, x0, y0)
        }
    }
}

/**
 * An image for Images to PDF / Scan: [rotation] in degrees, [filter] for scan clean-up, [corners]
 * to flatten the page out of the photo (see [com.naeemhashmi.pdfeditor.core.image.Corners]).
 */
data class ImageInput(val file: File, val rotation: Int = 0, val filter: ImageFilter = ImageFilter.ORIGINAL, val corners: List<Float>? = null)

enum class PageSize { A4, LETTER, FIT }
enum class PageOrientation { AUTO, PORTRAIT, LANDSCAPE }

data class ImagesToPdfOptions(
    val pageSize: PageSize = PageSize.A4,
    val orientation: PageOrientation = PageOrientation.AUTO,
    val marginPt: Float = 0f,
    val jpegQuality: Float = 0.92f,
    val maxImageDimension: Int = 3000,
)

enum class Horizontal { LEFT, CENTER, RIGHT }

enum class NumberPosition(val top: Boolean, val horizontal: Horizontal) {
    BOTTOM_CENTER(false, Horizontal.CENTER), BOTTOM_RIGHT(false, Horizontal.RIGHT), BOTTOM_LEFT(false, Horizontal.LEFT),
    TOP_CENTER(true, Horizontal.CENTER), TOP_RIGHT(true, Horizontal.RIGHT), TOP_LEFT(true, Horizontal.LEFT),
}

enum class NumberFormat { NUMBER, PAGE_N, PAGE_N_OF_TOTAL, N_SLASH_TOTAL, URDU }

data class PageNumberOptions(
    val position: NumberPosition = NumberPosition.BOTTOM_CENTER,
    val format: NumberFormat = NumberFormat.NUMBER,
    val startAt: Int = 1,
    val fontSize: Float = 11f,
)

enum class WatermarkPosition { DIAGONAL, CENTER, TOP, BOTTOM }

enum class WatermarkColor(val r: Float, val g: Float, val b: Float) {
    GRAY(0.45f, 0.45f, 0.45f), RED(0.80f, 0.10f, 0.10f), BLUE(0.10f, 0.30f, 0.80f), BLACK(0f, 0f, 0f),
}

data class WatermarkOptions(
    val text: String,
    val fontSize: Float = 60f,
    val opacity: Float = 0.3f,
    val position: WatermarkPosition = WatermarkPosition.DIAGONAL,
    val color: WatermarkColor = WatermarkColor.GRAY,
)
