package com.naeemhashmi.pdfeditor.core.text

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TextSelectionTest {
    @Test fun allPreservesSourceAndSelectionUsesDocumentOrder() {
        val source = "One\r\n\r\nTwo\r\n\r\nThree"
        val parts = segmentText(source, CopyUnit.PARAGRAPH)
        assertEquals(3, parts.size)
        assertEquals(source, parts.copy(emptySet()))
        assertEquals("One\n\nThree", parts.copy(setOf(2, 0)))
        assertEquals("One\r\n\r\nTwo", parts.copy(setOf(1, 0)))
    }

    @Test fun filteringUsesOriginalIndexesAndKeepsSelectionIndependentOfResults() {
        val parts = segmentText("First\n\nSecond\n\nFIRST again", CopyUnit.PARAGRAPH)
        assertEquals(listOf(0, 2), parts.matchingIndices("first").toList())
        assertEquals(emptyList<Int>(), parts.matchingIndices("absent").toList())
        assertEquals("Second", parts.copy(setOf(1)))
        assertEquals(listOf(0, 1, 2), parts.matchingIndices("").toList())
    }

    @Test fun wordsAndLinesPreserveOriginalSpacingBetweenAdjacentSelections() {
        assertEquals("Hello,  world!", segmentText("Hello,  world!", CopyUnit.WORD).copy(setOf(0, 1, 2, 3)))
        val lines = segmentText("First\r\nSecond\nThird", CopyUnit.LINE)
        assertEquals(3, lines.size)
        assertEquals("First\r\nSecond", lines.copy(setOf(0, 1)))
    }

    @Test fun unitEditsPreserveWhitespaceAndUnicodeOutsideTheEditedRange() {
        val original = "First\r\n\r\n😀 second\r\nEnd"
        assertEquals("Changed\r\n\r\n😀 second\r\nEnd", segmentText(original, CopyUnit.PARAGRAPH).replace(0, "Changed"))
        assertEquals("First\r\n\r\n😀 changed\r\nEnd", segmentText(original, CopyUnit.LINE).replace(1, "😀 changed"))
    }

    @Test fun charactersKeepEmojiAndCombiningMarksTogether() {
        val parts = segmentText("😀e\u0301", CopyUnit.CHARACTER)
        assertEquals(2, parts.size)
        assertEquals("😀", parts.part(0))
        assertEquals("e\u0301", parts.part(1))
        assertEquals("e\u0301", parts.copy(setOf(1)))
    }
}
