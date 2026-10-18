@file:Suppress("DEPRECATION") // Rotate icons must not mirror in RTL: rotation direction is absolute.

package com.naeemhashmi.pdfeditor.ui.scan

import android.app.Activity
import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.core.image.ImageFilter
import com.naeemhashmi.pdfeditor.core.ocr.OcrLanguage
import com.naeemhashmi.pdfeditor.core.pdf.PageOrientation
import com.naeemhashmi.pdfeditor.core.pdf.PageSize
import com.naeemhashmi.pdfeditor.core.tasks.Folders
import com.naeemhashmi.pdfeditor.core.tasks.ImageDto
import com.naeemhashmi.pdfeditor.core.tasks.ImagesToPdfSpec
import com.naeemhashmi.pdfeditor.ui.AppViewModel
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.components.ActionBar
import com.naeemhashmi.pdfeditor.ui.components.ChoiceChips
import com.naeemhashmi.pdfeditor.ui.components.InfoNote
import com.naeemhashmi.pdfeditor.ui.components.PrimaryButton
import com.naeemhashmi.pdfeditor.ui.components.SectionTitle
import com.naeemhashmi.pdfeditor.ui.components.ToolScaffold
import com.naeemhashmi.pdfeditor.ui.tools.ImageItem
import com.naeemhashmi.pdfeditor.ui.tools.ImagePreviewDialog
import com.naeemhashmi.pdfeditor.ui.tools.OrderedRow
import com.naeemhashmi.pdfeditor.ui.tools.ReorderableFileList
import com.naeemhashmi.pdfeditor.ui.tools.RowAction
import com.naeemhashmi.pdfeditor.ui.tools.rememberFilteredBitmap
import com.naeemhashmi.pdfeditor.ui.components.ImageThumbnail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Starts a scan. Uses Google's on-device document scanner (automatic edge detection, crop,
 * and stain/finger removal) and falls back to the plain camera if Google Play services is
 * missing. Returns image URIs.
 */
@Composable
fun rememberScanLauncher(onScanned: (List<Uri>) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scanner = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val pages = GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pages.orEmpty()
            onScanned(pages.map { it.imageUri })
        }
    }
    var cameraFile by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val path = cameraFile
        if (ok && path != null) onScanned(listOf(Uri.fromFile(File(path))))
    }
    return {
        val activity = context as Activity
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(100)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
            .addOnSuccessListener { sender -> scanner.launch(IntentSenderRequest.Builder(sender).build()) }
            .addOnFailureListener {
                // No Google Play services: use the normal camera (no automatic edges).
                val file = File(File(context.cacheDir, "camera").apply { mkdirs() }, "scan_${System.currentTimeMillis()}.jpg")
                cameraFile = file.path
                camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.files", file))
            }
    }
}

class ScanViewModel(application: Application) : AndroidViewModel(application) {
    private val store = (application as PdfEditorApp).fileStore
    val pages = mutableStateListOf<ImageItem>()
    private var nextId = 1L
    var importing by mutableStateOf(false); private set

    fun takeFrom(app: AppViewModel) {
        val uris = app.pendingScan
        if (uris.isEmpty()) return
        app.pendingScan = emptyList()
        add(uris, ImageFilter.WHITEN)
    }

    fun add(uris: List<Uri>, filter: ImageFilter) {
        viewModelScope.launch {
            importing = true
            uris.forEach { uri ->
                runCatching { withContext(Dispatchers.IO) { store.import(uri) } }.getOrNull()?.let { pages += ImageItem(nextId++, it, filter = filter) }
            }
            importing = false
        }
    }
}

/** Review scanned pages: clean-up filters, rotate, reorder, then save as PDF, searchable PDF or images. */
@Composable
fun ScanReviewScreen(app: AppViewModel, onBack: () -> Unit, onStarted: (String) -> Unit) {
    val vm: ScanViewModel = viewModel()
    vm.takeFrom(app)
    var currentFilter by rememberSaveable { mutableStateOf(ImageFilter.WHITEN) }
    val rescan = rememberScanLauncher { vm.add(it, currentFilter) }
    val savedLanguage by app.settings.ocrLanguage.collectAsState()
    var output by rememberSaveable { mutableStateOf(0) }
    var language by rememberSaveable { mutableStateOf(savedLanguage) }
    var name by rememberSaveable { mutableStateOf("Scan " + SimpleDateFormat("yyyy-MM-dd HH.mm", Locale.US).format(Date())) }
    var preview by rememberSaveable { mutableStateOf<Long?>(null) }
    val pager = rememberPagerState { vm.pages.size }
    val scope = rememberCoroutineScope()

    ToolScaffold(
        title = "Review scan", onBack = onBack, confirmDiscard = vm.pages.isNotEmpty(),
        actions = { IconButton(onClick = rescan) { Icon(Icons.Outlined.AddAPhoto, "Scan more pages") } },
        bottomBar = {
            if (vm.pages.isNotEmpty()) ActionBar {
                PrimaryButton(
                    when (output) { 1 -> "Save searchable PDF"; 2 -> "Save ${vm.pages.size} images"; else -> "Save PDF · ${vm.pages.size} pages" },
                    onClick = {
                        val pages = vm.pages.toList()
                        val fileName = name.trim().ifEmpty { "Scan" }
                        val mode = output; val lang = language
                        app.start(onStarted = onStarted) { stage ->
                            ImagesToPdfSpec(
                                Tool.SCAN.name, "Scan: $fileName",
                                pages.map { ImageDto(stage.stage(it.picked.file, it.picked.displayName), it.rotation, it.filter.name) },
                                PageSize.FIT.name, PageOrientation.AUTO.name, 0f, "$fileName.pdf", Folders.SCANS,
                                ocrLanguage = if (mode == 1) lang.name else null, saveAsImages = mode == 2,
                            )
                        }
                    },
                )
            }
        },
    ) { padding ->
        if (vm.pages.isEmpty()) {
            Column(Modifier.padding(padding).padding(24.dp)) {
                if (vm.importing) CircularProgressIndicator() else {
                    Text("No pages yet.", style = MaterialTheme.typography.titleMedium)
                    PrimaryButton("Scan a document", rescan, icon = Icons.Outlined.AddAPhoto)
                }
            }
            return@ToolScaffold
        }
        ReorderableFileList(
            items = vm.pages, key = { it.id },
            move = { f, t -> vm.pages.add(t, vm.pages.removeAt(f)) },
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
            header = {
                Column {
                    HorizontalPager(pager, Modifier.fillMaxWidth().height(380.dp), pageSpacing = 12.dp, key = { vm.pages.getOrNull(it)?.id ?: it }) { i ->
                        val item = vm.pages.getOrNull(i) ?: return@HorizontalPager
                        val bitmap = rememberFilteredBitmap(item.picked.file, item.rotation, item.filter, 1400)
                        Box(
                            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant)
                                .semantics { contentDescription = "Page ${i + 1} of ${vm.pages.size}, filter ${item.filter.label}" },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (bitmap == null) CircularProgressIndicator()
                            else Image(bitmap.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(8.dp))
                        }
                    }
                    val current = vm.pages.getOrNull(pager.currentPage)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Page ${pager.currentPage + 1} of ${vm.pages.size}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        IconButton(onClick = { current?.let { c -> vm.pages[pager.currentPage] = c.copy(rotation = (c.rotation + 90) % 360) } }) { Icon(Icons.Outlined.RotateRight, "Rotate this page") }
                        IconButton(onClick = { if (vm.pages.isNotEmpty()) vm.pages.removeAt(pager.currentPage.coerceAtMost(vm.pages.lastIndex)) }) { Icon(Icons.Outlined.Delete, "Delete this page") }
                    }
                    if (current != null) {
                        ChoiceChips("Filter for this page", ImageFilter.entries, current.filter, { f -> vm.pages[pager.currentPage] = current.copy(filter = f); currentFilter = f }) { it.label }
                        Text(current.filter.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { for (i in vm.pages.indices) vm.pages[i] = vm.pages[i].copy(filter = current.filter) }) {
                            Text("Use ${current.filter.label} for all pages")
                        }
                    }
                    SectionTitle("Save as")
                    OutlinedTextField(name, { name = it }, label = { Text("File name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    ChoiceChips("Format", listOf(0, 1, 2), output, { output = it }) {
                        when (it) { 0 -> "PDF"; 1 -> "Searchable PDF (OCR)"; else -> "Images (JPG)" }
                    }
                    if (output == 1) ChoiceChips("Document language", OcrLanguage.entries, language, { language = it; app.settings.setOcrLanguage(it) }) { it.label }
                    if (output == 1) InfoNote("Searchable PDFs can be searched, copied and read aloud by screen readers.")
                    SectionTitle("Pages")
                }
            },
        ) { item, index, dragging ->
            OrderedRow(
                title = "Page ${index + 1}", subtitle = item.filter.label + if (item.rotation != 0) " · rotated ${item.rotation}°" else "",
                index = index, count = vm.pages.size, isDragging = dragging,
                onMove = { to -> vm.pages.add(to.coerceIn(0, vm.pages.lastIndex), vm.pages.removeAt(index)) },
                onRemove = { vm.pages.removeAll { it.id == item.id } },
                leading = { ImageThumbnail(item.picked.file, item.rotation, Modifier.size(56.dp)) },
                moreActions = listOf(
                    RowAction("Preview", Icons.Outlined.ZoomIn) { preview = item.id },
                    RowAction("Show above", Icons.Outlined.Visibility) { scope.launch { pager.animateScrollToPage(index) } },
                ),
            )
        }
    }
    preview?.let { id -> vm.pages.firstOrNull { it.id == id }?.let { ImagePreviewDialog(it.picked.file, it.rotation, it.filter) { preview = null } } }
}

