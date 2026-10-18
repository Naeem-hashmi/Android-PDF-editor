package com.naeemhashmi.pdfeditor.core

import com.naeemhashmi.pdfeditor.core.pdf.PageRanges
import org.junit.Assert.assertEquals
import org.junit.Test

class PageRangesTest {

    @Test fun parsesRangesAndSinglePages() {
        assertEquals(listOf(0..2, 4..4, 7..9), PageRanges.parse("1-3, 5, 8-10", 10))
    }

    @Test fun openEndedRangeRunsToLastPage() {
        assertEquals(listOf(4..9), PageRanges.parse("5-", 10))
    }

    @Test fun acceptsEnDashAndSemicolons() {
        assertEquals(listOf(0..1, 3..3), PageRanges.parse("1–2; 4", 5))
    }

    @Test fun flattensAndDeduplicates() {
        assertEquals(listOf(0, 1, 2, 4), PageRanges.parsePages("3, 1-2, 2, 5", 5))
    }

    @Test(expected = PageRanges.InvalidRangeException::class)
    fun rejectsPagesOutsideDocument() { PageRanges.parse("1-12", 10) }

    @Test(expected = PageRanges.InvalidRangeException::class)
    fun rejectsBackwardsRange() { PageRanges.parse("5-2", 10) }

    @Test(expected = PageRanges.InvalidRangeException::class)
    fun rejectsText() { PageRanges.parse("abc", 10) }

    @Test fun everyNSplitsWithShortLastChunk() {
        assertEquals(listOf(0..2, 3..5, 6..6), PageRanges.everyN(7, 3))
    }

    @Test fun formatsCompactly() {
        assertEquals("1-3, 5, 8-9", PageRanges.format(listOf(0, 1, 2, 4, 7, 8)))
    }
}
