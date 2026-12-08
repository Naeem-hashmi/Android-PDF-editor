package com.naeemhashmi.pdfeditor.ui.reader

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import com.naeemhashmi.pdfeditor.ui.common.rememberPageChangeSound
import com.naeemhashmi.pdfeditor.ui.components.rememberAnnouncer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Subject
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextDecrease
import androidx.compose.material.icons.outlined.TextIncrease
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
fun ReaderScreen(app: AppViewModel, taskId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val announce = rememberAnnouncer()
    val playPageSound = rememberPageChangeSound()
    val scope = rememberCoroutineScope()
    val tasks by app.taskList.collectAsStateWithLifecycle()
    val readingMode by app.settings.readingMode.collectAsStateWithLifecycle()
    val task = tasks.firstOrNull { it.id == taskId }
    val store = remember(taskId) { ReaderStore(app.tasks.repo.dir(taskId)) }
    var ready by remember { mutableIntStateOf(store.readyPages()) }
    var total by remember { mutableIntStateOf(store.totalPages) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val editorMode = remember { com.naeemhashmi.pdfeditor.ui.document.EditorModeState() }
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

    val page = remember(index, ready) { store.page(index) }
    var draft by rememberSaveable(taskId, index, page != null) { mutableStateOf(store.edited(index) ?: page?.text.orEmpty()) }

    fun commitEdit() {
        if (editing && page != null && draft != (store.edited(index) ?: page.text)) store.saveEdit(index, draft)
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

    fun save(format: TextFormat) {
        commitEdit()
        scope.launch {
            try {
                val doc = store.document()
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
                app.tasks.repo.updateNow(taskId) { it.copy(outputs = it.outputs + saved) }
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
        DropdownMenuItem(text = { Text("Share this page") }, enabled = page != null, onClick = {
            shareMenu = false
            shareText(context, pageText(), "Page ${index + 1}")
        })
        DropdownMenuItem(text = { Text("Share all ready pages") }, onClick = {
            shareMenu = false
            commitEdit()
            scope.launch {
                val text = withContext(Dispatchers.IO) { store.document().pages.joinToString("\n\n") { it.text } }
                shareText(context, text, task?.spec?.title ?: "Text")
            }
        })
    }
    if (saveMenu) ActionDialog("Save as", onClose = { saveMenu = false }) {
        DropdownMenuItem(text = { Text("Text (.txt)") }, onClick = { saveMenu = false; save(TextFormat.TXT) })
        DropdownMenuItem(text = { Text("Word (.docx)") }, onClick = { saveMenu = false; save(TextFormat.DOCX) })
        DropdownMenuItem(text = { Text("Markdown (.md)") }, onClick = { saveMenu = false; save(TextFormat.MD) })
    }

    if (viewMenu) ActionDialog("Reader view", onClose = { viewMenu = false }) {
        TextButton(onClick = { commitEdit(); editing = false; viewMenu = false }) { Text("Read") }
        TextButton(onClick = { editing = true; editorMode.unit = null; draft = pageText(); viewMenu = false }) { Text("Edit normally") }
        com.naeemhashmi.pdfeditor.core.text.CopyUnit.entries.forEach { unit ->
            TextButton(onClick = { if (!editing) draft = pageText(); editing = true; editorMode.unit = unit; viewMenu = false }) { Text("Edit by ${unit.label.lowercase()}") }
        }
        if (!editing) {
            TextButton(onClick = { app.settings.setReadingMode(if (readingMode == ReadingMode.FULL_PAGE) ReadingMode.PARAGRAPHS else ReadingMode.FULL_PAGE) }) { Text("Reading mode: ${readingMode.label}") }
            TextButton(onClick = { fontSize = (fontSize - 2).coerceAtLeast(12f); announce("Text size ${fontSize.toInt()}") }) { Text("Smaller text") }
            TextButton(onClick = { fontSize = (fontSize + 2).coerceAtMost(36f); announce("Text size ${fontSize.toInt()}") }) { Text("Larger text") }
        }
    }
    if (moreMenu) ActionDialog("Reader options", onClose = { moreMenu = false }) {
        TextButton(onClick = { moreMenu = false; shareMenu = true }, enabled = ready > 0) { Text("Share text") }
        TextButton(onClick = { moreMenu = false; saveMenu = true }, enabled = ready > 0) { Text("Save as") }
    }
    ToolScaffold(
        title = task?.spec?.title ?: "Read text",
        onBack = { commitEdit(); onBack() },
        message = message,
        onMessageShown = { message = null },
        actions = {
            TextButton(onClick = { viewMenu = true }, modifier = Modifier.semantics { contentDescription = "Reader view"; stateDescription = if (editing) "Editing: ${editorMode.unit?.label ?: "Normal"}" else "Reading" }) { Text(if (editing) "Edit" else "Read") }
            IconButton(onClick = { commitEdit(); showFind = true }, enabled = ready > 0) {
                Icon(Icons.Outlined.Search, "Find in text")
            }
            IconButton(onClick = { commitEdit(); showCopy = true }, enabled = ready > 0) {
                Icon(Icons.Outlined.ContentCopy, "Select and copy text")
            }
            IconButton(onClick = { moreMenu = true }) { Icon(Icons.Outlined.MoreVert, "Reader options") }
        },
        bottomBar = {
            ReaderPageNavigation(
                index,
                total,
                mode = readingMode.takeUnless { editing },
                onToggle = {
                    app.settings.setReadingMode(
                        if (readingMode == ReadingMode.FULL_PAGE) ReadingMode.PARAGRAPHS else ReadingMode.FULL_PAGE,
                    )
                },
                onPage = ::go,
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)
                .pointerInput(index, total, editing) {
                    if (!editing) {
                        var distance = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { distance = 0f },
                            onHorizontalDrag = { change, amount -> distance += amount; change.consume() },
                            onDragEnd = {
                                val threshold = 64.dp.toPx()
                                if (distance < -threshold) go(index + 1)
                                if (distance > threshold) go(index - 1)
                            },
                        )
                    }
                },
        ) {
            if (running) {
                val p = task?.progress
                if (p != null) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("$ready of ${total.coerceAtLeast(ready)} pages ready. You can start reading now.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp))
            }
            task?.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (page == null) {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (running) { CircularProgressIndicator(); Text("Page ${index + 1} is still being processed…", Modifier.padding(top = 12.dp)) }
                    else Text("This page has no saved result. Resume or retry it from task details.")
                }
            } else {
                val uncertain = page.blocks.sumOf { (it as? TextBlock.Paragraph)?.uncertain?.size ?: 0 }
                val label = buildString {
                    append(when (page.source) { TextSource.OCR -> "Scanned page, read with OCR"; TextSource.AI -> "AI transcription. Check against the original page."; TextSource.DIGITAL -> "Text from the PDF"; TextSource.EMPTY -> "No readable text" })
                    if (store.edited(index) != null) append(" · edited by you")
                    if (uncertain > 0 && store.edited(index) == null) append(" · $uncertain uncertain word${if (uncertain == 1) "" else "s"} highlighted")
                }
                Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.semantics { heading() })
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
    val showButtonText = androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.3f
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
