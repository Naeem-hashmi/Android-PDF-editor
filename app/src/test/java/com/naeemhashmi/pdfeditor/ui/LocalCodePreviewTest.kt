package com.naeemhashmi.pdfeditor.ui

import android.content.Context
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.ui.document.configureLocalPreview
import com.naeemhashmi.pdfeditor.ui.document.javaScriptProgram
import com.naeemhashmi.pdfeditor.ui.document.localPreviewHtml
import com.naeemhashmi.pdfeditor.core.document.DocumentFormat
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LocalCodePreviewTest {
    @Test fun runningCodeUsesLocalSettingsWithNoFileOrNetworkAccess() {
        val view = WebView(ApplicationProvider.getApplicationContext<Context>())
        try {
            configureLocalPreview(view)
            assertTrue(view.settings.javaScriptEnabled)
            assertTrue(view.settings.blockNetworkLoads)
            assertFalse(view.settings.allowFileAccess)
            assertFalse(view.settings.allowContentAccess)
            assertFalse(view.settings.domStorageEnabled)
            assertFalse(view.settings.javaScriptCanOpenWindowsAutomatically)
        } finally {
            view.destroy()
        }
    }

    @Test fun cssUsesSampleContentAndHtmlUsesTheCurrentSource() {
        val style = "body { color: white; background: black; }"
        val preview = localPreviewHtml(style, DocumentFormat.CSS)
        assertTrue(preview.contains(style))
        assertTrue(preview.contains("<h1>Style preview</h1>"))
        assertEquals("<h1>Edited</h1>", localPreviewHtml("<h1>Edited</h1>", DocumentFormat.HTML))
    }

    @Test fun markdownWebPreviewRendersHeadingsAndTablesAndEscapesRawHtml() {
        val preview = localPreviewHtml("# Notes\n\n| Item | Status |\n| --- | --- |\n| OCR | Ready |\n\n<script>unsafe()</script>", DocumentFormat.MARKDOWN)
        assertTrue(preview.contains("<h1>Notes</h1>"))
        assertTrue(preview.contains("<table>"))
        assertTrue(preview.contains("<td>Ready</td>"))
        assertFalse(preview.contains("<script>unsafe()"))
    }

    @Test fun programKeepsQuotesAndScriptTagsInsideTheUserSourceString() {
        val source = "console.log(\"quoted\");\n'</script>'"
        val script = javaScriptProgram(source)
        val encoded = script.substringAfter("(0,eval)(").substringBeforeLast("));}catch")
        assertEquals(source, org.json.JSONTokener(encoded).nextValue())
    }
}
