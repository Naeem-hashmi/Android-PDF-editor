package com.naeemhashmi.pdfeditor.core

import android.graphics.Rect
import com.naeemhashmi.pdfeditor.core.ocr.HybridOcrEngine
import com.naeemhashmi.pdfeditor.core.ocr.HybridOcrEngine.Companion.isMostlyLatin
import com.naeemhashmi.pdfeditor.core.ocr.OcrLine
import com.naeemhashmi.pdfeditor.core.ocr.OcrPage
import com.naeemhashmi.pdfeditor.core.ocr.OcrParagraph
import com.naeemhashmi.pdfeditor.core.ocr.OcrWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HybridOcrTest {
    private fun word(t: String, l: Int, top: Int, r: Int, b: Int) = OcrWord(t, Rect(l, top, r, b), 0.9f)

    @Test fun englishLinesReplaceTesseractGuessesAndOrderIsKept() {
        val urdu = OcrPage(
            listOf(
                OcrParagraph(listOf(OcrLine(listOf(word("اطلاع", 600, 10, 700, 50), word("عام", 500, 10, 580, 50))))),
                OcrParagraph(listOf(OcrLine(listOf(word("گڈ", 100, 100, 200, 140), word("ہیسٹ", 220, 100, 330, 140))))), // Tesseract misreading English
                OcrParagraph(listOf(OcrLine(listOf(word("شکریہ", 600, 200, 700, 240))))),
            ),
            800, 300,
        )
        val english = OcrLine(listOf(word("Good", 100, 100, 200, 140), word("test", 220, 100, 330, 140)))
        assertTrue(english.isMostlyLatin())
        assertFalse(OcrLine(listOf(word("اطلاع", 0, 0, 1, 1))).isMostlyLatin())
        val merged = HybridOcrEngine.merge(urdu, listOf(english))
        assertEquals(listOf("اطلاع عام", "Good test", "شکریہ"), merged.paragraphs.map { it.text })
    }
}
