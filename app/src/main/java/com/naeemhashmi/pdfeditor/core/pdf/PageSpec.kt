package com.naeemhashmi.pdfeditor.core.pdf

import com.naeemhashmi.pdfeditor.core.image.ImageFilter
import java.io.File

/** One page of a document being assembled (Organize, Remove, Extract, Rotate, Split). */
sealed interface PageSpec {
    /**
     * Page [pageIndex] (0-based) of source document [sourceIndex], turned by [extraRotation] degrees.
     * With a [filter], the page is rendered as an image and cleaned (e.g. a scanned page).
     */
    data class Source(val sourceIndex: Int, val pageIndex: Int, val extraRotation: Int = 0, val filter: ImageFilter = ImageFilter.ORIGINAL) : PageSpec

    /** An empty page, sized in PDF points. */
    data class Blank(val widthPt: Float, val heightPt: Float) : PageSpec

    /** A page holding a single image scaled to fit. */
    data class Image(val file: File, val extraRotation: Int = 0, val filter: ImageFilter = ImageFilter.ORIGINAL, val corners: List<Float>? = null) : PageSpec
}

/** Normalises any angle to one of 0, 90, 180, 270. */
fun normalizeRotation(degrees: Int): Int = ((degrees % 360) + 360) % 360 / 90 * 90
