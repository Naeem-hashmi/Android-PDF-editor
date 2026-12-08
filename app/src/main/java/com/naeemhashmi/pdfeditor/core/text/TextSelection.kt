package com.naeemhashmi.pdfeditor.core.text

import android.icu.text.BreakIterator
import java.util.Locale

internal enum class CopyUnit(val label: String, private val separator: String) {
    CHARACTER("Characters", ""),
    WORD("Words", " "),
    LINE("Lines", "\n"),
    PARAGRAPH("Paragraphs", "\n\n");

    fun joiner(): String = separator
}

/** Keeps offsets in a primitive array so checkboxes for long documents can be rendered lazily. */
internal class TextSegments(private val source: String, private val unit: CopyUnit, private val offsets: IntArray, val size: Int) {
    fun part(index: Int): String = source.substring(offsets[index * 2], offsets[index * 2 + 1])

    /** Replaces one unit without changing punctuation, whitespace or the rest of the source. */
    fun replace(index: Int, replacement: String): String {
        require(index in 0 until size)
        return source.replaceRange(offsets[index * 2], offsets[index * 2 + 1], replacement)
    }

    fun matchingIndices(query: String, checkCancelled: () -> Unit = {}): IntArray {
        val matches = IntArray(size)
        var count = 0
        for (index in 0 until size) {
            if (index % 512 == 0) checkCancelled()
            if (query.isBlank() || part(index).contains(query, ignoreCase = true)) matches[count++] = index
        }
        return matches.copyOf(count)
    }

    fun copy(selected: Set<Int>): String {
        if (selected.isEmpty()) return source
        return buildString {
            var previous = -1
            selected.sorted().forEach { index ->
                val start = offsets[index * 2]
                val end = offsets[index * 2 + 1]
                if (previous >= 0) {
                    if (index == previous + 1) append(source, offsets[previous * 2 + 1], start)
                    else append(unit.joiner())
                }
                append(source, start, end)
                previous = index
            }
        }
    }
}

internal fun segmentText(source: String, unit: CopyUnit, checkCancelled: () -> Unit = {}): TextSegments {
    var offsets = IntArray(128)
    var used = 0
    fun add(start: Int, end: Int) {
        if (start == end) return
        if (used % 2048 == 0) checkCancelled()
        if (used == offsets.size) offsets = offsets.copyOf(offsets.size * 2)
        offsets[used++] = start
        offsets[used++] = end
    }
    when (unit) {
        CopyUnit.CHARACTER, CopyUnit.WORD -> {
            val iterator = if (unit == CopyUnit.CHARACTER) BreakIterator.getCharacterInstance(Locale.getDefault())
                else BreakIterator.getWordInstance(Locale.getDefault())
            iterator.setText(source)
            var start = iterator.first()
            var end = iterator.next()
            while (end != BreakIterator.DONE) {
                if (unit == CopyUnit.CHARACTER || (start until end).any { !source[it].isWhitespace() }) add(start, end)
                start = end
                end = iterator.next()
            }
        }
        CopyUnit.LINE, CopyUnit.PARAGRAPH -> {
            val breaks = if (unit == CopyUnit.LINE) Regex("\\r\\n|[\\r\\n]")
                else Regex("(?:\\r\\n|[\\r\\n])(?:[^\\S\\r\\n]*(?:\\r\\n|[\\r\\n]))+")
            var start = 0
            for (match in breaks.findAll(source)) {
                if ((start until match.range.first).any { !source[it].isWhitespace() }) add(start, match.range.first)
                start = match.range.last + 1
            }
            if ((start until source.length).any { !source[it].isWhitespace() }) add(start, source.length)
        }
    }
    return TextSegments(source, unit, offsets, used / 2)
}
