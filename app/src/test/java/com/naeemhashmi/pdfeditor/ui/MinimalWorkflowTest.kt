package com.naeemhashmi.pdfeditor.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.core.storage.*
import com.naeemhashmi.pdfeditor.core.tasks.*
import com.naeemhashmi.pdfeditor.core.text.CopyUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MinimalWorkflowTest {
    @Test fun readingAndEditingDefaultsSurviveReopeningSettings() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = AppSettings(context)
        settings.setOpeningMode(DocumentOpeningMode.EDIT)
        settings.setEditingUnit(CopyUnit.LINE)
        settings.setReadingMode(ReadingMode.FULL_PAGE)
        val restored = AppSettings(context)
        assertEquals(DocumentOpeningMode.EDIT,restored.openingMode.value)
        assertEquals(CopyUnit.LINE,restored.editingUnit.value)
        assertEquals(ReadingMode.FULL_PAGE,restored.readingMode.value)
        restored.setEditingUnit(null)
        assertNull(AppSettings(context).editingUnit.value)
    }
    @Test fun ocrHasOneDiscoverableToolAndEveryRecognitionTaskOpensItsReader() {
        assertFalse(discoverableTools.contains(Tool.OCR_PDF))
        assertTrue(discoverableTools.contains(Tool.PDF_TO_TEXT))
        val spec = ExtractTextSpec("PDF_TO_TEXT","Recognize","input.pdf","AUTO","ENGLISH","READER","input")
        TaskStatus.entries.forEach { status -> assertEquals(TaskOpenMode.READER,taskOpenMode(TaskRecord("t",spec,status))) }
        assertEquals(TaskOpenMode.DETAILS,taskOpenMode(null))
    }
}
