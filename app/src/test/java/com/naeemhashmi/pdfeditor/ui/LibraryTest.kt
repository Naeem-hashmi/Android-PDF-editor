package com.naeemhashmi.pdfeditor.ui

import com.naeemhashmi.pdfeditor.BuildConfig
import com.naeemhashmi.pdfeditor.core.reader.ReaderStore
import com.naeemhashmi.pdfeditor.core.text.ExtractedPage
import com.naeemhashmi.pdfeditor.core.text.TextBlock
import com.naeemhashmi.pdfeditor.core.text.TextSource
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LibraryTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun debugUsesOnlyTestBackend() {
        if (BuildConfig.DEBUG)
            assertEquals("https://refkyejnsecuyjvmrhhr.supabase.co", BuildConfig.LIBRARY_URL)
        else assertEquals("https://jhwsacoscixyydljyzno.supabase.co", BuildConfig.LIBRARY_URL)
        assertTrue(BuildConfig.LIBRARY_KEY.startsWith("sb_publishable_"))
    }

    @Test
    fun libraryIsMiddleDestinationAndScannerIsInTools() {
        assertEquals(
            listOf(Routes.TOOLS, Routes.FILES, Routes.LIBRARY, Routes.TASKS, Routes.NOTES),
            Routes.tabs.toList(),
        )
        assertEquals(1, discoverableTools.count { it == Tool.SCAN })
    }

    @Test
    fun missingPagesAndAllBlankBooksCannotBePublished() {
        val store = ReaderStore(temp.newFolder())
        store.save(ExtractedPage(1, emptyList(), TextSource.OCR), 2)
        assertTrue(runCatching { store.publishablePages() }.isFailure)
        store.save(ExtractedPage(0, emptyList(), TextSource.OCR), 2)
        assertTrue(runCatching { store.publishablePages() }.isFailure)
    }

    @Test
    fun correctionsOverrideOriginalWithoutDroppingBlankPages() {
        val store = ReaderStore(temp.newFolder())
        store.save(ExtractedPage(0, listOf(TextBlock.Paragraph("original")), TextSource.OCR), 2)
        store.save(ExtractedPage(1, emptyList(), TextSource.OCR), 2)
        store.saveEdit(0, "تصحیح")
        assertEquals(listOf("تصحیح", ""), store.publishablePages())
        assertEquals("original", store.page(0)?.text)
    }

    @Test
    fun downloadDigestUsesLowercaseHex() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            "abc".sha256(),
        )
    }
}
