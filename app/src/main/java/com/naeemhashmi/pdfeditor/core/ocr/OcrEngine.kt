package com.naeemhashmi.pdfeditor.core.ocr

import android.content.Context
import android.graphics.Bitmap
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

/** Path B: reads text from a page image. Returns paragraphs in reading order. */
interface OcrEngine : Closeable {
    suspend fun recognize(page: Bitmap): List<String>

    companion object {
        /**
         * English uses Google ML Kit (fast, bundled, offline). ML Kit cannot read Arabic script,
         * so Urdu uses Tesseract with the bundled `urd` model (plus `eng` for mixed pages).
         */
        fun create(context: Context, language: OcrLanguage): OcrEngine = when (language) {
            OcrLanguage.ENGLISH -> MlKitOcrEngine()
            OcrLanguage.URDU -> TesseractOcrEngine(context, "urd")
            OcrLanguage.ENGLISH_URDU -> TesseractOcrEngine(context, "urd+eng")
        }
    }
}
