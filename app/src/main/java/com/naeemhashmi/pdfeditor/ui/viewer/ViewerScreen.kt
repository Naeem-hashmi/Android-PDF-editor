package com.naeemhashmi.pdfeditor.ui.viewer

import androidx.compose.ui.platform.testTag
import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.naeemhashmi.pdfeditor.ui.common.pageInversionMatrix
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.LocalView
import com.naeemhashmi.pdfeditor.ui.common.rememberPageChangeSound
import com.naeemhashmi.pdfeditor.ui.components.rememberAnnouncer
import com.naeemhashmi.pdfeditor.ui.reader.ReaderPageNavigation
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import com.naeemhashmi.pdfeditor.ui.common.AddPagesAction
import com.naeemhashmi.pdfeditor.ui.common.ActionDialog
import com.naeemhashmi.pdfeditor.ui.common.AddPagesButton
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import com.naeemhashmi.pdfeditor.ui.common.MenuIconButton as IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.naeemhashmi.pdfeditor.ui.common.MenuTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.core.pdf.PdfEngine
import com.naeemhashmi.pdfeditor.core.render.PdfPageRenderer
import com.naeemhashmi.pdfeditor.core.storage.FileStore
import com.naeemhashmi.pdfeditor.core.storage.PickedFile
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.common.ToolPickerDialog
import com.naeemhashmi.pdfeditor.ui.common.openExternally
import com.naeemhashmi.pdfeditor.ui.common.shareFiles
import com.naeemhashmi.pdfeditor.ui.components.PrimaryButton
import com.naeemhashmi.pdfeditor.ui.components.ToolScaffold
import com.naeemhashmi.pdfeditor.ui.toUserMessage
import com.naeemhashmi.pdfeditor.ui.tools.PasswordField
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class SearchHit(val page: Int, val snippet: String)

class ViewerViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PdfEditorApp
    var picked by mutableStateOf<PickedFile?>(null); private set
    var renderer by mutableStateOf<PdfPageRenderer?>(null); private set
    var sizes by mutableStateOf<List<Pair<Int, Int>>>(emptyList()); private set
    var needsPassword by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null)
    var message by mutableStateOf<String?>(null)
    var name by mutableStateOf("")
    var hits by mutableStateOf<List<SearchHit>?>(null)
    private var uri: Uri? = null
    private var readable: File? = null

    fun open(uri: Uri, displayName: String) {
        if (this.uri == uri) return
        this.uri = uri
        name = displayName
        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) { app.fileStore.import(uri) }
                picked = file
                if (withContext(Dispatchers.IO) { PdfEngine.inspect(file.file) }.needsPassword) needsPassword = true else load(file.file)
            } catch (e: Throwable) {
                error = e.toUserMessage()
            }
        }
    }

    fun unlock(password: String) {
        val file = picked?.file ?: return
        viewModelScope.launch {
            try {
                val out = app.fileStore.newTempFile(".pdf")
                withContext(Dispatchers.IO) { PdfEngine.unlock(file, out, password) }
                needsPassword = false
                load(out)
            } catch (e: Throwable) {
                message = e.toUserMessage()
            }
        }
    }

    private suspend fun load(file: File) {
        readable = file
        val r = withContext(Dispatchers.IO) { PdfPageRenderer(file) }
        sizes = (0 until r.pageCount).map { r.pageSize(it) }
        renderer = r
    }

    /** The decrypted, local copy used for tools and text reading. */
    val workingFile: File? get() = readable

    fun search(query: String) {
        val file = readable ?: return
        hits = null
        viewModelScope.launch {
            hits = withContext(Dispatchers.IO) {
                runCatching {
                    PdfEngine.load(file).use { doc ->
                        (0 until doc.numberOfPages).flatMap { i ->
                            val text = PDFTextStripper().apply { startPage = i + 1; endPage = i + 1 }.getText(doc)
                            Regex(Regex.escape(query), RegexOption.IGNORE_CASE).findAll(text).take(20).map { m ->
                                val s = (m.range.first - 40).coerceAtLeast(0)
                                val e = (m.range.last + 40).coerceAtMost(text.length - 1)
                                SearchHit(i, "…" + text.substring(s, e + 1).replace('\n', ' ') + "…")
                            }.toList()
                        }
                    }
                }.getOrDefault(emptyList())
            }
        }
    }

    fun rename(newName: String) {
        val target = uri ?: return
        viewModelScope.launch {
            val ok = app.outputStore.rename(target, newName) || withContext(Dispatchers.IO) {
                runCatching { DocumentsContract.renameDocument(app.contentResolver, target, newName) != null }.getOrDefault(false)
            }
            if (ok) { name = newName; message = "Renamed to $newName" } else message = "This file can't be renamed from here. Files saved by this app can always be renamed."
        }
    }

    val uriValue: Uri? get() = uri

    override fun onCleared() { renderer?.close() }
}

/**
 * Page-by-page PDF viewer. Scroll through pages, pinch with two fingers to zoom, search text,
 * jump to a page, rename, share, read the text, or open the file in any tool.
 */
@Composable
fun ViewerScreen(
    uri: Uri, displayName: String, onBack: () -> Unit, onUseTool: (Tool, File) -> Unit, onReadText: (File, String) -> Unit,
    onAddPages: (AddPagesAction, File) -> Unit,
    onRecognizeWithMethod: ((File,String,com.naeemhashmi.pdfeditor.core.ai.AiOcrConfig?) -> Unit)? = null,
) {
    val vm: ViewerViewModel = viewModel()
    vm.open(uri, displayName)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val announce = rememberAnnouncer()
    val playPageSound = rememberPageChangeSound()
    val listState = rememberLazyListState()
    val pdfSettings = remember { (context.applicationContext as com.naeemhashmi.pdfeditor.PdfEditorApp).settings }
    var singlePage by rememberSaveable(uri.toString()) { mutableStateOf(pdfSettings.pdfSinglePage.value) }
    val pager = rememberPagerState { vm.sizes.size }
    val positions = remember { com.naeemhashmi.pdfeditor.core.storage.ReadingPositions(context) }
    var positionRestored by remember(uri.toString()) { mutableStateOf(false) }
    LaunchedEffect(uri,vm.sizes.size,singlePage) {
        if (!positionRestored && vm.sizes.isNotEmpty()) {
            val saved = positions.read("pdf:$uri",vm.sizes.size)
            if (singlePage) pager.scrollToPage(saved.index) else listState.scrollToItem(saved.index,saved.offset)
            positionRestored = true
        }
    }
    LaunchedEffect(positionRestored,singlePage) {
        if (positionRestored) snapshotFlow { if (singlePage) com.naeemhashmi.pdfeditor.core.storage.ReadingLocation(pager.settledPage) else com.naeemhashmi.pdfeditor.core.storage.ReadingLocation(listState.firstVisibleItemIndex,listState.firstVisibleItemScrollOffset) }
            .distinctUntilChanged().collect { positions.save("pdf:$uri",it.index,it.offset) }
    }
    var selectedRecognition by remember(uri.toString()) { mutableStateOf(com.naeemhashmi.pdfeditor.core.ai.AiPreferences(context).activeConfig()) }
    var recognitionMenu by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<com.naeemhashmi.pdfeditor.core.notes.DocumentNote?>(null) }
    note?.let { com.naeemhashmi.pdfeditor.ui.notes.NoteEditorDialog(it,onClose = { note = null }) }
    if (recognitionMenu) com.naeemhashmi.pdfeditor.ui.settings.RecognitionMethodMenu(selectedRecognition,{ selectedRecognition = it },{ recognitionMenu = false })
    var menu by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var goTo by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var tools by remember { mutableStateOf(false) }
    var nightReading by rememberSaveable(uri.toString()) { mutableStateOf(pdfSettings.pdfInverted.value) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    fun zoomBy(delta: Float) {
        scale = (scale + delta).coerceIn(1f,4f)
        if (scale == 1f) { offsetX = 0f; offsetY = 0f }
        announce("Zoom ${(scale * 100).toInt()} percent")
    }
    val renderer = vm.renderer

    LaunchedEffect(pager, singlePage) {
        if (singlePage) {
            var previous = pager.currentPage
            snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { page ->
                if (page != previous) {
                    playPageSound()
                    announce("Page ${page + 1} of ${vm.sizes.size}")
                    previous = page
                }
            }
        }
    }

    ToolScaffold(
        title = vm.name,
        onBack = onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        actions = {
            if (renderer != null) {
                IconButton(onClick = { vm.workingFile?.let { onUseTool(Tool.ORGANIZE,it) } }) { Icon(Icons.Outlined.Edit,"Edit file") }
                IconButton(onClick = { vm.workingFile?.let { file -> if (onRecognizeWithMethod != null) onRecognizeWithMethod(file,vm.name,selectedRecognition) else onReadText(file,vm.name) } }) { Icon(Icons.Outlined.DocumentScanner,"Recognize text (OCR)") }
                IconButton(onClick = { note = com.naeemhashmi.pdfeditor.core.notes.DocumentNote(title = "",body = "",origin = com.naeemhashmi.pdfeditor.core.notes.NoteOrigin(vm.name,uri.toString(),page = if (singlePage) pager.currentPage else listState.firstVisibleItemIndex)) }) { Icon(Icons.Outlined.NoteAdd,"Create note") }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More options") }
                    if (menu) ActionDialog("PDF options", onClose = { menu = false }) {
                        com.naeemhashmi.pdfeditor.ui.common.MenuAction("Read text and audio",{ menu = false;vm.workingFile?.let { file -> if (onRecognizeWithMethod != null) onRecognizeWithMethod(file,vm.name,selectedRecognition) else onReadText(file,vm.name) } })
                        com.naeemhashmi.pdfeditor.ui.common.MenuAction("Recognition method",{ menu = false;recognitionMenu = true })
                        Text("Current: ${com.naeemhashmi.pdfeditor.ui.settings.recognitionLabel(selectedRecognition)}",style = MaterialTheme.typography.bodySmall)
                        com.naeemhashmi.pdfeditor.ui.common.MenuAction("Use a tool…",{ menu = false;tools = true })
                        com.naeemhashmi.pdfeditor.ui.common.MenuSwitch("Invert page colors",nightReading,{ nightReading = !nightReading;pdfSettings.setPdfInverted(nightReading) })
                        com.naeemhashmi.pdfeditor.ui.common.MenuAction("Search in document",{ menu = false; showSearch = true })
                        com.naeemhashmi.pdfeditor.ui.common.MenuSwitch("One page at a time",singlePage,{
                            singlePage = !singlePage; pdfSettings.setPdfSinglePage(singlePage)
                            scale = 1f; offsetX = 0f; offsetY = 0f
                            scope.launch { if (singlePage) pager.scrollToPage(listState.firstVisibleItemIndex.coerceAtMost(vm.sizes.lastIndex)) else listState.scrollToItem(pager.currentPage) }
                        })

                        DropdownMenuItem(text = { Text("Share") }, leadingIcon = { Icon(com.naeemhashmi.pdfeditor.ui.common.menuIcon("Share"),null) }, onClick = { menu = false; vm.uriValue?.let { shareFiles(context, listOf(it), listOf("application/pdf")) } })
                        DropdownMenuItem(text = { Text("Edit file") }, leadingIcon = { Icon(com.naeemhashmi.pdfeditor.ui.common.menuIcon("Edit file"),null) }, onClick = { menu = false; vm.workingFile?.let { onUseTool(Tool.ORGANIZE,it) } })
                        if (!singlePage) DropdownMenuItem(text = { Text("Go to page…") }, leadingIcon = { Icon(com.naeemhashmi.pdfeditor.ui.common.menuIcon("Go to page…"),null) }, onClick = { menu = false; goTo = true })
                        DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(com.naeemhashmi.pdfeditor.ui.common.menuIcon("Rename"),null) }, onClick = { menu = false; renaming = true })
                    }
                }
            }
        },
        bottomBar = {
            if (renderer != null && singlePage) ReaderPageNavigation(pager.currentPage, vm.sizes.size) { page ->
                scope.launch { pager.animateScrollToPage(page) }
            }
        },
        // Always at hand while reading: add scanned pages, photos, another PDF or a blank page.
        floatingActionButton = {
            if (renderer != null) AddPagesButton { action ->
                vm.workingFile?.let { onAddPages(action, it) }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).background(MaterialTheme.colorScheme.surfaceVariant)) {
            when {
                vm.error != null -> Text(vm.error!!, Modifier.padding(24.dp), color = MaterialTheme.colorScheme.error)
                vm.needsPassword -> {
                    var password by remember { mutableStateOf("") }
                    Column(Modifier.padding(24.dp)) {
                        Text("This PDF is password-protected.", style = MaterialTheme.typography.titleMedium)
                        PasswordField(password, { password = it }, "Password")
                        PrimaryButton("Open", { vm.unlock(password) }, enabled = password.isNotEmpty())
                    }
                }
                renderer == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                else -> BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
                    val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
                    if (singlePage) HorizontalPager(
                        pager,
                        Modifier.fillMaxSize().pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    if (event.changes.size >= 2 || scale > 1f) {
                                        scale = (scale * event.calculateZoom()).coerceIn(1f, 4f)
                                        val limit = (scale - 1f) * size.width / 2
                                        offsetX = (offsetX + event.calculatePan().x).coerceIn(-limit, limit)
                                        val verticalLimit = (scale - 1f) * size.height / 2
                                        offsetY = (offsetY + event.calculatePan().y).coerceIn(-verticalLimit, verticalLimit)
                                        event.changes.forEach { it.consume() }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }.graphicsLayer { scaleX = scale; scaleY = scale; translationX = offsetX; translationY = offsetY },
                        userScrollEnabled = scale == 1f,
                    ) { index ->
                        val (w, h) = vm.sizes[index]
                        PageImage(renderer, index, w, h, (widthPx * 1.5f).toInt(), vm.sizes.size, nightReading, fitPage = true,zoom = scale,onZoomIn = { zoomBy(0.5f) },onZoomOut = { zoomBy(-0.5f) },onResetZoom = { zoomBy(1f-scale) })
                    } else LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize().then(Modifier.testTag("pdf_page_list"))
                            .pointerInput(Unit) {
                                // Two fingers zoom and pan sideways; one finger keeps scrolling the pages.
                                awaitEachGesture {
                                    val first = awaitFirstDown(requireUnconsumed = false)
                                    var distance = 0f
                                    var vertical = 0f
                                    var multiplePointers = false
                                    do {
                                        val event = awaitPointerEvent()
                                        if (event.changes.size > 1) multiplePointers = true
                                        if (!multiplePointers && event.changes.size == 1) {
                                            val change = event.changes.first()
                                            distance = change.position.x - first.position.x
                                            vertical = change.position.y - first.position.y
                                        }
                                        if (event.changes.size >= 2) {
                                            scale = (scale * event.calculateZoom()).coerceIn(1f, 4f)
                                            val limit = (scale - 1f) * size.width / 2
                                            offsetX = (offsetX + event.calculatePan().x).coerceIn(-limit, limit)
                                            val verticalLimit = (scale - 1f) * size.height / 2
                                            offsetY = (offsetY + event.calculatePan().y).coerceIn(-verticalLimit, verticalLimit)
                                            event.changes.forEach { it.consume() }
                                        }
                                    } while (event.changes.any { it.pressed })
                                }
                            }
                            .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offsetX; translationY = offsetY },
                    ) {
                        itemsIndexed(vm.sizes) { index, (w, h) ->
                            PageImage(renderer, index, w, h, (widthPx * 1.5f).toInt(), vm.sizes.size, nightReading,zoom = scale,onZoomIn = { zoomBy(0.5f) },onZoomOut = { zoomBy(-0.5f) },onResetZoom = { zoomBy(1f-scale) })
                        }
                    }
                }
            }
        }
    }

    if (goTo) {
        var number by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { goTo = false },
            title = { Text("Go to page") },
            text = {
                OutlinedTextField(
                    number, { number = it.filter(Char::isDigit).take(5) }, label = { Text("Page (1–${vm.sizes.size})") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    number.toIntOrNull()?.let { n -> scope.launch { listState.scrollToItem((n - 1).coerceIn(0, vm.sizes.lastIndex)) } }
                    goTo = false
                }) { Text("Go") }
            },
            dismissButton = { TextButton(onClick = { goTo = false }) { Text("Cancel") } },
        )
    }
    if (showSearch) {
        var query by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSearch = false; vm.hits = null },
            title = { Text("Search") },
            text = {
                Column {
                    OutlinedTextField(
                        query, { query = it }, label = { Text("Find text") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank()) vm.search(query) }),
                        trailingIcon = { IconButton(onClick = { if (query.isNotBlank()) vm.search(query) }) { Icon(Icons.Outlined.Search, "Search") } },
                    )
                    vm.hits?.let { hits ->
                        Text(if (hits.isEmpty()) "No matches. Scanned pages need OCR PDF first." else "${hits.size} matches", Modifier.padding(top = 8.dp))
                        LazyColumn(Modifier.heightIn(max = 360.dp)) {
                            items(hits) { hit ->
                                ListItem(
                                    headlineContent = { Text("Page ${hit.page + 1}") },
                                    supportingContent = { Text(hit.snippet, maxLines = 3) },
                                    modifier = Modifier.clickable(onClickLabel = "Go to page ${hit.page + 1}") {
                                        scope.launch { if (singlePage) pager.animateScrollToPage(hit.page) else listState.scrollToItem(hit.page) }
                                        showSearch = false
                                    },
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSearch = false; vm.hits = null }) { Text("Close") } },
        )
    }
    if (renaming) {
        var name by remember { mutableStateOf(FileStore.baseName(vm.name)) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rename") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("File name") }, suffix = { Text(".pdf") }, singleLine = true) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { vm.rename(FileStore.sanitize("$name.pdf")); renaming = false }) { Text("Rename") } },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }
    if (tools) {
        ToolPickerDialog("Use a tool on ${vm.name}", Tool.forPdf, { tools = false }) { tool ->
            tools = false
            vm.workingFile?.let { onUseTool(tool, it) }
        }
    }
}

@Composable
private fun PageImage(renderer: PdfPageRenderer, index: Int, w: Int, h: Int, targetWidthPx: Int, count: Int, inverted: Boolean = false, fitPage: Boolean = false,zoom: Float = 1f,onZoomIn: () -> Unit = {},onZoomOut: () -> Unit = {},onResetZoom: () -> Unit = {}) {
    val bitmap by produceState<Bitmap?>(null, renderer, index) {
        val longest = if (h > w) targetWidthPx * h / w.coerceAtLeast(1) else targetWidthPx
        value = runCatching { renderer.renderFit(index, longest.coerceAtMost(4000)) }.getOrNull()
    }
    Box(
        (if (fitPage) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(w.toFloat() / h.coerceAtLeast(1)))
            .background(if (inverted) Color.Black else Color.White)
            .semantics { contentDescription = "Page ${index + 1} of $count. To hear the words, use Recognize text (OCR)."; stateDescription = "Zoom ${(zoom * 100).toInt()} percent"; customActions = listOf(CustomAccessibilityAction("Zoom in") { onZoomIn(); true },CustomAccessibilityAction("Zoom out") { onZoomOut(); true },CustomAccessibilityAction("Reset zoom") { onResetZoom(); true }) },
        contentAlignment = Alignment.Center,
    ) {
        bitmap?.let { Image(it.asImageBitmap(), null, contentScale = if (fitPage) ContentScale.Fit else ContentScale.FillBounds, colorFilter = if (inverted) ColorFilter.colorMatrix(ColorMatrix(pageInversionMatrix())) else null, modifier = Modifier.fillMaxSize()) }
            ?: CircularProgressIndicator()
    }
}
