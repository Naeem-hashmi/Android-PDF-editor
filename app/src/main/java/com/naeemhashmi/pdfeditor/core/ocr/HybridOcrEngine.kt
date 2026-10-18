package com.naeemhashmi.pdfeditor.core.ocr

import android.content.Context
import android.graphics.Bitmap

/**
 * Pages mixing Urdu and English. Running Tesseract with "urd+eng" together roughly halves Urdu
 * accuracy (measured: ~50% character errors vs ~20% for "urd" alone on Nastaliq), so Urdu is read
 * by Tesseract alone and English lines come from ML Kit, which is far better at Latin text.
 */
class HybridOcrEngine(context: Context) : OcrEngine {
    private val urdu = TesseractOcrEngine(context, "urd")
    private val latin = MlKitOcrEngine()

    override suspend fun recognize(page: Bitmap): OcrPage {
        val urduPage = urdu.recognize(page)
        val latinLines = latin.recognize(page).paragraphs.flatMap { it.lines }.filter { it.isMostlyLatin() }
        if (latinLines.isEmpty()) return urduPage
        return merge(urduPage, latinLines)
    }

    override fun close() {
        urdu.close()
        latin.close()
    }

    companion object {
        internal fun OcrLine.isMostlyLatin(): Boolean {
            val letters = text.count { it.isLetter() }
            val ascii = text.count { it in 'A'..'Z' || it in 'a'..'z' }
            return letters >= 2 && ascii >= letters * 0.8
        }

        /** Replaces Tesseract's guesses inside English line areas with ML Kit's English lines. */
        internal fun merge(urduPage: OcrPage, latinLines: List<OcrLine>): OcrPage {
            fun covered(w: OcrWord): Boolean = latinLines.any { line ->
                val b = line.box
                w.box.centerX() in (b.left - 4)..(b.right + 4) && w.box.centerY() in (b.top - 4)..(b.bottom + 4)
            }
            val kept = urduPage.paragraphs.map { p ->
                OcrParagraph(p.lines.map { l -> OcrLine(l.words.filterNot(::covered)) }.filter { it.words.isNotEmpty() })
            }.filter { it.lines.isNotEmpty() }
            val paragraphs = (kept + latinLines.map { OcrParagraph(listOf(it)) }).sortedBy { it.lines.first().box.top }
            return OcrPage(paragraphs, urduPage.width, urduPage.height)
        }
    }
}
