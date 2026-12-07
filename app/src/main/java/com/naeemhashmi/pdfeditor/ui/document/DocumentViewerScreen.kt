package com.naeemhashmi.pdfeditor.ui.document

import android.view.SoundEffectConstants
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.core.storage.ReadingMode
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naeemhashmi.pdfeditor.core.document.readingPages
import com.naeemhashmi.pdfeditor.ui.reader.ReaderPageNavigation
import com.naeemhashmi.pdfeditor.ui.components.rememberAnnouncer
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Toc
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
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
import com.naeemhashmi.pdfeditor.core.document.writeDocumentSource
import com.naeemhashmi.pdfeditor.core.document.readDocumentSource
import com.naeemhashmi.pdfeditor.core.document.parseDocumentSource
import com.naeemhashmi.pdfeditor.ui.common.CopyDocumentDialog
import com.naeemhashmi.pdfeditor.ui.common.FindTextDialog
import com.naeemhashmi.pdfeditor.ui.common.findTextMatches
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
    val scope = rememberCoroutineScope()
    var savedSource by remember(file) { mutableStateOf<String?>(null) }
    var source by remember(file) { mutableStateOf<String?>(null) }
    var editing by remember(file) { mutableStateOf(false) }
    var findRequest by remember(file) { mutableIntStateOf(0) }
    var sectionsRequest by remember(file) { mutableIntStateOf(0) }
    var showCodePreview by remember(file) { mutableStateOf(false) }
    var showOfficeEditor by remember(file) { mutableStateOf(false) }
    var showCopy by remember(file) { mutableStateOf(false) }
    var askOpen by remember(file) { mutableStateOf(false) }
    var saving by remember(file) { mutableStateOf(false) }
    val hasChanges = source != savedSource
    val editable = source?.length?.let { it <= 256_000 } == true
    var error by remember(file) { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { onOpenAnother(pickedDocument(context, it)) }
    }

    val savePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(format.mime)) { uri ->
        val snapshot = source
        if (uri != null && snapshot != null) {
            saving = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("File is unavailable")
                        writeDocumentSource(output, snapshot, format)
                    }
                    savedSource = snapshot
                    message = "Document copy saved."
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    message = "Couldn't save this document. Choose a different location and try again."
                } finally {
                    saving = false
                }
            }
        }
    }

    LaunchedEffect(file, format) {
        try {
            if (format.isOffice) content = loadOfficeDocument(context, file, format)
            else {
                val loaded = withContext(Dispatchers.IO) {
                    val job = currentCoroutineContext()
                    val input = context.contentResolver.openInputStream(file.uri) ?: throw IOException("File is unavailable")
                    input.use { readDocumentSource(it, format) { job.ensureActive() } }
                }
                savedSource = loaded
                source = loaded
            }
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

    // Keep preview work cancellable and off the UI thread when switching out of the editor.
    LaunchedEffect(source, editing) {
        val snapshot = source ?: return@LaunchedEffect
        if (editing) return@LaunchedEffect
        content = null
        error = null
        try {
            content = withContext(Dispatchers.Default) {
                val job = currentCoroutineContext()
                parseDocumentSource(snapshot, format) { job.ensureActive() }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: DocumentLimitException) {
            error = failure.message
        } catch (_: Exception) {
            error = "Couldn't prepare the preview."
        }
    }

    if (showCodePreview) LocalCodePreview(source.orEmpty(), format, onClose = { showCodePreview = false })

    if (showOfficeEditor) OfficeEditorDialog(
        file, format,
        onClose = { showOfficeEditor = false },
        onSaved = { saved ->
            showOfficeEditor = false
            onOpenAnother(saved)
        },
    )

    if (showCopy) {
        val snapshot = source
        val blocks = content.orEmpty()
        CopyDocumentDialog(
            loadText = {
                withContext(Dispatchers.Default) {
                    if (editing || format == DocumentFormat.TEXT || format == DocumentFormat.JSON ||
                        format == DocumentFormat.CSS || format == DocumentFormat.JAVASCRIPT
                    ) snapshot.orEmpty() else blocks.joinToString("\n\n") { it.text }
                }
            },
            onClose = { showCopy = false },
        )
    }

    if (askOpen) AlertDialog(
        onDismissRequest = { askOpen = false },
        title = { Text("Open another document?") },
        text = { Text("Save a copy first if you want to keep your edits.") },
        confirmButton = { TextButton(onClick = { askOpen = false; picker.launch(arrayOf("*/*")) }) { Text("Open another") } },
        dismissButton = { TextButton(onClick = { askOpen = false }) { Text("Keep editing") } },
    )

    // Read loading state in the screen scope so header and body update together.
    val loadedBlocks = content
    val documentReady = loadedBlocks != null
    val hasReadableText = !loadedBlocks.isNullOrEmpty()
    val hasSections = loadedBlocks?.count { it.role == DocumentRole.HEADING }?.let { it > 1 } == true
    ToolScaffold(
        title = file.name,
        onBack = onBack,
        message = message,
        onMessageShown = { message = null },
        confirmDiscard = hasChanges,
        actions = {
            if (editing && format in setOf(DocumentFormat.HTML, DocumentFormat.JAVASCRIPT, DocumentFormat.CSS)) {
                IconButton(onClick = { showCodePreview = true }) { Icon(Icons.Outlined.PlayArrow, "Run code") }
            }
            if (format.isOffice) IconButton(onClick = { showOfficeEditor = true }, enabled = documentReady) {
                Icon(Icons.Outlined.Edit, "Edit document text")
            }
            if (!editing) {
                IconButton(onClick = { findRequest++ }, enabled = hasReadableText) { Icon(Icons.Outlined.Search, "Find in text") }
                if (hasSections) {
                    IconButton(onClick = { sectionsRequest++ }) { Icon(Icons.Outlined.Toc, "Go to section") }
                }
            }
            IconButton(
                onClick = { showCopy = true },
                enabled = if (editing) !source.isNullOrEmpty() else hasReadableText,
            ) {
                Icon(Icons.Outlined.ContentCopy, "Select and copy text")
            }
            if (editing) IconButton(onClick = { savePicker.launch(file.name) }, enabled = !saving) {
                Icon(Icons.Outlined.Save, "Save a copy")
            }
            IconButton(onClick = {
                if (hasChanges) askOpen = true else picker.launch(arrayOf("*/*"))
            }, enabled = !saving) {
                Icon(Icons.Outlined.FolderOpen, "Open another document")
            }
        },
        bottomBar = {
            if (editable) {
                SingleChoiceSegmentedButtonRow(
                    Modifier.fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    SegmentedButton(!editing, { editing = false }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Preview") }
                    SegmentedButton(editing, { editing = true }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Edit source") }
                }
            }
        },
    ) { padding ->
        val blocks = content
        val failure = error
        val modifier = Modifier.fillMaxSize().padding(padding)
        when {
            editing -> OutlinedTextField(
                value = source.orEmpty(),
                onValueChange = {
                    if (it.length <= 256_000) source = it
                    else message = "The source editor supports up to 256,000 characters."
                },
                modifier = modifier.padding(16.dp),
                label = { Text("${format.label} source") },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
            )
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
            else -> DocumentContent(blocks, modifier, onLinkError = { message = "Couldn't open this link." }, showControls = false, findRequest = findRequest, sectionsRequest = sectionsRequest)
        }
    }
}

@Composable
internal fun DocumentContent(
    blocks: List<DocumentBlock>,
    modifier: Modifier = Modifier,
    onLinkError: () -> Unit = {},
    showControls: Boolean = true,
    findRequest: Int = 0,
    sectionsRequest: Int = 0,
) {
    if (blocks.isEmpty()) {
        Text("No readable text", modifier)
        return
    }
    val context = LocalContext.current
    val settings = remember(context) { (context.applicationContext as PdfEditorApp).settings }
    val mode by settings.readingMode.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    LaunchedEffect(mode) { list.requestScrollToItem(0) }
    val pages = remember(blocks) { readingPages(blocks) }
    var pageIndex by remember(blocks) { mutableIntStateOf(0) }
    val page = pages[pageIndex]
    val pageBlocks = blocks.subList(page.start, page.end)
    val announce = rememberAnnouncer()
    val view = LocalView.current
    fun navigate(target: Int) {
        val next = target.coerceIn(0, pages.lastIndex)
        if (next != pageIndex) {
            view.playSoundEffect(if (next > pageIndex) SoundEffectConstants.NAVIGATION_RIGHT else SoundEffectConstants.NAVIGATION_LEFT)
            pageIndex = next
            list.requestScrollToItem(0)
            announce("Reading page ${next + 1} of ${pages.size}")
        }
    }
    fun jumpToBlock(index: Int) {
        val target = pages.indexOfFirst { index in it.start until it.end }.coerceAtLeast(0)
        navigate(target)
        list.requestScrollToItem(if (mode == ReadingMode.FULL_PAGE) 0 else index - pages[target].start)
    }
    val headings = remember(blocks) { blocks.withIndex().filter { it.value.role == DocumentRole.HEADING } }
    var showSections by remember { mutableStateOf(false) }
    var showFind by remember { mutableStateOf(false) }
    LaunchedEffect(findRequest) { if (findRequest > 0) showFind = true }
    LaunchedEffect(sectionsRequest) { if (sectionsRequest > 0) showSections = true }
    val links = LocalUriHandler.current

    Column(modifier.padding(horizontal = 16.dp).pointerInput(pageIndex, pages.size) {
        var distance = 0f
        detectHorizontalDragGestures(
            onDragStart = { distance = 0f },
            onHorizontalDrag = { change, amount -> distance += amount; change.consume() },
            onDragEnd = {
                if (distance < -64.dp.toPx()) navigate(pageIndex + 1)
                if (distance > 64.dp.toPx()) navigate(pageIndex - 1)
            },
        )
    }) {
        if (showControls) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (headings.size > 1) {
                TextButton(onClick = { showSections = true }) { Text("Go to section") }
            }
            IconButton(onClick = { showFind = true }) { Icon(Icons.Outlined.Search, "Find in text") }
        }
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
        ) {
            if (mode == ReadingMode.FULL_PAGE) {
                item { Text(pageBlocks.joinToString("\n\n") { it.text }, style = MaterialTheme.typography.bodyLarge) }
            } else itemsIndexed(pageBlocks, key = { index, _ -> page.start + index }) { _, block ->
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
        ReaderPageNavigation(
            pageIndex, pages.size, insets = WindowInsets(0), mode = mode,
            onToggle = {
                settings.setReadingMode(if (mode == ReadingMode.FULL_PAGE) ReadingMode.PARAGRAPHS else ReadingMode.FULL_PAGE)
            },
            pageLabel = "Reading page", onPage = ::navigate,
        )
    }

    if (showFind) FindTextDialog(
        onClose = { showFind = false },
        search = { query ->
            withContext(Dispatchers.Default) {
                val job = currentCoroutineContext()
                findTextMatches(blocks.asSequence().mapIndexed { index, block -> index to block.text }, query) { job.ensureActive() }
            }
        },
        onPick = { index ->
            showFind = false
            jumpToBlock(index)
        },
    )

    if (showSections) {
        com.naeemhashmi.pdfeditor.ui.common.ActionDialog("Go to section", onClose = { showSections = false }) {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    itemsIndexed(headings) { _, (position, block) ->
                        TextButton(onClick = {
                            showSections = false
                            jumpToBlock(position)
                        }) { Text(block.text) }
                    }
                }
        }
    }
}

private suspend fun loadOfficeDocument(context: Context, file: DocumentFile, format: DocumentFormat): List<DocumentBlock> =
    withContext(Dispatchers.IO) {
        val job = currentCoroutineContext()
        val input = context.contentResolver.openInputStream(file.uri) ?: throw IOException("File is unavailable")
        input.use { source ->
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
