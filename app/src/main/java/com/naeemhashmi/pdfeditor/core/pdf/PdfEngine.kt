package com.naeemhashmi.pdfeditor.core.pdf

import com.tom_roush.pdfbox.io.MemoryUsageSetting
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
        try {
            PDDocument(memory()).use { out ->
                pages.forEachIndexed { i, spec ->
                    currentCoroutineContext().ensureActive()
                    addPage(out, docs, spec)
                    progress(i + 1, pages.size)
                }
                out.save(output)
            }
        } finally {
            docs.forEach { it.close() }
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
            is PageSpec.Image -> addImagePage(out, spec.file, ImagesToPdfOptions(), spec.extraRotation)
        }
    }

    suspend fun imagesToPdf(images: List<Pair<File, Int>>, output: File, options: ImagesToPdfOptions, progress: Progress = { _, _ -> }) {
        require(images.isNotEmpty()) { "Choose at least one image" }
        PDDocument(memory()).use { doc ->
            images.forEachIndexed { i, (file, rotation) ->
                currentCoroutineContext().ensureActive()
                addImagePage(doc, file, options, rotation)
                progress(i + 1, images.size)
            }
            doc.save(output)
        }
    }

    private fun addImagePage(doc: PDDocument, file: File, options: ImagesToPdfOptions, rotation: Int) {
        val bitmap = ImageDecoder.decode(file, options.maxImageDimension, rotation)
        try {
            val image = if (bitmap.hasAlpha()) {
                LosslessFactory.createFromImage(doc, bitmap)
            } else {
                JPEGFactory.createFromImage(doc, bitmap, options.jpegQuality)
            }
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
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun addPageNumbers(input: File, output: File, options: PageNumberOptions, progress: Progress = { _, _ -> }) {
        load(input).use { doc ->
            val total = doc.numberOfPages
            val font = PDType1Font.HELVETICA
            doc.pages.forEachIndexed { i, page ->
                currentCoroutineContext().ensureActive()
                val number = options.startAt + i
                val text = when (options.format) {
                    NumberFormat.NUMBER -> "$number"
                    NumberFormat.PAGE_N -> "Page $number"
                    NumberFormat.PAGE_N_OF_TOTAL -> "Page $number of ${options.startAt + total - 1}"
                    NumberFormat.N_SLASH_TOTAL -> "$number / ${options.startAt + total - 1}"
                }
                val (vw, vh) = visualSize(page)
                val textWidth = font.getStringWidth(text) / 1000f * options.fontSize
                val margin = 28f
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

    /** Throws if [text] uses characters the built-in PDF fonts cannot draw. */
    fun checkStandardFontText(text: String) {
        try {
            PDType1Font.HELVETICA_BOLD.encode(text)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("Watermark text currently supports English letters, numbers and common symbols only")
        }
    }

    suspend fun addWatermark(input: File, output: File, options: WatermarkOptions, progress: Progress = { _, _ -> }) {
        val text = options.text.trim()
        require(text.isNotEmpty()) { "Enter the watermark text" }
        checkStandardFontText(text)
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

enum class PageSize { A4, LETTER, FIT }
enum class PageOrientation { AUTO, PORTRAIT, LANDSCAPE }

data class ImagesToPdfOptions(
    val pageSize: PageSize = PageSize.A4,
    val orientation: PageOrientation = PageOrientation.AUTO,
    val marginPt: Float = 0f,
    val jpegQuality: Float = 0.9f,
    val maxImageDimension: Int = 3000,
)

enum class Horizontal { LEFT, CENTER, RIGHT }

enum class NumberPosition(val top: Boolean, val horizontal: Horizontal) {
    BOTTOM_CENTER(false, Horizontal.CENTER), BOTTOM_RIGHT(false, Horizontal.RIGHT), BOTTOM_LEFT(false, Horizontal.LEFT),
    TOP_CENTER(true, Horizontal.CENTER), TOP_RIGHT(true, Horizontal.RIGHT), TOP_LEFT(true, Horizontal.LEFT),
}

enum class NumberFormat { NUMBER, PAGE_N, PAGE_N_OF_TOTAL, N_SLASH_TOTAL }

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
