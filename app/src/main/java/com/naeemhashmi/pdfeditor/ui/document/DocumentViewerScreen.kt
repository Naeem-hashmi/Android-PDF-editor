package com.naeemhashmi.pdfeditor.ui.document

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.document.DocumentBlock
import com.naeemhashmi.pdfeditor.core.document.DocumentFormat
import com.naeemhashmi.pdfeditor.core.document.DocumentLimitException
import com.naeemhashmi.pdfeditor.core.document.DocumentRole
import com.naeemhashmi.pdfeditor.core.document.readOfficeDocument
import com.naeemhashmi.pdfeditor.core.document.readTextDocument
import com.naeemhashmi.pdfeditor.core.storage.OutputStore
import com.naeemhashmi.pdfeditor.ui.common.openExternally
import com.naeemhashmi.pdfeditor.ui.components.ToolScaffold
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class DocumentFile(val uri: Uri, val name: String, val mime: String)

internal fun pickedDocument(context: Context, uri: Uri): DocumentFile {
    val resolver = context.contentResolver
    try {
        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } catch (_: SecurityException) {
        // Some providers grant access for the lifetime of the current activity only.
    }
    val name = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull() ?: "Document"
    val mime = resolver.getType(uri) ?: OutputStore.guessMime(name)
    return DocumentFile(uri, name, mime)
}

@Composable
internal fun DocumentViewerScreen(
    file: DocumentFile,
    format: DocumentFormat,
    onBack: () -> Unit,
    onOpenAnother: (DocumentFile) -> Unit,
) {
    val context = LocalContext.current
    var content by remember(file) { mutableStateOf<List<DocumentBlock>?>(null) }
    var error by remember(file) { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { onOpenAnother(pickedDocument(context, it)) }
    }

    LaunchedEffect(file, format) {
        try {
            content = loadDocument(context, file, format)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (limit: DocumentLimitException) {
            error = limit.message
        } catch (_: SecurityException) {
            error = "Pagewell no longer has access to this file. Open it again from Files."
        } catch (_: Exception) {
            error = "Pagewell couldn't read this ${format.label} file. It may be damaged or use an unsupported feature."
        }
    }

    ToolScaffold(
        title = file.name,
        onBack = onBack,
        message = message,
        onMessageShown = { message = null },
        actions = {
            IconButton(onClick = { picker.launch(arrayOf("*/*")) }) {
                Icon(Icons.Outlined.FolderOpen, "Open another document")
            }
        },
    ) { padding ->
        val blocks = content
        val failure = error
        val modifier = Modifier.fillMaxSize().padding(padding)
        when {
            failure != null -> Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(failure, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                if (file.uri.scheme == "content") {
                    TextButton(onClick = { openExternally(context, file.uri, file.mime) }) { Text("Open with another app") }
                }
            }
            blocks == null -> Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator()
                Text("Opening ${format.label} document", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            blocks.isEmpty() -> Text("This document has no readable text.", modifier.padding(16.dp))
            else -> DocumentContent(blocks, modifier, onLinkError = { message = "Couldn't open this link." })
        }
    }
}

@Composable
internal fun DocumentContent(blocks: List<DocumentBlock>, modifier: Modifier = Modifier, onLinkError: () -> Unit = {}) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val headings = remember(blocks) { blocks.withIndex().filter { it.value.role == DocumentRole.HEADING } }
    var showSections by remember { mutableStateOf(false) }
    val links = LocalUriHandler.current

    Column(modifier.padding(horizontal = 16.dp)) {
        if (headings.size > 1) {
            TextButton(onClick = { showSections = true }) { Text("Go to section") }
        }
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
        ) {
            itemsIndexed(blocks, key = { index, _ -> index }) { _, block ->
                when (block.role) {
                    DocumentRole.HEADING -> Text(
                        block.text,
                        Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    DocumentRole.LINK -> TextButton(onClick = {
                        val address = block.link
                        if (address != null && runCatching { links.openUri(address) }.isFailure) onLinkError()
                    }) { Text("Link: ${block.text}") }
                    DocumentRole.BODY -> Text(block.text, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }

    if (showSections) {
        AlertDialog(
            onDismissRequest = { showSections = false },
            title = { Text("Go to section") },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    itemsIndexed(headings) { _, (position, block) ->
                        TextButton(onClick = {
                            showSections = false
                            scope.launch { list.scrollToItem(position) }
                        }) { Text(block.text) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSections = false }) { Text("Close") } },
        )
    }
}

private suspend fun loadDocument(context: Context, file: DocumentFile, format: DocumentFormat): List<DocumentBlock> =
    withContext(Dispatchers.IO) {
        val job = currentCoroutineContext()
        val input = context.contentResolver.openInputStream(file.uri) ?: throw IOException("File is unavailable")
        input.use { source ->
            if (!format.isOffice) return@withContext readTextDocument(source, format) { job.ensureActive() }

            val temporary = File.createTempFile("document-", ".office", context.cacheDir)
            try {
                temporary.outputStream().buffered().use { target ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        job.ensureActive()
                        val length = source.read(buffer)
                        if (length < 0) break
                        total += length
                        if (total > 64L * 1024 * 1024) throw DocumentLimitException()
                        target.write(buffer, 0, length)
                    }
                }
                readOfficeDocument(temporary, format) { job.ensureActive() }
            } finally {
                temporary.delete()
            }
        }
    }
