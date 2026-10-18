package com.naeemhashmi.pdfeditor.ui.files

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.naeemhashmi.pdfeditor.core.storage.DeviceFiles
import com.naeemhashmi.pdfeditor.core.storage.FileStore
import com.naeemhashmi.pdfeditor.core.storage.OutputStore
import com.naeemhashmi.pdfeditor.core.storage.SavedFile
import com.naeemhashmi.pdfeditor.core.tasks.TaskStatus
import com.naeemhashmi.pdfeditor.ui.AppViewModel
import com.naeemhashmi.pdfeditor.ui.FileKind
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.ToolInput
import com.naeemhashmi.pdfeditor.ui.common.ToolPickerDialog
import com.naeemhashmi.pdfeditor.ui.common.formatDate
import com.naeemhashmi.pdfeditor.ui.common.iconFor
import com.naeemhashmi.pdfeditor.ui.common.openExternally
import com.naeemhashmi.pdfeditor.ui.common.shareFiles
import com.naeemhashmi.pdfeditor.ui.components.InfoNote
import com.naeemhashmi.pdfeditor.ui.components.PrimaryButton
import kotlinx.coroutines.launch
import java.io.File

private enum class Source(val label: String) { APP("Saved"), RECENT("Recent"), DEVICE("On phone") }

private enum class TypeFilter(val label: String) { ALL("All"), PDF("PDF"), WORD("Word"), PPT("PowerPoint"), EXCEL("Excel"), IMAGE("Images"), TEXT("Text") }

private enum class SortOrder(val label: String) { NEWEST("Newest first"), OLDEST("Oldest first"), NAME("Name A–Z"), SIZE("Largest first") }

private fun SavedFile.matches(type: TypeFilter): Boolean {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when (type) {
        TypeFilter.ALL -> true
        TypeFilter.PDF -> ext == "pdf"
        TypeFilter.WORD -> ext in setOf("docx", "doc")
        TypeFilter.PPT -> ext in setOf("pptx", "ppt")
        TypeFilter.EXCEL -> ext in setOf("xlsx", "xls")
        TypeFilter.IMAGE -> mimeType.startsWith("image/")
        TypeFilter.TEXT -> ext in setOf("txt", "md")
    }
}

/**
 * A small file manager: files this app saved (Documents/<App>), recently opened files, and —
 * with All files access — every document on the phone. Filter, sort, search, open, share,
 * rename, delete, or send a file to a tool.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(app: AppViewModel, onOpenPdf: (Uri, String) -> Unit, onUseTool: (Tool, Uri) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var source by rememberSaveable { mutableStateOf(Source.APP) }
    var type by rememberSaveable { mutableStateOf(TypeFilter.ALL) }
    var sort by rememberSaveable { mutableStateOf(SortOrder.NEWEST) }
    var query by rememberSaveable { mutableStateOf("") }
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    var sortMenu by remember { mutableStateOf(false) }
    var files by remember { mutableStateOf<List<SavedFile>>(emptyList()) }
    var refresh by remember { mutableIntStateOf(0) }
    var renaming by remember { mutableStateOf<SavedFile?>(null) }
    var deleting by remember { mutableStateOf<SavedFile?>(null) }
    var toolsFor by remember { mutableStateOf<SavedFile?>(null) }
    val recent by app.recentFiles.items.collectAsStateWithLifecycle()
    val tasks by app.taskList.collectAsStateWithLifecycle()
    val finished = tasks.count { it.status == TaskStatus.DONE }

    val openAny = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull() ?: "document"
        val mime = context.contentResolver.getType(uri) ?: OutputStore.guessMime(name)
        app.recentFiles.add(uri, name, mime, 0)
        if (FileKind.of(mime, name) == FileKind.PDF) onOpenPdf(uri, name) else openExternally(context, uri, mime)
    }

    // Reload when the screen resumes, the source changes, or a task finishes.
    LaunchedEffect(source, refresh, finished, recent) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            files = when (source) {
                Source.APP -> app.outputStore.listOwnFiles()
                Source.RECENT -> recent.map { SavedFile(it.uri, it.name, it.mimeType, it.sizeBytes, "", it.openedMillis) }
                Source.DEVICE -> DeviceFiles.listDocuments(context)
            }
        }
    }

    val folders = if (source == Source.APP) files.map { it.folder }.distinct().sorted() else emptyList()
    val shown = files.filter { it.matches(type) && (folder == null || it.folder == folder) && (query.isBlank() || it.name.contains(query, true)) }
        .let { list ->
            when (sort) {
                SortOrder.NEWEST -> list.sortedByDescending { it.modifiedMillis }
                SortOrder.OLDEST -> list.sortedBy { it.modifiedMillis }
                SortOrder.NAME -> list.sortedBy { it.name.lowercase() }
                SortOrder.SIZE -> list.sortedByDescending { it.sizeBytes }
            }
        }

    fun open(file: SavedFile) {
        val uri = Uri.parse(file.uri)
        if (FileKind.of(file.mimeType, file.name) == FileKind.PDF) onOpenPdf(uri, file.name) else openExternally(context, uri, file.mimeType)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Files", Modifier.semantics { heading() }) },
                actions = {
                    Box {
                        IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Outlined.Sort, "Sort: ${sort.label}") }
                        DropdownMenu(sortMenu, { sortMenu = false }) {
                            SortOrder.entries.forEach { s -> DropdownMenuItem(text = { Text(s.label + if (s == sort) "  ✓" else "") }, onClick = { sort = s; sortMenu = false }) }
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    Source.entries.forEachIndexed { i, s ->
                        SegmentedButton(selected = source == s, onClick = { source = s; folder = null }, shape = SegmentedButtonDefaults.itemShape(i, Source.entries.size)) { Text(s.label) }
                    }
                }
            }
            item {
                OutlinedTextField(query, { query = it }, leadingIcon = { Icon(Icons.Outlined.Search, null) }, label = { Text("Search by name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(TypeFilter.entries) { t ->
                        FilterChip(type == t, { type = t }, label = { Text(t.label) }, modifier = Modifier.semantics { role = Role.RadioButton; selected = type == t })
                    }
                }
            }
            if (folders.size > 1) item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FilterChip(folder == null, { folder = null }, label = { Text("All folders") }) }
                    items(folders) { f -> FilterChip(folder == f, { folder = f }, label = { Text(f) }, leadingIcon = { Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp)) }) }
                }
            }
            item {
                TextButton(onClick = { openAny.launch(arrayOf("*/*")) }) { Icon(Icons.Outlined.FolderOpen, null); Text(" Open a file from anywhere") }
            }
            if (source == Source.DEVICE && !DeviceFiles.hasAllFilesAccess && DeviceFiles.canRequestAllFilesAccess) item {
                Column {
                    InfoNote("To list every PDF and document on your phone, allow \"All files access\" in Android settings. The app only reads documents you open; nothing is uploaded. You can also use \"Open a file from anywhere\" without this permission.")
                    PrimaryButton("Allow access in settings", { requestAllFilesAccess(context) })
                }
            }
            if (shown.isEmpty() && !(source == Source.DEVICE && !DeviceFiles.hasAllFilesAccess)) item {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.FolderOff, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(
                        when (source) {
                            Source.APP -> if (files.isEmpty()) "Nothing saved yet. Files you create are saved to Documents/${app.outputStore.rootRelativePath.removePrefix("Documents/")}" else "No files match"
                            Source.RECENT -> "Files you open appear here"
                            Source.DEVICE -> "No documents found"
                        },
                        style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            items(shown, key = { it.uri }) { file ->
                FileRow(
                    file, source,
                    onOpen = { open(file) },
                    onShare = { shareFiles(context, listOf(Uri.parse(file.uri)), listOf(file.mimeType)) },
                    onTools = { toolsFor = file },
                    onRename = if (source != Source.RECENT) ({ renaming = file }) else null,
                    onDelete = if (source != Source.RECENT) ({ deleting = file }) else null,
                    onForget = if (source == Source.RECENT) ({ app.recentFiles.remove(file.uri) }) else null,
                )
            }
        }
    }

    renaming?.let { file ->
        var name by remember(file) { mutableStateOf(FileStore.baseName(file.name)) }
        val ext = file.name.substringAfterLast('.', "")
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("File name") }, suffix = { Text(".$ext") }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    scope.launch {
                        app.outputStore.rename(Uri.parse(file.uri), FileStore.sanitize("$name.$ext"))
                        renaming = null; refresh++
                    }
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
    deleting?.let { file ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${file.name}?") },
            text = { Text("The file will be removed from your phone.") },
            confirmButton = { TextButton(onClick = { scope.launch { app.outputStore.delete(Uri.parse(file.uri)); deleting = null; refresh++ } }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
    toolsFor?.let { file ->
        val kind = FileKind.of(file.mimeType, file.name)
        val tools = when (kind) {
            FileKind.PDF -> Tool.forPdf
            FileKind.IMAGE -> listOf(Tool.IMAGES_TO_PDF)
            FileKind.OFFICE -> Tool.entries.filter { it.input == ToolInput.OFFICE }
            FileKind.OTHER -> emptyList()
        }
        ToolPickerDialog("Use a tool on ${file.name}", tools, { toolsFor = null }) { tool -> toolsFor = null; onUseTool(tool, Uri.parse(file.uri)) }
    }
}

/** Opens Android's "All files access" screen for this app (Android 11+). */
@android.annotation.SuppressLint("InlinedApi")
fun requestAllFilesAccess(context: android.content.Context) {
    if (!DeviceFiles.canRequestAllFilesAccess) return
    context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")))
}

@Composable
private fun FileRow(
    file: SavedFile, source: Source,
    onOpen: () -> Unit, onShare: () -> Unit, onTools: () -> Unit,
    onRename: (() -> Unit)?, onDelete: (() -> Unit)?, onForget: (() -> Unit)?,
) {
    var menu by remember { mutableStateOf(false) }
    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Row(Modifier.padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(iconFor(file.mimeType, file.name), null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(file.name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                val details = listOfNotNull(
                    file.sizeBytes.takeIf { it > 0 }?.let(FileStore::formatSize),
                    formatDate(file.modifiedMillis),
                    file.folder.takeIf { source == Source.APP && it.isNotBlank() },
                    File(file.relativePath).path.takeIf { source == Source.DEVICE && it.isNotBlank() },
                ).joinToString(" · ")
                Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More actions for ${file.name}") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text("Open") }, onClick = { menu = false; onOpen() })
                    DropdownMenuItem(text = { Text("Use a tool…") }, onClick = { menu = false; onTools() })
                    DropdownMenuItem(text = { Text("Share") }, onClick = { menu = false; onShare() })
                    onRename?.let { DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; it() }) }
                    onDelete?.let { DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; it() }) }
                    onForget?.let { DropdownMenuItem(text = { Text("Remove from recent") }, onClick = { menu = false; it() }) }
                }
            }
        }
    }
}
