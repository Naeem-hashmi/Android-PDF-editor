package com.naeemhashmi.pdfeditor.core.text

/**
 * Rebuilds tables from word positions: words are grouped into rows by their vertical centre,
 * and column boundaries are the vertical gaps that no word crosses.
 */
object TableDetector {

    fun detect(words: List<PositionedWord>): List<List<String>> {
        val clean = words.filter { it.text.isNotBlank() && it.height > 0f }
        if (clean.isEmpty()) return emptyList()
        val medianHeight = clean.map { it.height }.sorted()[clean.size / 2]

        // Rows: sort by centre, start a new row when the centre jumps by more than half a line.
        val rows = mutableListOf<MutableList<PositionedWord>>()
        var rowCentre = Float.NaN
        for (w in clean.sortedBy { it.y + it.height / 2 }) {
            val centre = w.y + w.height / 2
            if (rows.isEmpty() || centre - rowCentre > medianHeight * 0.55f) {
                rows += mutableListOf(w)
                rowCentre = centre
            } else {
                rows.last() += w
            }
        }

        // Columns: merge the horizontal spans of all words; gaps wider than ~1 character split columns.
        val gap = medianHeight * 0.9f
        val spans = clean.map { it.x to it.x + it.width }.sortedBy { it.first }
        val columns = mutableListOf<Pair<Float, Float>>()
        for ((start, end) in spans) {
            val last = columns.lastOrNull()
            if (last != null && start <= last.second + gap) {
                columns[columns.lastIndex] = last.first to maxOf(last.second, end)
            } else {
                columns += start to end
            }
        }

        return rows.map { row ->
            val cells = Array(columns.size) { StringBuilder() }
            for (w in row.sortedBy { it.x }) {
                val centre = w.x + w.width / 2
                val col = columns.indexOfFirst { centre >= it.first - 1f && centre <= it.second + 1f }.coerceAtLeast(0)
                if (cells[col].isNotEmpty()) cells[col].append(' ')
                cells[col].append(w.text)
            }
            cells.map { it.toString() }
        }.filter { r -> r.any { it.isNotBlank() } }
    }
}
