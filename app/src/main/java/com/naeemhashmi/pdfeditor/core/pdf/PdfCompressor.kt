package com.naeemhashmi.pdfeditor.core.pdf

import android.graphics.Bitmap
import androidx.core.graphics.scale
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.util.IdentityHashMap

enum class CompressionLevel(val maxImageDimension: Int, val jpegQuality: Float) {
    /** Smallest file, visibly softer images. */
    EXTREME(1100, 0.45f),
    /** Good quality, good compression. */
    RECOMMENDED(1700, 0.65f),
    /** Near-original quality, smaller gain. */
    LESS(2600, 0.82f),
}

data class CompressResult(val originalBytes: Long, val compressedBytes: Long, val imagesRecompressed: Int) {
    val alreadyOptimal: Boolean get() = compressedBytes >= originalBytes
    val savedPercent: Int get() =
        if (originalBytes == 0L) 0 else ((originalBytes - compressedBytes) * 100 / originalBytes).toInt().coerceAtLeast(0)
}

/**
 * Shrinks PDFs on the device. Most of a PDF's weight is images, so each image is downscaled
 * to the level's limit and re-encoded as JPEG; it is only replaced when that makes it smaller.
 * Uncompressed content streams are Flate-compressed too. If nothing helps, the original is kept.
 */
object PdfCompressor {

    suspend fun compress(input: File, output: File, level: CompressionLevel, progress: Progress = { _, _ -> }): CompressResult {
        var recompressed = 0
        PdfEngine.load(input).use { doc ->
            val replaced = IdentityHashMap<COSBase, PDImageXObject>()
            val visitedForms = IdentityHashMap<COSBase, Boolean>()
            val total = doc.numberOfPages
            doc.pages.forEachIndexed { i, page ->
                currentCoroutineContext().ensureActive()
                page.resources?.let { recompressed += processResources(doc, it, level, replaced, visitedForms) }
                progress(i + 1, total)
            }
            flateUncompressedStreams(doc)
            doc.save(output)
        }
        val before = input.length()
        if (output.length() >= before) input.copyTo(output, overwrite = true)
        return CompressResult(before, output.length(), recompressed)
    }

    private suspend fun processResources(
        doc: PDDocument,
        resources: PDResources,
        level: CompressionLevel,
        replaced: IdentityHashMap<COSBase, PDImageXObject>,
        visitedForms: IdentityHashMap<COSBase, Boolean>,
    ): Int {
        var count = 0
        for (name in resources.xObjectNames.toList()) {
            currentCoroutineContext().ensureActive()
            val xObject = runCatching { resources.getXObject(name) }.getOrNull() ?: continue
            when (xObject) {
                is PDImageXObject -> {
                    val key = xObject.cosObject
                    val replacement = replaced[key] ?: recompress(doc, xObject, level)?.also {
                        replaced[key] = it
                        count++
                    }
                    if (replacement != null) resources.put(name, replacement)
                }
                is PDFormXObject -> {
                    if (visitedForms.put(xObject.cosObject, true) == null) {
                        xObject.resources?.let { count += processResources(doc, it, level, replaced, visitedForms) }
                    }
                }
            }
        }
        return count
    }

    private fun recompress(doc: PDDocument, image: PDImageXObject, level: CompressionLevel): PDImageXObject? {
        // Leave masks, line-art and tiny images alone: they compress better as they are.
        if (image.isStencil || image.bitsPerComponent == 1) return null
        if (image.width * image.height < 96 * 96) return null
        val originalLength = image.cosObject.length
        val bitmap: Bitmap = runCatching { image.image }.getOrNull() ?: return null
        try {
            val longest = maxOf(bitmap.width, bitmap.height)
            val scaled = if (longest > level.maxImageDimension) {
                val s = level.maxImageDimension.toFloat() / longest
                bitmap.scale((bitmap.width * s).toInt().coerceAtLeast(1), (bitmap.height * s).toInt().coerceAtLeast(1))
            } else bitmap
            try {
                val candidate = JPEGFactory.createFromImage(doc, scaled, level.jpegQuality)
                val candidateLength = candidate.cosObject.length + (candidate.cosObject.getCOSStream(COSName.SMASK)?.length ?: 0)
                // Only worth it when clearly smaller.
                return if (candidateLength < originalLength * 0.9) candidate else null
            } finally {
                if (scaled !== bitmap) scaled.recycle()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun flateUncompressedStreams(doc: PDDocument) {
        for (obj in doc.document.objects) {
            val stream = obj.`object` as? COSStream ?: continue
            if (stream.filters != null) continue
            val type = stream.getCOSName(COSName.TYPE)
            if (type == COSName.METADATA || type == COSName.XREF || type == COSName.OBJ_STM) continue
            val data = stream.createRawInputStream().use { it.readBytes() }
            if (data.size < 64) continue
            stream.createOutputStream(COSName.FLATE_DECODE).use { it.write(data) }
        }
    }
}
