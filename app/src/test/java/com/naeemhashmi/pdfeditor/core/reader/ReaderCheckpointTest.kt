package com.naeemhashmi.pdfeditor.core.reader

import com.naeemhashmi.pdfeditor.core.text.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class ReaderCheckpointTest {
    @get:Rule val folder = TemporaryFolder()
    @Test fun noncontiguousResultsAndCorrectionsSurviveReopening() {
        val directory = folder.newFolder()
        val first = ReaderStore(directory)
        first.save(ExtractedPage(2, listOf(TextBlock.Paragraph("third")), TextSource.AI), 4)
        first.save(ExtractedPage(0, listOf(TextBlock.Paragraph("first")), TextSource.DIGITAL), 4)
        first.saveEdit(2, "corrected")
        val reopened = ReaderStore(directory)
        assertEquals(2, reopened.readyPages())
        assertNull(reopened.page(1))
        assertEquals(listOf(0,2), reopened.document().pages.map { it.index })
        assertEquals("corrected", reopened.document().pages.last().blocks.single().text)
        assertEquals(TextSource.AI, reopened.page(2)!!.source)
        assertFalse(java.io.File(directory,"pages").listFiles()!!.any { it.extension == "tmp" })
    }
}
