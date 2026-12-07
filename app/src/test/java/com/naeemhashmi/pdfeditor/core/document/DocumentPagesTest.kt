package com.naeemhashmi.pdfeditor.core.document

import org.junit.Assert.*
import org.junit.Test

class DocumentPagesTest {
    @Test fun logicalPagesKeepParagraphsWholeAndPreserveEveryBlockInOrder() {
        val blocks = listOf(DocumentBlock("First"), DocumentBlock("Second"), DocumentBlock("Long paragraph"))
        val pages = readingPages(blocks, characterBudget = 10)
        assertEquals(listOf(ReadingPage(0, 1), ReadingPage(1, 2), ReadingPage(2, 3)), pages)
        assertEquals(blocks, pages.flatMap { blocks.subList(it.start, it.end) })
        assertTrue(readingPages(emptyList()).isEmpty())
    }
}
