package com.naeemhashmi.pdfeditor.core.speech

import java.text.BreakIterator
import java.util.Locale

/** Original sentence boundaries are retained independently of engine-sized transport chunks. */
data class SpeechSentence(val text: String,val start: Int)
internal fun speechSentences(text: String,locale: Locale): List<SpeechSentence> {
    if (text.isBlank()) return emptyList()
    val iterator = BreakIterator.getSentenceInstance(locale).apply { setText(text) }
    val result = mutableListOf<SpeechSentence>()
    var start = iterator.first()
    var end = iterator.next()
    while (end != BreakIterator.DONE) {
        // Urdu sentence punctuation and blank paragraphs also delimit engines whose locale rules omit them.
        val region = text.substring(start,end)
        var position = 0
        val boundaries = Regex("(?<=[۔؟])(?=\\s)|\\n\\s*\\n").findAll(region).map { it.range.last+1 }.toList()+region.length
        for (boundary in boundaries.distinct()) {
            val raw = region.substring(position,boundary)
            val leading = raw.indexOfFirst { !it.isWhitespace() }
            if (leading >= 0) result += SpeechSentence(raw.trim(),start+position+leading)
            position = boundary
        }
        start = end;end = iterator.next()
    }
    return result
}

/** Avoid splitting surrogate pairs and prefer a whitespace boundary below the platform limit. */
internal fun speechChunks(text: String,limit: Int): List<String> {
    require(limit >= 8)
    val result = mutableListOf<String>()
    var start = 0
    while (start < text.length) {
        var end = (start+limit).coerceAtMost(text.length)
        if (end < text.length) {
            if (Character.isLowSurrogate(text[end]) && Character.isHighSurrogate(text[end-1])) end--
            val whitespace = (end-1 downTo start+limit/2).firstOrNull { text[it].isWhitespace() }
            if (whitespace != null) end = whitespace+1
            while (end > start+1 && end < text.length && Character.getType(text[end]) in listOf(Character.NON_SPACING_MARK.toInt(),Character.COMBINING_SPACING_MARK.toInt())) end--
        }
        if (end < text.length && end > start && Character.isLowSurrogate(text[end]) && Character.isHighSurrogate(text[end-1])) end--
        check(end > start)
        result += text.substring(start,end)
        start = end
    }
    return result
}
