package com.naeemhashmi.pdfeditor.ui.document

import android.annotation.SuppressLint
import android.webkit.ConsoleMessage
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.naeemhashmi.pdfeditor.core.document.DocumentFormat
import java.io.ByteArrayInputStream
import kotlinx.coroutines.delay
import org.json.JSONObject
import org.json.JSONTokener

/** Runs code only after the user chooses Run. Source previews use the native document reader. */
@SuppressLint("SetJavaScriptEnabled")
internal fun configureLocalPreview(view: WebView) {
    view.settings.apply {
        javaScriptEnabled = true
        allowFileAccess = false
        allowContentAccess = false
        blockNetworkLoads = true
        blockNetworkImage = true
        domStorageEnabled = false
        databaseEnabled = false
        javaScriptCanOpenWindowsAutomatically = false
        setSupportMultipleWindows(false)
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        cacheMode = WebSettings.LOAD_NO_CACHE
        mediaPlaybackRequiresUserGesture = true
    }
}

internal fun javaScriptProgram(source: String): String =
    "(function(){try{return String((0,eval)(${JSONObject.quote(source)}));}catch(e){console.error(String(e));return 'Execution failed';}})()"

@Composable
internal fun LocalCodePreview(source: String, format: DocumentFormat, onClose: () -> Unit) {
    val javascript = format == DocumentFormat.JAVASCRIPT
    var running by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val output = remember { mutableStateListOf<String>() }
    fun log(text: String) {
        if (output.size < 100) output.add(text.take(2000))
    }

    LaunchedEffect(running) {
        if (running) {
            delay(10_000)
            error = "Execution timed out. Close this preview and check the code."
            running = false
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Close code preview") }
                    Text(
                        when (format) {
                            DocumentFormat.JAVASCRIPT -> "Run JavaScript"
                            DocumentFormat.CSS -> "CSS sample preview"
                            DocumentFormat.MARKDOWN -> "Markdown web preview"
                            else -> "HTML web preview"
                        },
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                Text("Local preview", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.labelLarge)
                if (error != null) Text(error.orEmpty(), Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite })
                else {
                    AndroidView(
                        factory = { context ->
                            FrameLayout(context).apply {
                                try {
                                    val preview = WebView(context)
                                    addView(preview, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                                    preview.apply {
                                        configureLocalPreview(this)
                                        if (javascript) importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                                        webChromeClient = object : WebChromeClient() {
                                            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                                                log("${message.messageLevel()}: ${message.message()}")
                                                return true
                                            }
                                            override fun onPermissionRequest(request: PermissionRequest) { request.deny() }
                                        }
                                        webViewClient = object : WebViewClient() {
                                            private var evaluated = false
                                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
                                            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse =
                                                WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))

                                            override fun onPageFinished(view: WebView, url: String) {
                                                if (javascript && !evaluated) {
                                                    evaluated = true
                                                    view.evaluateJavascript(javaScriptProgram(source)) { result ->
                                                        if (error == null) {
                                                            val value = runCatching { JSONTokener(result).nextValue().toString() }.getOrDefault(result)
                                                            log(if (value == "undefined") "Finished" else "Result: $value")
                                                            running = false
                                                        }
                                                    }
                                                } else if (!javascript) running = false
                                            }

                                            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                                                error = "The preview stopped. Close it and check the code."
                                                running = false
                                                return true
                                            }
                                        }
                                        loadDataWithBaseURL(
                                            "about:blank",
                                            localPreviewHtml(source, format),
                                            "text/html", "UTF-8", null,
                                        )
                                    }
                                } catch (_: RuntimeException) {
                                    error = "Couldn't start the preview. Check that Android System WebView is enabled and up to date."
                                    running = false
                                }
                            }
                        },
                        modifier = if (javascript) Modifier.fillMaxWidth().height(1.dp) else Modifier.fillMaxWidth().weight(1f),
                        onReset = null,
                        onRelease = { container ->
                            (container.getChildAt(0) as? WebView)?.let { view -> view.stopLoading(); view.destroy() }
                            container.removeAllViews()
                        },
                    )
                }
                if (running) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (output.isNotEmpty() || javascript) LazyColumn(
                    modifier = if (javascript) Modifier.weight(1f) else Modifier.heightIn(max = 160.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(output.toList()) { line -> Text(line) }
                }
                Text(
                    if (running) "Running" else if (error == null) "Preview ready" else "Preview stopped",
                    Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}

internal fun localPreviewHtml(source: String, format: DocumentFormat): String = when (format) {
    DocumentFormat.JAVASCRIPT -> "<!doctype html><html><body></body></html>"
    DocumentFormat.MARKDOWN -> {
        val extensions = listOf(org.commonmark.ext.gfm.tables.TablesExtension.create())
        val parser = org.commonmark.parser.Parser.builder().extensions(extensions).build()
        org.commonmark.renderer.html.HtmlRenderer.builder().extensions(extensions).escapeHtml(true).build().render(parser.parse(source))
    }
    DocumentFormat.CSS -> """<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1"><style>$source</style></head>
        <body><main><h1>Style preview</h1><h2>Heading</h2><p>This sample paragraph uses your stylesheet.</p>
        <ul><li>First list item</li><li>Second list item</li></ul><button type="button">Sample button</button>
        <label>Sample input <input type="text"></label><table><tr><th>Column</th></tr><tr><td>Cell</td></tr></table></main></body></html>"""
    else -> source
}
