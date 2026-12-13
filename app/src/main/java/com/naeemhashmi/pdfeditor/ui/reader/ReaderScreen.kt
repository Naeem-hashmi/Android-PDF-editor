package com.naeemhashmi.pdfeditor.ui.reader

import androidx.compose.ui.platform.testTag

import com.naeemhashmi.pdfeditor.ui.components.horizontalNavigation

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import com.naeemhashmi.pdfeditor.ui.common.rememberPageChangeSound
import com.naeemhashmi.pdfeditor.ui.components.rememberAnnouncer
import androidx.compose.material3.AlertDialog
import com.naeemhashmi.pdfeditor.ui.common.MenuTextButton as TextButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Subject
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextDecrease
import androidx.compose.material.icons.outlined.TextIncrease
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import com.naeemhashmi.pdfeditor.ui.common.MenuIconButton as IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naeemhashmi.pdfeditor.core.office.DocxWriter
import com.naeemhashmi.pdfeditor.core.office.TextWriter
import com.naeemhashmi.pdfeditor.core.reader.ReaderStore
import com.naeemhashmi.pdfeditor.core.storage.ReadingMode
import com.naeemhashmi.pdfeditor.core.tasks.ExtractTextSpec
import com.naeemhashmi.pdfeditor.core.tasks.Folders
import com.naeemhashmi.pdfeditor.core.tasks.TextFormat
import com.naeemhashmi.pdfeditor.core.text.ExtractedPage
import com.naeemhashmi.pdfeditor.core.text.TextBlock
import com.naeemhashmi.pdfeditor.core.text.TextSource
import com.naeemhashmi.pdfeditor.ui.AppViewModel
import com.naeemhashmi.pdfeditor.ui.common.ActionDialog
import com.naeemhashmi.pdfeditor.ui.common.CopyDocumentDialog
import com.naeemhashmi.pdfeditor.ui.common.FindTextDialog
import com.naeemhashmi.pdfeditor.ui.common.findTextMatches
import com.naeemhashmi.pdfeditor.ui.common.shareText
import com.naeemhashmi.pdfeditor.ui.components.ToolScaffold
import com.naeemhashmi.pdfeditor.ui.toUserMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.naeemhashmi.pdfeditor.ui.LibraryApi
import com.naeemhashmi.pdfeditor.ui.readerBook

/** Page text with uncertain OCR words highlighted. */
private fun annotated(blocks: List<TextBlock>, highlight: Color): AnnotatedString = buildAnnotatedString {
    blocks.forEachIndexed { i, block ->
        if (i > 0) append("\n\n")
        val start = length
        append(block.text)
        when (block) {
            is TextBlock.Heading -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
            is TextBlock.Paragraph -> {
                if (block.bold) addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), start, length)
                for (r in block.uncertain) {
                    if (r.first >= 0 && r.last < block.text.length) {
                        addStyle(SpanStyle(background = highlight, textDecoration = TextDecoration.Underline), start + r.first, start + r.last + 1)
                    }
                }
            }
        }
    }
}

/**
 * Reads the text of a PDF page by page while the rest is still being extracted in the
 * background. Each page can be corrected, copied or shared; the whole text can be saved.
 */
@Composable
fun ReaderScreen(app: AppViewModel, taskId: String, initialPage: Int = -1, onBack: () -> Unit) {
    val speech = com.naeemhashmi.pdfeditor.ui.speech.rememberSpeechController(taskId)
    val speechState by speech.state.collectAsStateWithLifecycle()
    var audioExport by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val view = LocalView.current
    val announce = rememberAnnouncer()
    val playPageSound = rememberPageChangeSound()
    val scope = rememberCoroutineScope()
    val tasks by app.taskList.collectAsStateWithLifecycle()
    val readingMode by app.settings.readingMode.collectAsStateWithLifecycle()
    val task = tasks.firstOrNull { it.id == taskId }
    var note by remember { mutableStateOf<com.naeemhashmi.pdfeditor.core.notes.DocumentNote?>(null) }
    note?.let { com.naeemhashmi.pdfeditor.ui.notes.NoteEditorDialog(it,onClose = { note = null }) }
    val store = remember(taskId) { ReaderStore(app.tasks.repo.dir(taskId)) }
    val book = remember(taskId) { readerBook(app.tasks.repo.dir(taskId)) }
    val title = book?.meta?.getString("title") ?: task?.spec?.title ?: "Read text"
    var ready by remember { mutableIntStateOf(store.readyPages()) }
    var total by remember { mutableIntStateOf(store.totalPages) }
    val readingPositions = remember { com.naeemhashmi.pdfeditor.core.storage.ReadingPositions(context) }
    var index by rememberSaveable(taskId) { mutableIntStateOf((if (initialPage >= 0) initialPage else readingPositions.read("ocr:$taskId").index).let { if (book == null) it else it.coerceIn(0,book.count-1) }) }
    LaunchedEffect(index,total) { if (total > 0) readingPositions.save("ocr:$taskId",index.coerceIn(0,total-1)) }
    var editing by rememberSaveable { mutableStateOf(book == null && app.settings.openingMode.value == com.naeemhashmi.pdfeditor.core.storage.DocumentOpeningMode.EDIT) }
    val editorMode = remember { com.naeemhashmi.pdfeditor.ui.document.EditorModeState(app.settings.editingUnit.value) }
    var fontSize by rememberSaveable { mutableFloatStateOf(18f) }
    var viewMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var saveMenu by remember { mutableStateOf(false) }
    var showCopy by remember { mutableStateOf(false) }
    var showFind by remember { mutableStateOf(false) }
    var shareMenu by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val running = task?.status?.isActive == true

    // Pick up new pages as the background task writes them.
    LaunchedEffect(taskId, running) {
        do {
            ready = store.readyPages()
            total = store.totalPages.coerceAtLeast(ready)
            if (running) delay(700)
        } while (running)
        ready = store.readyPages(); total = store.totalPages.coerceAtLeast(ready)
    }

    var retry by remember(taskId,index) { mutableIntStateOf(0) }
    var loadError by remember(taskId,index,retry) { mutableStateOf<String?>(null) }
    var revision by remember(taskId) { mutableIntStateOf(0) }
    val page = remember(taskId,index,revision, ready,task?.message,task?.finishedMillis) { store.page(index) }
    LaunchedEffect(book,index,retry) {
        if (book == null || page != null) return@LaunchedEffect
        val target = index
        try {
            ready = withContext(Dispatchers.IO) {
                LibraryApi.loadReaderPage(store,book,target)
                store.readyPages()
            }
            revision++
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            loadError = "Could not load page ${target + 1}. " + (e.message ?: "Check your connection and try again.")
        }
    }
    val partial = book != null && ready < total
    var draft by rememberSaveable(taskId, index, page != null) { mutableStateOf(store.edited(index) ?: page?.text.orEmpty()) }

    fun commitEdit() {
        if (editing && page != null && draft != (store.edited(index) ?: page.text)) store.saveEdit(index, draft)
    }

    fun leaveReader() {
        try { commitEdit(); onBack() }
        catch (_: Exception) { message = "Couldn't save changes. Check device storage and try again." }
    }
    androidx.activity.compose.BackHandler { leaveReader() }
    val savedPageError by androidx.compose.runtime.produceState<String?>(null,taskId,index,task?.message,task?.finishedMillis,ready) {
        value = withContext(Dispatchers.IO) {
            runCatching { org.json.JSONObject(File(app.tasks.repo.dir(taskId),"ai-status/$index.json").readText()).optString("error").takeIf { it.isNotBlank() } }.getOrNull()
        }
    }
    fun pageText(): String = store.edited(index) ?: page?.text.orEmpty()

    fun go(to: Int) {
        commitEdit()
        val next = to.coerceIn(0, (total - 1).coerceAtLeast(0))
        if (next != index) {
            playPageSound()
            index = next
            announce("Page ${index + 1} of $total")
        }
    }

    LaunchedEffect(taskId,index,page,editing,draft) {
        if (editing || (book != null && page == null)) speech.pause()
        else speech.load("$taskId:$index",pageText(),if (index < total-1) ({
            var target = index+1
            var outcome = com.naeemhashmi.pdfeditor.core.speech.PageAdvance.FINISHED
            while (target < total) {
                val next = store.page(target)
                if (next == null && book != null) {
                    go(target)
                    outcome = com.naeemhashmi.pdfeditor.core.speech.PageAdvance.MOVED
                    break
                }
                if (next == null) { outcome = com.naeemhashmi.pdfeditor.core.speech.PageAdvance.NOT_READY;break }
                if ((store.edited(target) ?: next.text).isNotBlank()) { go(target);outcome = com.naeemhashmi.pdfeditor.core.speech.PageAdvance.MOVED;break }
                target++
            }
            outcome
        }) else null)
    }
    if (audioExport) com.naeemhashmi.pdfeditor.ui.speech.SpeechExportDialog(title,pageText(),
        wholeDocument = { store.document().pages.joinToString("\n\n") { it.text } },wholeReady = total > 0 && ready >= total && !running,paged = true,
        options = speechState.options,onClose = { audioExport = false })

    fun save(format: TextFormat) {
        commitEdit()
        scope.launch {
            try {
                val doc = withContext(Dispatchers.IO) { store.document() }
                val base = (task?.spec as? ExtractTextSpec)?.baseName ?: "text"
                val out = File(app.fileStore.newWorkDir(), "$base.${format.extension}")
                withContext(Dispatchers.IO) {
                    when (format) {
                        TextFormat.DOCX -> DocxWriter.write(doc, out)
                        TextFormat.MD -> TextWriter.write(doc, out, markdown = true)
                        else -> TextWriter.write(doc, out)
                    }
                }
                val saved = app.outputStore.publish(out, Folders.TEXT, out.name, format.mimeType)
                if (task != null) app.tasks.repo.updateNow(taskId) { it.copy(outputs = it.outputs + saved) }
                message = "Saved ${saved.name} to Documents/${app.outputStore.rootRelativePath.removePrefix("Documents/")}${Folders.TEXT}" +
                    if (running) " (pages ready so far: $ready)" else ""
            } catch (e: Throwable) {
                message = e.toUserMessage()
            }
        }
    }

    if (showCopy) CopyDocumentDialog(
        loadText = { withContext(Dispatchers.IO) { store.document().pages.joinToString("\n\n") { it.text } } },
        onClose = { showCopy = false },
    )
    if (showFind) FindTextDialog(
        onClose = { showFind = false },
        search = { query ->
            withContext(Dispatchers.IO) {
                val job = currentCoroutineContext()
                findTextMatches(store.document().pages.asSequence().map { it.index to it.text }, query) { job.ensureActive() }
            }
        },
        onPick = { showFind = false; go(it) },
    )
    if (shareMenu) ActionDialog("Share text", onClose = { shareMenu = false }) {
        DropdownMenuItem(text = { Text("Share this page") }, leadingIcon = { Icon(com.naeemhashmi.pdfeditor.ui.common.menuIcon("Share this page"),null) }, enabled = page != null, onClick = {
            shareMenu = false
            shareText(context, pageText(), "Page ${index + 1}")
        })
        DropdownMenuItem(text = { Text("Share all ready pages") }, leadingIcon = { Icon(com.naeemhashmi.pdfeditor.ui.common.menuIcon("Share all ready pages"),null) }, onClick = {
            shareMenu = false
            commitEdit()
            scope.launch {
                val text = withContext(Dispatchers.IO) { store.document().pages.joinToString("\n\n") { it.text } }
                shareText(context, text, title)
            }
        })
    }
    if (saveMenu) ActionDialog("Save as", onClose = { saveMenu = false }) {
        DropdownMenuItem(text = { Text("Text (.txt)") }, leadingIcon = { Icon(com.naeemhashmi.pdfeditor.ui.common.menuIcon("Text (.txt)"),null) }, onClick = { saveMenu = false; save(TextFormat.TXT) })
        DropdownMenuItem(text = { Text("Word (.docx)") }, leadingIcon = { Icon(com.naeemhashmi.pdfeditor.ui.common.menuIcon("Word (.docx)"),null) }, onClick = { saveMenu = false; save(TextFormat.DOCX) })
        DropdownMenuItem(text = { Text("Markdown (.md)") }, leadingIcon = { Icon(com.naeemhashmi.pdfeditor.ui.common.menuIcon("Markdown (.md)"),null) }, onClick = { saveMenu = false; save(TextFormat.MD) })
    }

    if (viewMenu) ActionDialog("Reader view", onClose = { viewMenu = false }) {
        if (!editing) {
            com.naeemhashmi.pdfeditor.ui.common.MenuSwitch(label = "Read whole page at once",checked = readingMode == ReadingMode.FULL_PAGE, onClick = { app.settings.setReadingMode(if (readingMode == ReadingMode.FULL_PAGE) ReadingMode.PARAGRAPHS else ReadingMode.FULL_PAGE) })
            com.naeemhashmi.pdfeditor.ui.components.FontStepper(fontSize) { fontSize = it }
        }
    }
    fun taskAction(action: () -> Unit) {
        scope.launch {
            try { withContext(Dispatchers.IO) { action() } }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (failure: Exception) { message = failure.message ?: "Couldn't update this task. Try again." }
        }
    }
    fun retryPage() = taskAction {
        if ((task?.spec as? com.naeemhashmi.pdfeditor.core.tasks.ExtractTextSpec)?.ai != null) app.tasks.retryAiPage(taskId,index)
        else app.tasks.retry(taskId)
    }
    var recognitionMenu by remember { mutableStateOf(false) }
    if (recognitionMenu) com.naeemhashmi.pdfeditor.ui.settings.RecognitionMethodMenu((task?.spec as? com.naeemhashmi.pdfeditor.core.tasks.ExtractTextSpec)?.ai,onClose = { recognitionMenu = false },onSelect = { config ->
        try { app.tasks.resumeWithRecognition(taskId,config) } catch (failure: Exception) { message = failure.message ?: "Couldn’t change recognition method." }
    })
    var voiceSettings by remember { mutableStateOf(false) }
    var goToReadingPage by remember { mutableStateOf(false) }
    val audioPages = com.naeemhashmi.pdfeditor.ui.speech.SpeechPages(index,total,onPage = ::go)
    if (voiceSettings) com.naeemhashmi.pdfeditor.ui.speech.SpeechSettingsDialog(speech) { voiceSettings = false }
    if (goToReadingPage) com.naeemhashmi.pdfeditor.ui.speech.GoToReadingPage(audioPages) { goToReadingPage = false }
    var pageResults by remember { mutableStateOf(false) }
    if (pageResults && task != null) com.naeemhashmi.pdfeditor.ui.tasks.AiPageResults(app,task,anchorToTrigger = false) { pageResults = false }
    if (moreMenu) ActionDialog("Reader options", onClose = { moreMenu = false }) {
        com.naeemhashmi.pdfeditor.ui.common.MenuAction("Go to page",{ moreMenu = false;goToReadingPage = true },enabled = total > 0)
        com.naeemhashmi.pdfeditor.ui.common.MenuAction("Voice settings",{ moreMenu = false;voiceSettings = true })
        com.naeemhashmi.pdfeditor.ui.common.MenuAction("Playback speed",{ moreMenu = false;voiceSettings = true })
        com.naeemhashmi.pdfeditor.ui.common.MenuAction("Export as audio",{ commitEdit();speech.pause();moreMenu = false;audioExport = true },enabled = page != null)
        if (task?.spec is ExtractTextSpec) com.naeemhashmi.pdfeditor.ui.common.MenuAction("Recognition method",{ moreMenu = false;recognitionMenu = true },enabled = !running)
        if (running) Text("Pause recognition to change its method.",style = MaterialTheme.typography.bodySmall)
        com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = if (editing) "Text view" else "Edit file", enabled = page != null || editing, onClick = { moreMenu = false; if (editing) { commitEdit(); editing = false } else { draft = pageText(); editing = true } })
        if (!editing) com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = "Reading options", onClick = { moreMenu = false; viewMenu = true })
        com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = if (partial) "Select and copy loaded pages" else "Select and copy text", onClick = { moreMenu = false; commitEdit(); showCopy = true }, enabled = ready > 0)
        com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = "Share text", onClick = { moreMenu = false; commitEdit(); shareMenu = true }, enabled = ready > 0)
        com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = if (partial) "Save loaded pages as" else "Save as", onClick = { moreMenu = false; saveMenu = true }, enabled = ready > 0)
        if (task != null) {
            if (running) com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = "Pause recognition", onClick = { taskAction { app.tasks.cancel(taskId) } })
            else if (task.status != com.naeemhashmi.pdfeditor.core.tasks.TaskStatus.DONE) com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = "Resume unfinished pages", onClick = { taskAction { app.tasks.retry(taskId) }; moreMenu = false })
            if ((task.spec as? com.naeemhashmi.pdfeditor.core.tasks.ExtractTextSpec)?.ai != null)
                com.naeemhashmi.pdfeditor.ui.common.MenuAction("Page results and retry",{ moreMenu = false; pageResults = true })
            if ((task.spec as? com.naeemhashmi.pdfeditor.core.tasks.ExtractTextSpec)?.ai != null && !running && task.status != com.naeemhashmi.pdfeditor.core.tasks.TaskStatus.DONE)
                com.naeemhashmi.pdfeditor.ui.common.MenuAction("Resume using current AI settings",{ moreMenu = false; taskAction { app.tasks.resumeAiWithCurrentSettings(taskId) } })
        }
    }
    ToolScaffold(
        title = title,
        onBack = ::leaveReader,
        message = message,
        onMessageShown = { message = null },
        actions = {
            if (!editing) IconButton(onClick = { note = com.naeemhashmi.pdfeditor.core.notes.DocumentNote(title = "",body = "",origin = com.naeemhashmi.pdfeditor.core.notes.NoteOrigin(title,taskId = taskId,page = index)) }) { Icon(androidx.compose.material.icons.Icons.Outlined.NoteAdd,"Create note") }
            if (!editing) IconButton(onClick = { draft = pageText(); editing = true },enabled = page != null) { Icon(Icons.Outlined.Edit,"Edit file") }
            if (editing) {
                IconButton(onClick = { commitEdit(); editing = false }) { Icon(Icons.Outlined.Visibility,"Text view") }
                com.naeemhashmi.pdfeditor.ui.document.EditorModePicker(editorMode)
                IconButton(onClick = { try { commitEdit(); message = "Changes saved"; announce("Changes saved") } catch (_: Exception) { message = "Couldn't save changes. Check device storage and try again." } }, enabled = page != null) { Icon(Icons.Outlined.Save,"Save changes") }
            }
            if (!editing) IconButton(onClick = { commitEdit(); showFind = true }, enabled = ready > 0) {
                Icon(Icons.Outlined.Search, if (partial) "Find in loaded pages" else "Find in text")
            }
            IconButton(onClick = { moreMenu = true }) { Icon(Icons.Outlined.MoreVert, "Reader options") }
        },
        bottomBar = {
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)).imePadding()) {
            if (editing || (book != null && page == null)) ReaderPageNavigation(index,total,insets = WindowInsets(0),onPage = ::go)
            else com.naeemhashmi.pdfeditor.ui.speech.SpeechPlayer(speech,pages = audioPages)
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).testTag("reader_content")
                .horizontalNavigation(index,!editing && index > 0,!editing && index < total-1,
                    onPrevious = { go(index-1) },onNext = { go(index+1) }).padding(horizontal = 16.dp)
        ) {
            if (running) {
                val p = task?.progress
                if (p != null) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("$ready / ${total.coerceAtLeast(ready)} saved" + (task?.message?.takeIf { it.startsWith("Recognizing pages") || it.startsWith("Fitting page") }?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp))
            }
            if (page == null) (savedPageError ?: task?.error)?.let { failure ->
                androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.errorContainer,shape = MaterialTheme.shapes.medium) {
                    Row(Modifier.fillMaxWidth().padding(12.dp),horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(androidx.compose.material.icons.Icons.Outlined.ErrorOutline,null)
                        Text("Last error: $failure",style = MaterialTheme.typography.bodyMedium,modifier = Modifier.weight(1f).semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
                    }
                }
            }
            if (page == null) {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (book != null) {
                        if (loadError == null) com.naeemhashmi.pdfeditor.ui.components.LoadingState("Loading page ${index + 1}…")
                        else {
                            Text(loadError.orEmpty(),Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
                            TextButton(onClick = { retry++ }) { Text("Retry page ${index + 1}") }
                        }
                    } else if (running) {
                        if (savedPageError == null) com.naeemhashmi.pdfeditor.ui.components.LoadingState("Recognizing page ${index + 1}…")
                        else {
                            Text("Recognition is running. Pause to retry this page.")
                            TextButton(onClick = { taskAction { app.tasks.cancel(taskId) } }) { Text("Pause recognition") }
                            TextButton(onClick = ::retryPage,enabled = false) { Text("Retry page ${index + 1}") }
                        }
                    }
                    else {
                        Text("This page has no saved result.")
                        TextButton(onClick = ::retryPage) { Text("Retry page ${index + 1}") }
                    }
                }
            } else {
                val uncertain = page.blocks.sumOf { (it as? TextBlock.Paragraph)?.uncertain?.size ?: 0 }
                val label = buildString {
                    if (book != null) append("Page ${index + 1} of $total")
                    else append(when (page.source) { TextSource.OCR -> "Offline OCR"; TextSource.AI -> "AI OCR · Check original"; TextSource.DIGITAL -> "PDF text"; TextSource.EMPTY -> "No readable text" })
                    if (store.edited(index) != null) append(" · Edited")
                    if (uncertain > 0 && store.edited(index) == null) append(" · $uncertain uncertain word${if (uncertain == 1) "" else "s"}")
                }
                Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (editing) {
                    com.naeemhashmi.pdfeditor.ui.document.AccessibleSourceEditor(
                        draft, { draft = it },
                        mode = editorMode, showModePicker = false,
                        label = { Text("Page ${index + 1} text") },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = fontSize.sp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).weight(1f),
                    )
                } else {
                    key(taskId, index, readingMode) {
                        ReaderPageContent(page, store.edited(index), readingMode, fontSize, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReaderPageNavigation(
    index: Int,
    total: Int,
    insets: WindowInsets = WindowInsets.safeDrawing,
    mode: ReadingMode? = null,
    onToggle: () -> Unit = {},
    pageLabel: String = "Page",
    onPage: (Int) -> Unit,
) {
    var showGoTo by remember { mutableStateOf(false) }
    val showButtonText = false
    if (showGoTo) {
        var number by remember { mutableStateOf("") }
        val target = number.toIntOrNull()
        val valid = target != null && target in 1..total
        AlertDialog(
            onDismissRequest = { showGoTo = false },
            title = { Text("Go to ${pageLabel.lowercase()}") },
            text = {
                OutlinedTextField(
                    number, { number = it }, label = { Text("$pageLabel number, 1 to $total") },
                    singleLine = true, isError = number.isNotEmpty() && !valid,
                )
            },
            confirmButton = { TextButton(enabled = valid, onClick = { showGoTo = false; onPage(requireNotNull(target) - 1) }) { Text("Go") } },
            dismissButton = { TextButton(onClick = { showGoTo = false }) { Text("Close") } },
        )
    }
    Column(
        Modifier.fillMaxWidth()
            .windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .imePadding()
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(onClick = { onPage(index - 1) }, enabled = index > 0,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f).semantics { contentDescription = "Previous ${pageLabel.lowercase()}" }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null)
                if (showButtonText) Text("Previous", maxLines = 1)
            }
            TextButton(
                onClick = { showGoTo = true }, enabled = total > 0,
                modifier = Modifier.weight(1f).semantics {
                    contentDescription = "Go to ${pageLabel.lowercase()}"
                    stateDescription = if (total > 0) "$pageLabel ${index + 1} of $total" else "No pages"
                },
            ) {
                Text(
                    if (total > 0) "${index + 1} / $total" else "0 / 0",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            FilledTonalButton(onClick = { onPage(index + 1) }, enabled = index < total - 1,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f).semantics { contentDescription = "Next ${pageLabel.lowercase()}" }) {
                if (showButtonText) Text("Next", maxLines = 1)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
            }
        }
    }
}

@Composable
internal fun ReaderPageContent(
    page: ExtractedPage,
    edited: String?,
    mode: ReadingMode,
    fontSize: Float,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(page, edited) {
        edited?.split(Regex("\\n\\s*\\n"))
            ?.filter { it.isNotBlank() }?.map { TextBlock.Paragraph(it.trim()) } ?: page.blocks
    }
    val highlight = MaterialTheme.colorScheme.tertiaryContainer
    val style = MaterialTheme.typography.bodyLarge.copy(fontSize = fontSize.sp, lineHeight = (fontSize * 1.6f).sp)
    SelectionContainer(modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        if (mode == ReadingMode.FULL_PAGE) {
            Text(
                edited?.let(::AnnotatedString) ?: annotated(blocks, highlight),
                style = style,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
        } else {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                blocks.forEach { block ->
                    Text(
                        annotated(listOf(block), highlight),
                        style = style,
                        modifier = if (block is TextBlock.Heading) Modifier.semantics { heading() } else Modifier,
                    )
                }
            }
        }
    }
}
