package com.naeemhashmi.pdfeditor.core.pdf

/**
 * Parses user-entered page ranges such as "1-3, 5, 8-10" (1-based, as people write them)
 * into 0-based groups. "5-" means "page 5 to the end".
 */
object PageRanges {

    class InvalidRangeException(message: String) : IllegalArgumentException(message)

    fun parse(text: String, pageCount: Int): List<IntRange> {
        val parts = text.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) throw InvalidRangeException("Enter at least one page or range, for example 1-3, 5")
        return parts.map { part -> parsePart(part, pageCount) }
    }

    /** Flattened, de-duplicated, ordered 0-based page indexes. */
    fun parsePages(text: String, pageCount: Int): List<Int> =
        parse(text, pageCount).flatMap { it.toList() }.distinct().sorted()

    private fun parsePart(part: String, pageCount: Int): IntRange {
        val dash = part.replace('–', '-').replace('—', '-')
        val pieces = dash.split('-').map { it.trim() }
        val (start, end) = when (pieces.size) {
            1 -> pieces[0].toPage(part).let { it to it }
            2 -> pieces[0].ifEmpty { "1" }.toPage(part) to
                (if (pieces[1].isEmpty()) pageCount else pieces[1].toPage(part))
            else -> throw InvalidRangeException("\"$part\" is not a valid range")
        }
        if (start < 1 || end > pageCount) {
            throw InvalidRangeException("\"$part\" is outside this document, which has $pageCount pages")
        }
        if (start > end) throw InvalidRangeException("\"$part\" goes backwards; write the smaller page first")
        return (start - 1)..(end - 1)
    }

    private fun String.toPage(part: String): Int =
        toIntOrNull() ?: throw InvalidRangeException("\"$part\" is not a page number")

    /** Splits into consecutive chunks of [size] pages. */
    fun everyN(pageCount: Int, size: Int): List<IntRange> {
        require(size >= 1)
        return (0 until pageCount step size).map { it..minOf(it + size - 1, pageCount - 1) }
    }

    /** Formats 0-based indexes back into a compact human string, e.g. "1-3, 5". */
    fun format(indexes: Collection<Int>): String {
        val sorted = indexes.distinct().sorted()
        if (sorted.isEmpty()) return ""
        val out = mutableListOf<String>()
        var start = sorted[0]
        var prev = start
        for (i in sorted.drop(1) + Int.MIN_VALUE) {
            if (i == prev + 1) { prev = i; continue }
            out += if (start == prev) "${start + 1}" else "${start + 1}-${prev + 1}"
            start = i
            prev = i
        }
        return out.joinToString(", ")
    }
}
