package com.naeemhashmi.pdfeditor.core.pdf

import android.content.Context
import com.naeemhashmi.pdfeditor.core.ocr.OcrPage
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.util.Matrix

/**
 * Adds OCR results to a page as invisible text (PDF render mode 3), placed exactly over each
 * word. The page looks unchanged but becomes searchable, selectable and readable by screen
 * readers. Arabic-script words use an embedded Noto Naskh Arabic subset; others Noto Sans.
 */
class TextLayer(context: Context, private val doc: PDDocument) {

    private val latin: PDFont = context.assets.open("fonts/NotoSans-Regular.ttf").use { PDType0Font.load(doc, it, true) }
    private val arabic: PDFont = context.assets.open("fonts/NotoNaskhArabic-Regular.ttf").use { PDType0Font.load(doc, it, true) }

    fun add(page: PDPage, ocr: OcrPage) {
        val words = ocr.words.filter { it.text.isNotBlank() && it.box.width() > 0 && it.box.height() > 0 }
        if (words.isEmpty()) return
        val (vw, vh) = PdfEngine.visualSize(page)
        val sx = vw / ocr.width
        val sy = vh / ocr.height
        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            cs.transform(PdfEngine.uprightMatrix(page))
            cs.beginText()
            cs.setRenderingMode(RenderingMode.NEITHER)
            for (word in words) {
                val font = if (word.text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' || it in '\uFB50'..'\uFEFF' }) arabic else latin
                val text = encodable(font, word.text)
                if (text.isEmpty()) continue
                val height = word.box.height() * sy
                val size = (height * 0.85f).coerceIn(2f, 200f)
                val natural = font.getStringWidth(text) / 1000f * size
                if (natural <= 0f) continue
                val width = word.box.width() * sx
                cs.setFont(font, size)
                cs.setHorizontalScaling((100f * width / natural).coerceIn(10f, 1000f))
                // Baseline sits slightly above the bottom of the word box.
                cs.setTextMatrix(Matrix.getTranslateInstance(word.box.left * sx, vh - word.box.bottom * sy + height * 0.18f))
                cs.showText(text)
            }
            cs.endText()
        }
    }

    /** Drops characters the font has no glyph for, so one odd symbol can't fail the page. */
    private fun encodable(font: PDFont, text: String): String {
        if (runCatching { font.encode(text) }.isSuccess) return text
        val sb = StringBuilder()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val s = String(Character.toChars(cp))
            if (runCatching { font.encode(s) }.isSuccess) sb.append(s)
            i += Character.charCount(cp)
        }
        return sb.toString()
    }
}
