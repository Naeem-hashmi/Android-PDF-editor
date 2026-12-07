package com.naeemhashmi.pdfeditor.core.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentReaderTest {
    private fun parse(text: String, format: DocumentFormat) =
        readTextDocument(text.byteInputStream(), format)

    @Test fun recognizesEachSupportedFormatAndLeavesLegacyOfficeToOtherApps() {
        val cases = mapOf(
            "file.txt" to DocumentFormat.TEXT,
            "file.json" to DocumentFormat.JSON,
            "file.css" to DocumentFormat.CSS,
            "file.js" to DocumentFormat.JAVASCRIPT,
            "file.markdown" to DocumentFormat.MARKDOWN,
            "file.HTML" to DocumentFormat.HTML,
            "file.docx" to DocumentFormat.WORD,
            "file.pptx" to DocumentFormat.POWERPOINT,
            "file.xlsx" to DocumentFormat.EXCEL,
        )
        for ((name, format) in cases) {
            assertEquals(format, DocumentFormat.detect(name, "application/octet-stream"))
            assertEquals(format, DocumentFormat.detect("Document", format.mime))
        }
        assertNull(DocumentFormat.detect("legacy.doc", "text/plain"))
        assertNull(DocumentFormat.detect("legacy.ppt", "application/vnd.ms-powerpoint"))
        assertNull(DocumentFormat.detect("legacy.xls", "application/vnd.ms-excel"))
    }

    @Test fun savingHtmlWithLegacyCharsetPreservesUnicodeWhenOpenedAgain() {
        val source = """<meta charset="windows-1256"><h1>اردو دستاویز</h1><p>Updated text</p>"""
        val output = java.io.ByteArrayOutputStream()
        writeDocumentSource(output, source, DocumentFormat.HTML)
        val loaded = readDocumentSource(output.toByteArray().inputStream(), DocumentFormat.HTML) {}
        assertEquals(source, loaded)
        assertEquals("اردو دستاویز", parseDocumentSource(loaded, DocumentFormat.HTML).first().text)
    }

    @Test fun sourceEditsProduceUpdatedMarkdownPreview() {
        val source = readDocumentSource("# Original".byteInputStream(), DocumentFormat.MARKDOWN) {}
        val edited = source.replace("Original", "Updated")
        val blocks = parseDocumentSource(edited, DocumentFormat.MARKDOWN)
        assertEquals("Updated", blocks.single().text)
        assertEquals(DocumentRole.HEADING, blocks.single().role)
        assertEquals(DocumentFormat.JAVASCRIPT, DocumentFormat.detect("code", "application/javascript"))
    }

    @Test fun textSupportsUtf16ParagraphsAndBoundsLongFocusTargets() {
        val source = "\uFEFFپہلا پیرا\nاگلی سطر\n\nSecond paragraph"
        val blocks = readTextDocument(source.toByteArray(Charsets.UTF_16LE).inputStream(), DocumentFormat.TEXT)
        assertEquals(listOf("پہلا پیرا\nاگلی سطر", "Second paragraph"), blocks.map { it.text })
        val longLine = "a".repeat(4095) + "😀" + "b".repeat(5000)
        val longBlocks = parse(longLine, DocumentFormat.TEXT)
        assertEquals(longLine, longBlocks.joinToString("") { it.text })
        assertTrue(longBlocks.all { it.text.length <= 4096 && !Character.isHighSurrogate(it.text.last()) })
    }

    @Test fun htmlProvidesHeadingsListsAndSafeLinksWithoutLoadingPageContent() {
        val blocks = parse(
            """<title>Title</title><h1>Introduction</h1><p>A paragraph.</p>
               <ul><li>First item</li></ul><script>hiddenScript()</script>
               <p hidden>Secret</p><img src="https://example.com/p.png" alt="Illustration">
               <a href="https://example.com">Reference</a><a href="javascript:evil()">Unsafe</a>
               <table><tr><td>Value</td></tr></table>""",
            DocumentFormat.HTML,
        )
        assertEquals(DocumentBlock("Introduction", DocumentRole.HEADING), blocks.first())
        assertTrue(blocks.any { it.text == "• First item" })
        assertTrue(blocks.any { it.text == "Illustration" })
        assertEquals(listOf(DocumentBlock("Reference", DocumentRole.LINK, "https://example.com")), blocks.filter { it.link != null })
        assertTrue(blocks.any { it.text == "Column 1: Value" })
        assertFalse(blocks.any { "Secret" in it.text || "hiddenScript" in it.text })
    }

    @Test fun markdownSupportsHeadingsParagraphsLinksAndTables() {
        val blocks = parse(
            "# Chapter\n\nParagraph.\n\n[Reference](https://example.com)\n\n| Name | Value |\n| --- | --- |\n| Apple | 4 |",
            DocumentFormat.MARKDOWN,
        )
        assertEquals(DocumentBlock("Chapter", DocumentRole.HEADING), blocks[0])
        assertEquals("Paragraph.", blocks[1].text)
        assertEquals(DocumentRole.LINK, blocks[2].role)
        assertTrue(blocks.any { it.text == "Column 2: 4" })
    }

    @Test fun loadingChecksCancellationAndRejectsOversizedInput() {
        var checked = false
        assertThrows(DocumentLimitException::class.java) {
            readDocumentBytes("12345".byteInputStream(), 4) { checked = true }
        }
        assertTrue(checked)
    }
}
