package com.naeemhashmi.pdfeditor.ui.document

import com.naeemhashmi.pdfeditor.ui.common.rememberPageChangeSound
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Toc
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.naeemhashmi.pdfeditor.ui.common.MenuIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.naeemhashmi.pdfeditor.ui.common.MenuTextButton as TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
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
        try {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        } catch (_: SecurityException) {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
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
    initialEdit: Boolean = false,
) {
    val context = LocalContext.current
    var content by remember(file) { mutableStateOf<List<DocumentBlock>?>(null) }
    val scope = rememberCoroutineScope()
    var savedSource by remember(file) { mutableStateOf<String?>(null) }
    var source by remember(file) { mutableStateOf<String?>(null) }
    val documentSettings = remember { (context.applicationContext as PdfEditorApp).settings }
    val preferredReading by documentSettings.readingMode.collectAsStateWithLifecycle()
    val editorMode = remember(file) { EditorModeState(documentSettings.editingUnit.value) }
    var showViewModes by remember { mutableStateOf(false) }
    var editing by remember(file) { mutableStateOf(false) }
    var findRequest by remember(file) { mutableIntStateOf(0) }
    var sectionsRequest by remember(file) { mutableIntStateOf(0) }
    var documentFontSize by rememberSaveable(file.uri.toString()) { androidx.compose.runtime.mutableFloatStateOf(18f) }
    var showPrintPreview by remember(file) { mutableStateOf(false) }
    var showCodePreview by remember(file) { mutableStateOf(false) }
    val speech = com.naeemhashmi.pdfeditor.ui.speech.rememberSpeechController(file.uri.toString())
    val speechState by speech.state.collectAsStateWithLifecycle()
    var audioExport by remember { mutableStateOf(false) }
    var requestedSlide by remember(file) { mutableStateOf<Int?>(null) }
    var activeSlide by remember(file) { mutableIntStateOf(0) }
    var showOfficeEditor by remember(file) { mutableStateOf(false) }
    var note by remember { mutableStateOf<com.naeemhashmi.pdfeditor.core.notes.DocumentNote?>(null) }
    note?.let { com.naeemhashmi.pdfeditor.ui.notes.NoteEditorDialog(it,onClose = { note = null }) }
    var more by remember(file) { mutableStateOf(false) }
    var showCopy by remember(file) { mutableStateOf(false) }
    var saving by remember(file) { mutableStateOf(false) }
    val hasChanges = source != savedSource
    val editable = source?.length?.let { it <= 256_000 } == true
    var error by remember(file) { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val savePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(format.mime)) { uri ->
        val snapshot = source
        if (uri == file.uri) {
            message = "Choose a different file to save a copy."
        } else if (uri != null && (snapshot != null || format.isOffice)) {
            saving = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("File is unavailable")
                        if (snapshot != null) writeDocumentSource(output, snapshot, format)
                        else {
                            val input = context.contentResolver.openInputStream(file.uri) ?: throw IOException("File is unavailable")
                            input.use { source -> output.use { target -> source.copyTo(target) } }
                        }
                    }
                    message = "Document copy saved."
                    onOpenAnother(pickedDocument(context,uri))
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
            if (format.isOffice) {
                content = loadOfficeDocument(context, file, format)
                if (initialEdit || documentSettings.openingMode.value == com.naeemhashmi.pdfeditor.core.storage.DocumentOpeningMode.EDIT) showOfficeEditor = true
            }
            else {
                val loaded = withContext(Dispatchers.IO) {
                    val job = currentCoroutineContext()
                    val input = context.contentResolver.openInputStream(file.uri) ?: throw IOException("File is unavailable")
                    input.use { readDocumentSource(it, format) { job.ensureActive() } }
                }
                savedSource = loaded
                source = loaded
                if ((initialEdit || documentSettings.openingMode.value == com.naeemhashmi.pdfeditor.core.storage.DocumentOpeningMode.EDIT) && loaded.length <= 256_000) editing = true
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

    val canSaveCurrent = remember(file) {
        file.uri.scheme == "content" && context.checkUriPermission(file.uri, android.os.Process.myPid(), android.os.Process.myUid(),
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    fun saveCurrentSource() {
        val snapshot = source ?: return
        saving = true
        scope.launch {
            var recovery: String? = null
            try {
                withContext(Dispatchers.IO) {
                    val original = File.createTempFile("source-original-", ".tmp", context.cacheDir)
                    val replacement = File.createTempFile("source-edited-", ".tmp", context.cacheDir)
                    try {
                        val input = context.contentResolver.openInputStream(file.uri) ?: throw IOException()
                        input.use { stream -> original.outputStream().use { stream.copyTo(it) } }
                        writeDocumentSource(replacement.outputStream(), snapshot, format)
                        com.naeemhashmi.pdfeditor.core.document.overwriteWithBackup(original, replacement, backup = {
                            recovery = (context.applicationContext as PdfEditorApp).outputStore.publish(original, "Backups", file.name, file.mime).name
                        }, openOutput = { context.contentResolver.openOutputStream(file.uri, "wt") ?: throw IOException() })
                    } finally { original.delete(); replacement.delete() }
                }
                savedSource = snapshot
                message = "Document saved."
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                message = recovery?.let { "Couldn't finish saving. Original backup: Documents/Pagewell/Backups/$it. Your edits are still here." }
                    ?: "Couldn't save this file. Your edits are still here. Try Save a copy."
            } finally { saving = false }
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

    if (showPrintPreview) OfficePrintPreview(file, format, activeSlide, onClose = { showPrintPreview = false })
    if (showCodePreview) LocalCodePreview(source.orEmpty(), format, onClose = { showCodePreview = false })

    if (showOfficeEditor) OfficeEditorDialog(
        file, format,
        selectedSlide = activeSlide.takeIf { format == DocumentFormat.POWERPOINT },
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

    if (showViewModes) com.naeemhashmi.pdfeditor.ui.common.ActionDialog("Document view", { showViewModes = false }) {
        com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = "Text view", onClick = { editing = false; showViewModes = false })
        com.naeemhashmi.pdfeditor.ui.common.MenuSwitch(label = "Read whole page at once",checked = preferredReading == ReadingMode.FULL_PAGE, onClick = { documentSettings.setReadingMode(if (documentSettings.readingMode.value == ReadingMode.FULL_PAGE) ReadingMode.PARAGRAPHS else ReadingMode.FULL_PAGE) })
        if (format in setOf(DocumentFormat.HTML, DocumentFormat.CSS, DocumentFormat.JAVASCRIPT))
            com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = if (format == DocumentFormat.JAVASCRIPT) "Run JavaScript" else "Web view", onClick = { showCodePreview = true; showViewModes = false })
        com.naeemhashmi.pdfeditor.ui.components.FontStepper(documentFontSize) { documentFontSize = it }
    }

    val speechBlocks = content.orEmpty()
    val speechSlides = remember(speechBlocks,format) { if (format == DocumentFormat.POWERPOINT) speechBlocks.indices.filter { speechBlocks[it].role == DocumentRole.HEADING && speechBlocks[it].text.matches(Regex("Slide [0-9]+ of [0-9]+.*")) }.ifEmpty { listOf(0) } else listOf(0) }
    val currentSpeechText = remember(speechBlocks,activeSlide,format) {
        val selected = activeSlide.coerceIn(0,speechSlides.lastIndex)
        val from = if (format == DocumentFormat.POWERPOINT) speechSlides[selected] else 0
        val end = if (format == DocumentFormat.POWERPOINT) speechSlides.getOrNull(selected+1) ?: speechBlocks.size else speechBlocks.size
        speechBlocks.subList(from.coerceAtMost(speechBlocks.size),end).joinToString("\n\n") { it.text }
    }
    LaunchedEffect(currentSpeechText,activeSlide,editing) {
        if (editing) speech.pause()
        else speech.load("${file.uri}:$activeSlide",currentSpeechText,if (format == DocumentFormat.POWERPOINT && activeSlide < speechSlides.lastIndex) ({ requestedSlide = activeSlide+1;com.naeemhashmi.pdfeditor.core.speech.PageAdvance.MOVED }) else null)
    }
    if (audioExport) com.naeemhashmi.pdfeditor.ui.speech.SpeechExportDialog(file.name,currentSpeechText,
        wholeDocument = { speechBlocks.joinToString("\n\n") { it.text } },wholeReady = content != null,paged = format == DocumentFormat.POWERPOINT,
        options = speechState.options,onClose = { audioExport = false })

    var voiceSettings by remember { mutableStateOf(false) }
    var goToReadingPage by remember { mutableStateOf(false) }
    val audioPages = if (format == DocumentFormat.POWERPOINT) com.naeemhashmi.pdfeditor.ui.speech.SpeechPages(activeSlide,speechSlides.size,"Slide") { requestedSlide = it } else null
    if (voiceSettings) com.naeemhashmi.pdfeditor.ui.speech.SpeechSettingsDialog(speech) { voiceSettings = false }
    if (goToReadingPage && audioPages != null) com.naeemhashmi.pdfeditor.ui.speech.GoToReadingPage(audioPages) { goToReadingPage = false }
    if (more) com.naeemhashmi.pdfeditor.ui.common.ActionDialog("Document options", onClose = { more = false }) {
        if (audioPages != null) com.naeemhashmi.pdfeditor.ui.common.MenuAction("Go to slide",{ more = false;goToReadingPage = true })
        com.naeemhashmi.pdfeditor.ui.common.MenuAction("Voice settings",{ more = false;voiceSettings = true })
        com.naeemhashmi.pdfeditor.ui.common.MenuAction("Playback speed",{ more = false;voiceSettings = true })
        com.naeemhashmi.pdfeditor.ui.common.MenuAction("Export as audio",{ speech.pause();more = false;audioExport = true },enabled = content != null)
        if (!editing) com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = "Edit file", onClick = { more = false; if (format.isOffice) showOfficeEditor = true else editing = true }, enabled = if (format.isOffice) content != null else editable)
        if (editing) com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = "Text view", onClick = { more = false; editing = false })
        if (!editing) com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = "Reading options", onClick = { more = false; showViewModes = true })
        if (format in setOf(DocumentFormat.HTML,DocumentFormat.CSS,DocumentFormat.JAVASCRIPT)) com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = if (format == DocumentFormat.JAVASCRIPT) "Run JavaScript" else "Web view",onClick = { more = false; showCodePreview = true })
        if (format.isOffice) com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = "Print preview", onClick = { more = false; showPrintPreview = true })
        if (content?.any { it.role == DocumentRole.HEADING } == true) com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = "Go to section", onClick = { more = false; sectionsRequest++ })
        com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = "Select and copy text", onClick = { more = false; showCopy = true }, enabled = content != null)
        com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = "Share file", onClick = { more = false; if (hasChanges) message = "Save changes or save and open a copy before sharing this file." else com.naeemhashmi.pdfeditor.ui.common.shareFiles(context, listOf(file.uri), listOf(file.mime)) })
        com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = "Save as", onClick = { more = false; savePicker.launch(file.name) }, enabled = content != null && !saving)
    }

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
        bottomBar = { if (!editing) Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))) { com.naeemhashmi.pdfeditor.ui.speech.SpeechPlayer(speech,pages = audioPages) } },
        actions = {
            if (!editing) IconButton(onClick = { note = com.naeemhashmi.pdfeditor.core.notes.DocumentNote(title = "",body = "",origin = com.naeemhashmi.pdfeditor.core.notes.NoteOrigin(file.name,file.uri.toString(),page = activeSlide.takeIf { format == DocumentFormat.POWERPOINT })) }) { Icon(Icons.Outlined.NoteAdd,"Create note") }
            if (!editing) IconButton(onClick = { if (format.isOffice) showOfficeEditor = true else editing = true },enabled = if (format.isOffice) documentReady else editable) { Icon(Icons.Outlined.Edit,"Edit file") }
            if (editing) IconButton(onClick = { editing = false }) { Icon(Icons.Outlined.Visibility,"Text view") }
            if (editing) EditorModePicker(editorMode)
            if (!editing) IconButton(onClick = { findRequest++ }, enabled = hasReadableText) { Icon(Icons.Outlined.Search, "Find in text") }
            if (editing) IconButton(onClick = ::saveCurrentSource, enabled = canSaveCurrent && !saving && hasChanges) { Icon(Icons.Outlined.Save, "Save document") }
            IconButton(onClick = { more = true }) { Icon(Icons.Outlined.MoreVert, "Document options") }
        },
    ) { padding ->
        val blocks = content
        val failure = error
        val modifier = Modifier.fillMaxSize().padding(padding)
        when {
            editing -> AccessibleSourceEditor(
                value = source.orEmpty(),
                mode = editorMode, showModePicker = false,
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
            }
            blocks == null -> Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                com.naeemhashmi.pdfeditor.ui.components.LoadingState("Opening ${format.label} document…")
            }
            blocks.isEmpty() -> Text("This document has no readable text.", modifier.padding(16.dp))
            else -> DocumentContent(blocks, modifier, onLinkError = { message = "Couldn't open this link." }, showControls = false, findRequest = findRequest, sectionsRequest = sectionsRequest, fontSize = documentFontSize, format = format, documentKey = file.uri.toString(), showPageNavigation = false, slideRequest = requestedSlide,onSlideChanged = { activeSlide = it })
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
    format: DocumentFormat = DocumentFormat.TEXT,
    onSlideChanged: (Int) -> Unit = {},
    documentKey: String? = null,
    showPageNavigation: Boolean = true,
    slideRequest: Int? = null,
    fontSize: Float = 18f,
) {
    val bodyStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = fontSize.sp,lineHeight = (fontSize * 1.5f).sp)
    if (blocks.isEmpty()) {
        Text("No readable text", modifier)
        return
    }
    val context = LocalContext.current
    val settings = remember(context) { (context.applicationContext as PdfEditorApp).settings }
    val mode by settings.readingMode.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    val positions = remember { com.naeemhashmi.pdfeditor.core.storage.ReadingPositions(context) }
    var locationRestored by remember(documentKey,mode) { mutableStateOf(false) }
    val slideStarts = remember(blocks, format) {
        if (format == DocumentFormat.POWERPOINT) blocks.indices.filter {
            blocks[it].role == DocumentRole.HEADING && blocks[it].text.matches(Regex("Slide [0-9]+ of [0-9]+.*"))
        }.ifEmpty { listOf(0) } else listOf(0)
    }
    val slides = rememberPagerState { slideStarts.size }
    LaunchedEffect(slideRequest) { slideRequest?.takeIf { it in slideStarts.indices }?.let { slides.animateScrollToPage(it) } }
    LaunchedEffect(documentKey,mode,blocks.size) {
        if (!locationRestored && documentKey != null) {
            val saved = positions.read("document:$documentKey:${mode.name}")
            if (format == DocumentFormat.POWERPOINT) slides.scrollToPage(saved.index.coerceIn(0,slideStarts.lastIndex))
            else list.scrollToItem(saved.index.coerceIn(0,if (mode == ReadingMode.FULL_PAGE && blocks.none { it.cell != null } && blocks.sumOf { it.text.length.toLong() } <= 64_000L) 0 else (blocks.indices.count { val c = blocks[it].cell;c == null || c.row == 0 && c.column == 0 }-1).coerceAtLeast(0)),saved.offset)
            locationRestored = true
        }
    }
    LaunchedEffect(locationRestored,documentKey,mode) {
        if (locationRestored && documentKey != null) snapshotFlow { if (format == DocumentFormat.POWERPOINT) com.naeemhashmi.pdfeditor.core.storage.ReadingLocation(slides.settledPage) else com.naeemhashmi.pdfeditor.core.storage.ReadingLocation(list.firstVisibleItemIndex,list.firstVisibleItemScrollOffset) }
            .distinctUntilChanged().collect { positions.save("document:$documentKey:${mode.name}",it.index,it.offset) }
    }
    val announce = rememberAnnouncer()
    val playPageSound = rememberPageChangeSound()
    val scope = rememberCoroutineScope()
    LaunchedEffect(slides, format) {
        var previous = slides.currentPage
        if (format == DocumentFormat.POWERPOINT) snapshotFlow { slides.settledPage }.distinctUntilChanged().collect {
            onSlideChanged(it)
            if (it != previous) playPageSound()
            previous = it
            announce("Slide ${it + 1} of ${slideStarts.size}")
        }
    }
    val tables = remember(blocks) { blocks.filter { it.cell != null }.groupBy { it.cell!!.table } }
    val visibleIndices = remember(blocks,tables) { blocks.indices.filter { index ->
        val block = blocks[index]
        (block.text.isNotBlank() || block.cell != null) && (block.cell == null || tables[block.cell.table].orEmpty().firstOrNull() === block)
    } }
    fun jumpToBlock(index: Int) {
        if (format == DocumentFormat.POWERPOINT) {
            val slide = slideStarts.indexOfLast { it <= index }.coerceAtLeast(0)
            scope.launch { slides.animateScrollToPage(slide) }
        } else {
            val cell = blocks.getOrNull(index)?.cell
            val target = if (cell == null) index else blocks.indexOfFirst { it.cell?.table == cell.table }.coerceAtLeast(0)
            list.requestScrollToItem(if (mode == ReadingMode.FULL_PAGE) 0 else visibleIndices.indexOf(target).coerceAtLeast(0))
        }
    }
    val wholeText = remember(blocks, mode) {
        if (mode == ReadingMode.FULL_PAGE && blocks.none { it.cell != null } && blocks.sumOf { it.text.length.toLong() } <= 64_000L)
            blocks.joinToString("\n\n") { it.text } else null
    }
    val headings = remember(blocks) { blocks.withIndex().filter { it.value.role == DocumentRole.HEADING } }
    var showSections by remember { mutableStateOf(false) }
    var showFind by remember { mutableStateOf(false) }
    LaunchedEffect(findRequest) { if (findRequest > 0) showFind = true }
    LaunchedEffect(sectionsRequest) { if (sectionsRequest > 0) showSections = true }
    val links = LocalUriHandler.current

    Column(modifier.padding(horizontal = 16.dp)) {
        if (showControls) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (headings.size > 1) {
                TextButton(onClick = { showSections = true }) { Text("Go to section") }
            }
            IconButton(onClick = { showFind = true }) { Icon(Icons.Outlined.Search, "Find in text") }
        }
        if (mode == ReadingMode.FULL_PAGE && wholeText == null && blocks.none { it.cell != null } && format != DocumentFormat.POWERPOINT) {
            Text("Large document: reading by paragraph.", style = MaterialTheme.typography.bodySmall)
        }
        if (format == DocumentFormat.POWERPOINT) {
            HorizontalPager(slides, Modifier.weight(1f).fillMaxWidth()) { slide ->
                val end = slideStarts.getOrNull(slide + 1) ?: blocks.size
                DocumentContent(blocks.subList(slideStarts[slide], end), Modifier.fillMaxSize(), onLinkError, showControls = false,fontSize = fontSize)
            }
            if (showPageNavigation) ReaderPageNavigation(slides.currentPage, slideStarts.size, insets = WindowInsets(0), pageLabel = "Slide") { target ->
                scope.launch { slides.animateScrollToPage(target) }
            }
        } else LazyColumn(
            state = list,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
        ) {
            if (wholeText != null) {
                item { Text(wholeText, style = bodyStyle) }
            } else items(visibleIndices,key = { it }) { index ->
                val block = blocks[index]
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
                    DocumentRole.BODY -> {
                        val cell = block.cell
                        if (cell == null) Text(block.text, style = bodyStyle)
                        else AccessibleDocumentTable(tables[cell.table].orEmpty(),fontSize)

                    }
                }
            }
        }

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
                        com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = block.text, onClick = {
                            showSections = false
                            jumpToBlock(position)
                        })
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
