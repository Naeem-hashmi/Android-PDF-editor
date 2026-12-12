package com.naeemhashmi.pdfeditor.core.tasks

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A complete, serialisable description of one job, so it can run in the background, survive the
 * app being closed, and be retried. All input paths point into the task's own private folder.
 * Passwords are never stored here (see [TaskSecrets]).
 */
@Serializable
sealed interface TaskSpec {
    /** [com.naeemhashmi.pdfeditor.ui.Tool] name, for the icon and filters. */
    val tool: String
    /** Short human title, e.g. "Compress report.pdf". */
    val title: String
}

/**
 * A page in an assembled document. [source] = -1 means a blank page of [blankW] × [blankH] points;
 * with [image] set the page is that photo, flattened by [corners]. [filter] cleans either kind.
 */
@Serializable
data class PageDto(
    val source: Int, val page: Int, val rotation: Int = 0, val blankW: Float = 0f, val blankH: Float = 0f,
    val image: String? = null, val filter: String = "ORIGINAL", val corners: List<Float>? = null,
)

@Serializable
data class ImageDto(val path: String, val rotation: Int = 0, val filter: String = "ORIGINAL", val corners: List<Float>? = null)

/** Positions are fractions (0..1) of the page as displayed, origin top-left. */
@Serializable
data class BoxDto(val page: Int, val left: Float, val top: Float, val right: Float, val bottom: Float)

@Serializable
sealed interface EditItem {
    val page: Int

    @Serializable @SerialName("text")
    data class Text(
        override val page: Int, val x: Float, val y: Float, val text: String,
        val sizePt: Float, val color: Long, val bold: Boolean = false,
    ) : EditItem

    /** An image (or signature) with its box in page fractions. */
    @Serializable @SerialName("image")
    data class Image(override val page: Int, val path: String, val box: BoxDto) : EditItem

    @Serializable @SerialName("shape")
    data class Shape(
        override val page: Int, val kind: String, val box: BoxDto,
        val strokeColor: Long, val strokeWidthPt: Float, val fillColor: Long? = null,
    ) : EditItem

    /** Freehand pen or highlighter; points are (x, y) pairs in page fractions. */
    @Serializable @SerialName("ink")
    data class Ink(
        override val page: Int, val points: List<Float>, val color: Long,
        val widthPt: Float, val highlighter: Boolean = false,
    ) : EditItem
}

@Serializable @SerialName("assemble")
data class AssembleSpec(
    override val tool: String, override val title: String,
    val sources: List<String>, val pages: List<PageDto>,
    val outName: String, val folder: String, val separateFiles: Boolean = false,
) : TaskSpec

@Serializable @SerialName("merge")
data class MergeSpec(override val tool: String, override val title: String, val inputs: List<String>, val outName: String) : TaskSpec

@Serializable @SerialName("split")
data class SplitSpec(override val tool: String, override val title: String, val input: String, val groups: List<List<Int>>, val baseName: String) : TaskSpec

@Serializable @SerialName("compress")
data class CompressSpec(override val tool: String, override val title: String, val input: String, val level: String, val outName: String) : TaskSpec

@Serializable @SerialName("images")
data class ImagesToPdfSpec(
    override val tool: String, override val title: String,
    val images: List<ImageDto>, val pageSize: String, val orientation: String, val marginPt: Float,
    val outName: String, val folder: String,
    /** When set, OCR adds an invisible text layer so the PDF is searchable. */
    val ocrLanguage: String? = null,
    val saveAsImages: Boolean = false,
) : TaskSpec

@Serializable @SerialName("numbers")
data class PageNumbersSpec(
    override val tool: String, override val title: String, val input: String,
    val position: String, val format: String, val startAt: Int, val fontSize: Float, val outName: String,
) : TaskSpec

@Serializable @SerialName("watermark")
data class WatermarkSpec(
    override val tool: String, override val title: String, val input: String,
    val text: String, val fontSize: Float, val opacity: Float, val position: String, val color: String, val outName: String,
) : TaskSpec

@Serializable @SerialName("protect")
data class ProtectSpec(override val tool: String, override val title: String, val input: String, val allowPrint: Boolean, val outName: String) : TaskSpec

@Serializable @SerialName("unlock")
data class UnlockSpec(override val tool: String, override val title: String, val input: String, val outName: String) : TaskSpec

enum class TextFormat(val extension: String, val mimeType: String) {
    TXT("txt", "text/plain"),
    MD("md", "text/markdown"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    /** Page-by-page results for the in-app reader; the user saves from there. */
    READER("json", "application/json"),
}

@Serializable @SerialName("text")
data class ExtractTextSpec(
    override val tool: String, override val title: String, val input: String,
    val ocrMode: String, val language: String, val format: String, val baseName: String,
    val ai: com.naeemhashmi.pdfeditor.core.ai.AiOcrConfig? = null,
    val useDefaultAi: Boolean = true,
) : TaskSpec

@Serializable @SerialName("ppt")
data class PdfToPptSpec(
    override val tool: String, override val title: String, val input: String,
    val editable: Boolean, val language: String, val outName: String,
) : TaskSpec

@Serializable @SerialName("pdf-images")
data class PdfToImagesSpec(override val tool: String, override val title: String, val input: String, val format: String, val dpi: Int, val baseName: String) : TaskSpec

@Serializable @SerialName("excel")
data class PdfToExcelSpec(override val tool: String, override val title: String, val input: String, val ocrMode: String, val language: String, val outName: String) : TaskSpec

@Serializable @SerialName("ocr-pdf")
data class OcrPdfSpec(override val tool: String, override val title: String, val input: String, val language: String, val ocrMode: String, val outName: String) : TaskSpec

@Serializable @SerialName("office")
data class OfficeToPdfSpec(override val tool: String, override val title: String, val input: String, val sourceName: String, val outName: String) : TaskSpec

@Serializable @SerialName("edit")
data class EditPdfSpec(override val tool: String, override val title: String, val input: String, val items: List<EditItem>, val outName: String, val folder: String) : TaskSpec

@Serializable @SerialName("form")
data class FillFormSpec(override val tool: String, override val title: String, val input: String, val values: Map<String, String>, val flatten: Boolean, val outName: String) : TaskSpec

@Serializable @SerialName("crop")
data class CropSpec(
    override val tool: String, override val title: String, val input: String,
    val left: Float, val top: Float, val right: Float, val bottom: Float,
    /** 0-based pages to crop; empty means all pages. */
    val pages: List<Int>, val outName: String,
) : TaskSpec

@Serializable @SerialName("redact")
data class RedactSpec(override val tool: String, override val title: String, val input: String, val boxes: List<BoxDto>, val outName: String) : TaskSpec

@Serializable @SerialName("repair")
data class RepairSpec(override val tool: String, override val title: String, val input: String, val outName: String) : TaskSpec

@Serializable @SerialName("compare")
data class CompareSpec(override val tool: String, override val title: String, val first: String, val second: String, val firstName: String, val secondName: String, val outName: String) : TaskSpec

@Serializable @SerialName("pdfa")
data class PdfASpec(override val tool: String, override val title: String, val input: String, val strict: Boolean, val outName: String) : TaskSpec

@Serializable @SerialName("metadata")
data class MetadataSpec(
    override val tool: String, override val title: String, val input: String,
    val docTitle: String, val author: String, val subject: String, val keywords: String,
    val removeAll: Boolean, val outName: String,
) : TaskSpec
