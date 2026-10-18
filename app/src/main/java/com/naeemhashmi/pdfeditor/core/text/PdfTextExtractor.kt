package com.naeemhashmi.pdfeditor.core.text

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.StringWriter

/**
 * Path A: reads the real text stored in a digital PDF, with font size and weight, and groups
 * it into headings and paragraphs. Exact – no recognition involved.
 */
class PdfTextExtractor(private val document: PDDocument) {

    /** [y] is the baseline measured from the top of the page; [hardBreak] marks PdfBox's own paragraph end. */
    private data class Line(
        val text: String, val fontSize: Float, val bold: Boolean, val y: Float,
        val x: Float, val width: Float, var hardBreak: Boolean = false,
    )

    private inner class Stripper : PDFTextStripper() {
        val lines = mutableListOf<Line>()
        val words = mutableListOf<PositionedWord>()
        private val buffer = StringBuilder()
        private var minX = Float.MAX_VALUE
        private var maxX = 0f
        private var sizeSum = 0f
        private var glyphs = 0
        private var boldGlyphs = 0
        private var lineY = Float.NaN

        override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
            buffer.append(text)
            if (textPositions.isNotEmpty() && text.isNotBlank()) {
                val first = textPositions.first()
                val last = textPositions.last()
                val height = textPositions.maxOf { it.heightDir }.coerceAtLeast(first.fontSizeInPt * 0.7f)
                words += PositionedWord(text.trim(), first.xDirAdj, first.yDirAdj - height, last.xDirAdj + last.widthDirAdj - first.xDirAdj, height)
            }
            for (p in textPositions) {
                if (lineY.isNaN()) lineY = p.yDirAdj
                minX = minOf(minX, p.xDirAdj)
                maxX = maxOf(maxX, p.xDirAdj + p.widthDirAdj)
                sizeSum += p.fontSizeInPt
                glyphs++
                val font = p.font
                val name = font?.name.orEmpty()
                val descriptor = font?.fontDescriptor
                if (name.contains("Bold", ignoreCase = true) || name.contains("Black", ignoreCase = true) ||
                    descriptor?.isForceBold == true || (descriptor?.fontWeight ?: 0f) >= 700f
                ) boldGlyphs++
            }
        }

        override fun writeWordSeparator() { buffer.append(' ') }
        override fun writeLineSeparator() { flushLine() }
        override fun writeParagraphEnd() { flushLine(); lines.lastOrNull()?.hardBreak = true }
        override fun writePageEnd() { flushLine() }

        private fun flushLine() {
            val text = buffer.toString().trim()
            if (text.isNotEmpty()) {
                lines += Line(
                    text, if (glyphs == 0) 0f else sizeSum / glyphs, glyphs > 0 && boldGlyphs * 2 > glyphs, lineY,
                    if (minX == Float.MAX_VALUE) 0f else minX, (maxX - minX).coerceAtLeast(0f),
                )
            }
            buffer.setLength(0)
            sizeSum = 0f
            glyphs = 0
            boldGlyphs = 0
            lineY = Float.NaN
            minX = Float.MAX_VALUE
            maxX = 0f
        }
    }

    /**
     * Groups lines into paragraphs. A new paragraph starts when PdfBox detects one, when the
     * font size changes noticeably (e.g. heading to body), or when the gap to the previous line
     * is clearly larger than normal line spacing (or text jumps up, as in a new column).
     */
    private fun groupParagraphs(lines: List<Line>): List<List<Line>> {
        val paragraphs = mutableListOf<MutableList<Line>>()
        var prev: Line? = null
        for (line in lines) {
            val p = prev
            val newParagraph = p == null || p.hardBreak || run {
                val bigger = maxOf(p.fontSize, line.fontSize).coerceAtLeast(1f)
                val sizeChange = kotlin.math.abs(p.fontSize - line.fontSize) > bigger * 0.15f
                val gap = line.y - p.y
                sizeChange || p.bold != line.bold || gap < 0 || gap > bigger * 1.75f
            }
            if (newParagraph) paragraphs += mutableListOf(line) else paragraphs.last() += line
            prev = line
        }
        return paragraphs
    }

    /** Number of visible characters stored as text on the page; ~0 means it is a scan. */
    fun countTextCharacters(pageIndex: Int): Int {
        val stripper = PDFTextStripper().apply {
            startPage = pageIndex + 1
            endPage = pageIndex + 1
        }
        return stripper.getText(document).count { !it.isWhitespace() }
    }

    private fun strip(pageIndex: Int): Stripper = Stripper().apply {
        startPage = pageIndex + 1
        endPage = pageIndex + 1
        writeText(document, StringWriter())
    }

    /** Words with positions, for table detection. */
    fun extractWords(pageIndex: Int): List<PositionedWord> = strip(pageIndex).words

    /** Lines with positions and style, for rebuilding a page layout. */
    fun extractLines(pageIndex: Int): List<PositionedLine> = strip(pageIndex).lines.map {
        PositionedLine(it.text, it.x, it.y - it.fontSize, it.width, it.fontSize, it.bold)
    }

    fun extractPage(pageIndex: Int): List<TextBlock> {
        val stripper = strip(pageIndex)
        val paragraphs = groupParagraphs(stripper.lines)
        if (paragraphs.isEmpty()) return emptyList()

        // Body size = the font size covering the most characters.
        val bodySize = paragraphs.flatten()
            .groupBy { (it.fontSize * 2).toInt() / 2f }
            .maxByOrNull { (_, lines) -> lines.sumOf { it.text.length } }?.key ?: 0f

        return paragraphs.map { lines ->
            val text = joinLines(lines.map { it.text })
            val size = lines.map { it.fontSize }.average().toFloat()
            val bold = lines.all { it.bold }
            when {
                bodySize > 0 && lines.size <= 2 && size >= bodySize * 1.6f -> TextBlock.Heading(text, 1)
                bodySize > 0 && lines.size <= 2 && (size >= bodySize * 1.2f || (bold && text.length < 80)) ->
                    TextBlock.Heading(text, 2)
                else -> TextBlock.Paragraph(text, bold)
            }
        }
    }

    companion object {
        /** Joins wrapped lines into one paragraph, re-attaching words hyphenated across lines. */
        fun joinLines(lines: List<String>): String {
            val sb = StringBuilder()
            for (line in lines) {
                if (sb.isEmpty()) { sb.append(line); continue }
                val prevEndsHyphen = sb.length >= 2 && sb.last() == '-' && sb[sb.length - 2].isLetter()
                if (prevEndsHyphen && line.firstOrNull()?.isLowerCase() == true) {
                    sb.setLength(sb.length - 1)
                    sb.append(line)
                } else {
                    sb.append(' ').append(line)
                }
            }
            return sb.toString()
        }
    }
}
