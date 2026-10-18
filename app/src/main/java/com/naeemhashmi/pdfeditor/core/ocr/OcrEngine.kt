package com.naeemhashmi.pdfeditor.core.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import java.io.Closeable

enum class OcrLanguage(val label: String) {
    ENGLISH("English"),
    URDU("Urdu (اردو)"),
    ENGLISH_URDU("English + Urdu"),
}

/** When to read page images instead of (or in addition to) stored text. */
enum class OcrMode {
    /** OCR only pages that have no stored text, i.e. scans. */
    AUTO,
    /** OCR every page, even if it has text. */
    ALWAYS,
    /** Never OCR; scanned pages come out empty. */
    NEVER,
}

/** One recognised word. [box] is in pixels of the image given to the engine; [confidence] is 0..1. */
data class OcrWord(val text: String, val box: Rect, val confidence: Float)

data class OcrLine(val words: List<OcrWord>) {
    val text: String get() = words.joinToString(" ") { it.text }
    val box: Rect get() = Rect(words.minOf { it.box.left }, words.minOf { it.box.top }, words.maxOf { it.box.right }, words.maxOf { it.box.bottom })
}

data class OcrParagraph(val lines: List<OcrLine>) {
    val text: String get() = lines.joinToString(" ") { it.text }
}

data class OcrPage(val paragraphs: List<OcrParagraph>, val width: Int, val height: Int) {
    val words: List<OcrWord> get() = paragraphs.flatMap { p -> p.lines.flatMap { it.words } }
}

/** Path B: reads text from a page image. */
interface OcrEngine : Closeable {
    suspend fun recognize(page: Bitmap): OcrPage

    companion object {
        /** Words below this confidence are highlighted for the user to check. */
        const val LOW_CONFIDENCE = 0.6f

        /**
         * English uses Google ML Kit (fast, bundled, offline). ML Kit cannot read Arabic script,
         * so Urdu uses Tesseract with the bundled `urd` model; mixed pages combine the two.
         */
        fun create(context: Context, language: OcrLanguage): OcrEngine = when (language) {
            OcrLanguage.ENGLISH -> MlKitOcrEngine()
            OcrLanguage.URDU -> TesseractOcrEngine(context, "urd")
            OcrLanguage.ENGLISH_URDU -> HybridOcrEngine(context)
        }

        /**
         * ML Kit benefits from paper clean-up; Tesseract binarises on its own and measured
         * slightly worse on cleaned Urdu pages, so it only gets a straightened greyscale page.
         */
        fun cleansPaper(language: OcrLanguage): Boolean = language == OcrLanguage.ENGLISH

        /** Rendering resolution: Nastaliq's small dots and joins need more pixels than Latin. */
        fun dpiFor(language: OcrLanguage, accurate: Boolean): Int = when {
            !accurate -> 300
            language == OcrLanguage.ENGLISH -> 300
            else -> 400
        }
    }
}
