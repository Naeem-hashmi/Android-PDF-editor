package com.naeemhashmi.pdfeditor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.naeemhashmi.pdfeditor.core.document.DocumentFormat
import com.naeemhashmi.pdfeditor.core.ocr.TesseractOcrEngine
import com.naeemhashmi.pdfeditor.core.render.PdfPageRenderer
import com.naeemhashmi.pdfeditor.ui.document.configureLocalPreview
import com.naeemhashmi.pdfeditor.ui.document.localPreviewHtml
import com.naeemhashmi.pdfeditor.ui.viewer.ViewerScreen
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Real framework/native-library checks on the GitHub emulator matrix; no Robolectric shadows. */
@RunWith(AndroidJUnit4::class)
class NativeDocumentSmokeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun nativePdfRenderingAndSinglePageNavigation() = runBlocking<Unit> {
        val file = File.createTempFile("native-pages-", ".pdf", context.cacheDir)
        try {
            val document = PdfDocument()
            try {
                repeat(2) { index ->
                    val page = document.startPage(PdfDocument.PageInfo.Builder(600, 800, index + 1).create())
                    page.canvas.drawColor(Color.WHITE)
                    page.canvas.drawText("Pagewell page ${index + 1}", 60f, 160f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 48f })
                    document.finishPage(page)
                }
                file.outputStream().use { document.writeTo(it) }
            } finally { document.close() }
            PdfPageRenderer(file).use { renderer ->
                assertEquals(2, renderer.pageCount)
                val bitmap = renderer.renderFit(0, 800)
                try {
                    var ink = 0
                    for (y in 0 until bitmap.height step 4) for (x in 0 until bitmap.width step 4) {
                        if (Color.red(bitmap.getPixel(x, y)) < 100) ink++
                    }
                    assertTrue("Native PDFium must render the page text", ink > 20)
                } finally { bitmap.recycle() }
            }
            compose.setContent { ViewerScreen(Uri.fromFile(file), file.name, {}, { _, _ -> }, { _, _ -> }, { _, _ -> }) }
            compose.waitUntil(20_000) { compose.onAllNodesWithContentDescription("Page view mode").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Next page").assertDoesNotExist()
            compose.onNodeWithContentDescription("Page view mode").performClick()
            compose.onNodeWithText("1 / 2").assertExists()
            compose.onNodeWithContentDescription("Next page").performClick()
            compose.onNodeWithText("2 / 2").assertExists()
            compose.onNodeWithContentDescription("Next page").assertIsNotEnabled()
        } finally { file.delete() }
    }

    @Test fun bundledEnglishOcrRecognizesTextAndUrduModelLoads() = runBlocking<Unit> {
        val bitmap = Bitmap.createBitmap(1600, 500, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 90f; typeface = Typeface.DEFAULT_BOLD }
            canvas.drawText("Accessible documents", 60f, 180f, paint)
            canvas.drawText("Pagewell OCR", 60f, 340f, paint)
            TesseractOcrEngine(context, "eng").use { engine ->
                val text = engine.recognize(bitmap).words.joinToString(" ") { it.text }.lowercase()
                assertTrue(text, text.contains("accessible"))
                assertTrue(text, text.contains("documents"))
            }
            TesseractOcrEngine(context, "urd").use { /* Initialization proves native/model compatibility. */ }
        } finally { bitmap.recycle() }
    }

    @Test fun providerKeyUsesRealAndroidKeystoreAndCanBeRemoved() {
        val vault = com.naeemhashmi.pdfeditor.core.ai.ProviderKeyVault(context)
        val provider = com.naeemhashmi.pdfeditor.core.ai.AiProvider.OPENAI
        try {
            vault.save(provider,"instrumentation-example-key")
            assertEquals("instrumentation-example-key",vault.read(provider))
            val bytes = File(context.noBackupFilesDir,"provider-keys/OPENAI").readBytes()
            assertFalse(bytes.toString(Charsets.UTF_8).contains("instrumentation-example-key"))
        } finally { vault.remove(provider) }
        assertNull(vault.read(provider))
    }

    @Test fun offlineHtmlLoadsInterceptedStylesAndInlineImages() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val complete = CountDownLatch(1)
        val result = AtomicReference<String>()
        lateinit var web: WebView
        instrumentation.runOnMainSync {
            web = WebView(compose.activity)
            configureLocalPreview(web)
            compose.activity.setContentView(web)
            web.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: android.webkit.WebResourceRequest): android.webkit.WebResourceResponse? {
                    if (request.url.path == "/style.css") return android.webkit.WebResourceResponse("text/css","UTF-8",
                        "h1 { color: rgb(12, 34, 56); }".byteInputStream())
                    return null
                }
                override fun onPageFinished(view: WebView, url: String) {
                    view.evaluateJavascript("JSON.stringify([getComputedStyle(document.querySelector('h1')).color,document.querySelector('img').naturalWidth])") {
                        result.set(it); complete.countDown()
                    }
                }
            }
            web.loadDataWithBaseURL("https://pagewell.local/index.html",
                """<html><head><link rel="stylesheet" href="style.css"></head><body><h1>Offline preview</h1><img alt="Inline pixel" src="data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII="></body></html>""",
                "text/html","UTF-8",null)
        }
        try {
            assertTrue("Offline assets did not finish loading",complete.await(30,TimeUnit.SECONDS))
            assertTrue(result.get(),result.get().contains("12, 34, 56"))
            assertTrue(result.get(),result.get().contains(",1]"))
        } finally { instrumentation.runOnMainSync { web.destroy() } }
    }

    @Test fun localWebViewRendersAndExecutesWithoutNetworkOrFileAccess() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val complete = CountDownLatch(1)
        val result = AtomicReference<String>()
        lateinit var web: WebView
        instrumentation.runOnMainSync {
            web = WebView(compose.activity)
            configureLocalPreview(web)
            assertTrue(web.settings.blockNetworkLoads)
            assertFalse(web.settings.allowFileAccess)
            assertFalse(web.settings.allowContentAccess)
            compose.activity.setContentView(web)
            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    view.evaluateJavascript("document.querySelector('h1').textContent") { value -> result.set(value); complete.countDown() }
                }
            }
            web.loadDataWithBaseURL("about:blank", localPreviewHtml("# Native preview", DocumentFormat.MARKDOWN), "text/html", "UTF-8", null)
        }
        try {
            assertTrue("Local WebView did not finish rendering", complete.await(30, TimeUnit.SECONDS))
            assertEquals("\"Native preview\"", result.get())
        } finally { instrumentation.runOnMainSync { web.destroy() } }
    }
}
