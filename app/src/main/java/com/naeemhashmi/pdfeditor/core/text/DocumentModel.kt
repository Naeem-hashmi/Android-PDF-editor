package com.naeemhashmi.pdfeditor.core.text

/** Reading-order content pulled out of a PDF, ready to be written as Word, text, etc. */
sealed interface TextBlock {
    val text: String

    data class Heading(override val text: String, val level: Int) : TextBlock
    /** [uncertain] marks character ranges of OCR words with low confidence. */
    data class Paragraph(
        override val text: String,
        val bold: Boolean = false,
        val uncertain: List<IntRange> = emptyList(),
    ) : TextBlock
}

enum class TextSource {
    /** Real text stored in the PDF: exact. */
    DIGITAL,
    /** Read from the page image with OCR: may contain recognition errors. */
    OCR,
    /** Provider-generated transcription; no word-position or confidence claims. */
    AI,
    /** Nothing readable on this page. */
    EMPTY,
}

data class ExtractedPage(val index: Int, val blocks: List<TextBlock>, val source: TextSource) {
    val text: String get() = blocks.joinToString("\n\n") { it.text }
}

/** A word with its position on the page as displayed, in PDF points from the top-left corner. */
data class PositionedWord(val text: String, val x: Float, val y: Float, val width: Float, val height: Float)

/** A line of text with position and style, for rebuilding layouts (editable PowerPoint). */
data class PositionedLine(val text: String, val x: Float, val top: Float, val width: Float, val fontSize: Float, val bold: Boolean)

data class ExtractedDocument(val pages: List<ExtractedPage>) {
    val ocrPageCount: Int get() = pages.count { it.source == TextSource.OCR || it.source == TextSource.AI }
    val emptyPageCount: Int get() = pages.count { it.source == TextSource.EMPTY }
}

private fun Char.isArabicScript(): Boolean = this in '\u0600'..'\u06FF' || this in '\u0750'..'\u077F' ||
    this in '\u08A0'..'\u08FF' || this in '\uFB50'..'\uFDFF' || this in '\uFE70'..'\uFEFF'

/** True when most letters are Arabic-script (Urdu, Arabic, Persian), so text runs right-to-left. */
fun String.isRightToLeft(): Boolean {
    var rtl = 0
    var letters = 0
    for (c in this) {
        if (c.isArabicScript()) { rtl++; letters++ } else if (c.isLetter()) letters++
    }
    return letters > 0 && rtl * 2 >= letters
}
