package com.naeemhashmi.pdfeditor.core.document

/** Logical reading pages keep paragraph focus targets intact across document formats. */
internal data class ReadingPage(val start: Int, val end: Int)

internal fun readingPages(blocks: List<DocumentBlock>, characterBudget: Int = 8192): List<ReadingPage> {
    require(characterBudget > 0)
    if (blocks.isEmpty()) return emptyList()
    val pages = mutableListOf<ReadingPage>()
    var start = 0
    var size = 0
    blocks.forEachIndexed { index, block ->
        if (index > start && size + block.text.length > characterBudget) {
            pages += ReadingPage(start, index)
            start = index
            size = 0
        }
        size += block.text.length
    }
    pages += ReadingPage(start, blocks.size)
    return pages
}
