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
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.border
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
import com.naeemhashmi.pdfeditor.ui.help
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
            // Base mode: automatic edges and crop only. The look (filters) is chosen once afterwards.
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_BASE)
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
    /** The look chosen once for the whole document. */
    var look by mutableStateOf(ImageFilter.WHITEN)
    /** First the look is chosen, then the document is finished without filters getting in the way. */
    var choosingLook by mutableStateOf(true)

    fun takeFrom(app: AppViewModel) {
        val uris = app.pendingScan
        if (uris.isEmpty()) return
        app.pendingScan = emptyList()
        add(uris)
    }

    /** New pages always get the chosen look, so extra scans never ask again. */
    fun add(uris: List<Uri>) {
        viewModelScope.launch {
            importing = true
            uris.forEach { uri ->
                runCatching { withContext(Dispatchers.IO) { store.import(uri) } }.getOrNull()?.let { pages += ImageItem(nextId++, it, filter = look) }
            }
            importing = false
        }
    }

    fun applyLook(filter: ImageFilter) {
        look = filter
        for (i in pages.indices) pages[i] = pages[i].copy(filter = filter)
    }
}

/** Two calm steps: choose a look once, then finish the document. */
@Composable
fun ScanReviewScreen(app: AppViewModel, onBack: () -> Unit, onStarted: (String) -> Unit) {
    val vm: ScanViewModel = viewModel()
    vm.takeFrom(app)
    val rescan = rememberScanLauncher { vm.add(it) }
    if (vm.choosingLook && vm.pages.isNotEmpty()) {
        ChooseLookScreen(vm, onBack = onBack)
    } else {
        FinishScanScreen(app, vm, rescan, onBack, onStarted)
    }
}

@Composable
private fun ChooseLookScreen(vm: ScanViewModel, onBack: () -> Unit) {
    val first = vm.pages.first()
    ToolScaffold(
        title = "Choose a look", onBack = onBack, help = Tool.SCAN.help, confirmDiscard = true,
        bottomBar = {
            ActionBar {
                PrimaryButton("Use ${vm.look.label} for ${if (vm.pages.size == 1) "this page" else "all ${vm.pages.size} pages"}", onClick = {
                    vm.applyLook(vm.look)
                    vm.choosingLook = false
                })
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            val big = rememberFilteredBitmap(first.picked.file, first.rotation, vm.look, 1400)
            Box(
                Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant)
                    .semantics { contentDescription = "Preview of the first page with ${vm.look.label}. ${vm.look.description}" },
                contentAlignment = Alignment.Center,
            ) {
                if (big == null) CircularProgressIndicator()
                else Image(big.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(8.dp))
            }
            Text(vm.look.description, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 8.dp))
            LazyRow(
                Modifier.selectableGroup().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(ImageFilter.entries) { filter ->
                    val selected = vm.look == filter
                    val thumb = rememberFilteredBitmap(first.picked.file, first.rotation, filter, 320)
                    Column(
                        Modifier.width(92.dp)
                            .selectable(selected = selected, role = Role.RadioButton) { vm.look = filter }
                            .semantics(mergeDescendants = true) { contentDescription = filter.label + if (filter == ImageFilter.WHITEN) ", recommended" else "" },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(92.dp, 120.dp)
                                .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                .padding(4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (thumb == null) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            else Image(thumb.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                        }
                        Text(filter.label, style = MaterialTheme.typography.labelMedium, maxLines = 2, modifier = Modifier.padding(top = 4.dp))
                        if (filter == ImageFilter.WHITEN) Text("Suggested", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun FinishScanScreen(app: AppViewModel, vm: ScanViewModel, rescan: () -> Unit, onBack: () -> Unit, onStarted: (String) -> Unit) {
    val savedLanguage by app.settings.ocrLanguage.collectAsState()
    var output by rememberSaveable { mutableStateOf(0) }
    var language by rememberSaveable { mutableStateOf(savedLanguage) }
    var name by rememberSaveable { mutableStateOf("Scan " + SimpleDateFormat("yyyy-MM-dd HH.mm", Locale.US).format(Date())) }
    var preview by rememberSaveable { mutableStateOf<Long?>(null) }

    ToolScaffold(
        title = "Your document", onBack = onBack, help = Tool.SCAN.help, confirmDiscard = vm.pages.isNotEmpty(),
        actions = { IconButton(onClick = rescan) { Icon(Icons.Outlined.AddAPhoto, "Scan more pages") } },
        bottomBar = {
            if (vm.pages.isNotEmpty()) ActionBar {
                PrimaryButton(
                    when (output) { 1 -> "Save searchable PDF"; 2 -> "Save ${vm.pages.size} images"; else -> "Save PDF · ${vm.pages.size} page${if (vm.pages.size == 1) "" else "s"}" },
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
                    OutlinedTextField(name, { name = it }, label = { Text("File name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    ChoiceChips("Save as", listOf(0, 1, 2), output, { output = it }) {
                        when (it) { 0 -> "PDF"; 1 -> "Searchable PDF"; else -> "Images (JPG)" }
                    }
                    if (output == 1) ChoiceChips("Document language", OcrLanguage.entries, language, { language = it; app.settings.setOcrLanguage(it) }) { it.label }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Text("Look: ${vm.look.label}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.choosingLook = true }) { Text("Change look") }
                        TextButton(onClick = rescan) { Text("Scan more") }
                    }
                    SectionTitle("Pages · tap to preview, hold to drag")
                }
            },
        ) { item, index, dragging ->
            OrderedRow(
                title = "Page ${index + 1}", subtitle = if (item.rotation != 0) "Rotated ${item.rotation}°" else vm.look.label,
                index = index, count = vm.pages.size, isDragging = dragging,
                onMove = { to -> vm.pages.add(to.coerceIn(0, vm.pages.lastIndex), vm.pages.removeAt(index)) },
                onRemove = { vm.pages.removeAll { it.id == item.id } },
                leading = { ImageThumbnail(item.picked.file, item.rotation, Modifier.size(56.dp)) },
                moreActions = listOf(
                    RowAction("Preview", Icons.Outlined.ZoomIn) { preview = item.id },
                    RowAction("Rotate right", Icons.Outlined.RotateRight) {
                        val i = vm.pages.indexOfFirst { it.id == item.id }
                        if (i >= 0) vm.pages[i] = item.copy(rotation = (item.rotation + 90) % 360)
                    },
                ),
                onPreview = { preview = item.id },
            )
        }
    }
    preview?.let { id -> vm.pages.firstOrNull { it.id == id }?.let { ImagePreviewDialog(it.picked.file, it.rotation, it.filter) { preview = null } } }
}
