package com.naeemhashmi.pdfeditor.ui

import com.naeemhashmi.pdfeditor.core.ai.*
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
class LibraryMetadataTest {
    @Test
    fun publishingAndBlockingAreActionsNotExtraTabs() {
        assertEquals(listOf("Browse", "Downloads"), libraryTabs(false).values.toList())
        assertEquals(listOf("Browse", "Downloads", "My uploads"), libraryTabs(true).values.toList())
    }

    @Test
    fun requireVerbatimCreditAndRejectUnknownKeys() {
        val data =
            JSONObject(
                """{"title":"Garden","author":"A","authorPage":1,"authorQuote":"By A","role":"admin"}"""
            )
        val sample = mapOf(1 to "Garden. By A")
        assertEquals(
            mapOf("title" to "Garden", "author" to "A"),
            parseBookDraft(data.toString(), sample).suggestions,
        )
        assertNull(
            parseBookDraft(data.put("authorPage", 2).toString(), sample).suggestions["author"]
        )
        assertNull(
            parseBookDraft(data.put("authorPage", 1).put("author", "B").toString(), sample)
                .suggestions["author"]
        )
    }

    @Test
    fun urduNamesRequireTheEntireWordInTheSource() {
        val source = mapOf(1 to "مصنف احمد خان")
        val obj =
            JSONObject()
                .put("authorPage", 1)
                .put("authorQuote", "مصنف احمد خان")
                .put("author", "احمد خان")
        assertEquals("احمد خان", parseBookDraft(obj.toString(), source).suggestions["author"])
        obj.put("authorQuote", "مصنف احم").put("author", "احم")
        assertNull(parseBookDraft(obj.toString(), source).suggestions["author"])
    }

    @Test
    fun providerGetsOnlySelectedExcerpts() = runBlocking {
        val pages = List(10) { if (it == 5) "private middle" else "a".repeat(2000) }
        assertEquals(7, bookSample(pages).size)
        assertTrue(bookSample(pages).values.all { it.length == 1600 })
        for (provider in AiProvider.entries) {
            val config =
                AiOcrConfig(provider, if (provider == AiProvider.GEMINI) "models/test" else "test")
            val result =
                suggestBook(
                    config,
                    "fake",
                    pages,
                    AiTransport { _, _, _, body ->
                        assertFalse(body!!.contains("private middle"))
                        val json = JSONObject().put("title", "نمونہ").toString()
                        if (provider == AiProvider.GEMINI)
                            """{"candidates":[{"content":{"parts":[{"text":${JSONObject.quote(json)}}]}}]}"""
                        else """{"choices":[{"message":{"content":${JSONObject.quote(json)}}}]}"""
                    },
                )
            assertEquals("نمونہ", result.suggestions["title"])
        }
    }
}
