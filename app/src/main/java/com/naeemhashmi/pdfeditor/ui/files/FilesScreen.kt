package com.naeemhashmi.pdfeditor.ui.files

import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.platform.testTag
import com.naeemhashmi.pdfeditor.ui.components.swipeTabs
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
import androidx.compose.material3.ListItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.outlined.Folder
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
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.naeemhashmi.pdfeditor.core.storage.DeviceFiles
import com.naeemhashmi.pdfeditor.core.storage.FileStore
import com.naeemhashmi.pdfeditor.core.storage.SavedFile
import com.naeemhashmi.pdfeditor.core.tasks.TaskStatus
import com.naeemhashmi.pdfeditor.ui.AppViewModel
import com.naeemhashmi.pdfeditor.ui.FileKind
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.ToolInput
import com.naeemhashmi.pdfeditor.ui.common.ToolPickerDialog
import com.naeemhashmi.pdfeditor.ui.common.ItemAction
import com.naeemhashmi.pdfeditor.ui.common.SelectableCard
import com.naeemhashmi.pdfeditor.ui.common.SelectionHeader
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Share
import com.naeemhashmi.pdfeditor.ui.common.formatDate
import com.naeemhashmi.pdfeditor.ui.common.iconFor
import com.naeemhashmi.pdfeditor.ui.common.openExternally
import com.naeemhashmi.pdfeditor.ui.common.shareFiles
import com.naeemhashmi.pdfeditor.ui.document.DocumentFile
import com.naeemhashmi.pdfeditor.ui.document.pickedDocument
import com.naeemhashmi.pdfeditor.ui.components.FilterGroup
import com.naeemhashmi.pdfeditor.ui.components.FilterMenuButton
import com.naeemhashmi.pdfeditor.ui.components.FilterOption
import com.naeemhashmi.pdfeditor.ui.components.InfoNote
import com.naeemhashmi.pdfeditor.ui.components.SearchHeader
import com.naeemhashmi.pdfeditor.ui.components.PrimaryButton
import kotlinx.coroutines.launch
import java.io.File

private enum class Source(val label: String, val title: String) {
    APP("Saved", "Saved by Pagewell"), RECENT("Recent", "Recently opened"), DEVICE("On phone", "Indexed documents on phone"), FOLDER("Folder", "Selected folder"),
}

private enum class TypeFilter(val label: String) { ALL("All"), PDF("PDF"), WORD("Word"), PPT("PowerPoint"), EXCEL("Excel"), IMAGE("Images"), TEXT("Text"), CODE("Code") }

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
        TypeFilter.TEXT -> ext in setOf("txt", "log", "md", "markdown", "html", "htm")
        TypeFilter.CODE -> ext in setOf("json", "jsonc", "css", "js", "mjs", "cjs")
    }
}

/**
 * A small file manager: files this app saved (Documents/<App>), recently opened files, and —
 * with All files access — every document on the phone. Filter, sort, search, open, share,
 * rename, delete, or send a file to a tool.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FilesScreen(app: AppViewModel, onOpenDocument: (DocumentFile) -> Unit, onUseTool: (Tool, Uri) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    suspend fun removeFile(uri: Uri): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val deleted = if (android.provider.DocumentsContract.isDocumentUri(context, uri)) runCatching {
            android.provider.DocumentsContract.deleteDocument(context.contentResolver, uri)
        }.getOrDefault(false) else app.outputStore.delete(uri)
        if (deleted) {
            app.recentFiles.remove(uri.toString())
            com.naeemhashmi.pdfeditor.core.storage.ReadingPositions(context).forgetFile(uri.toString())
        }
        deleted
    }
    suspend fun renameFile(uri: Uri, name: String): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (android.provider.DocumentsContract.isDocumentUri(context, uri)) runCatching {
            android.provider.DocumentsContract.renameDocument(context.contentResolver, uri, name) != null
        }.getOrDefault(false) else app.outputStore.rename(uri, name)
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var source by rememberSaveable { mutableStateOf(Source.APP) }
    var directoryHistory by rememberSaveable { mutableStateOf(mapOf<String,List<String>>()) }
    val inlineDirectory = directoryHistory[source.name]?.lastOrNull()
    fun enterDirectory(target: Source,uri: Uri) { directoryHistory = directoryHistory + (target.name to (directoryHistory[target.name].orEmpty() + uri.toString())) }
    fun leaveDirectory() { directoryHistory = directoryHistory + (source.name to directoryHistory[source.name].orEmpty().dropLast(1)) }
    var type by rememberSaveable { mutableStateOf(TypeFilter.ALL) }
    var sort by rememberSaveable { mutableStateOf(SortOrder.NEWEST) }
    var query by rememberSaveable { mutableStateOf("") }
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    var treeRoot by rememberSaveable { mutableStateOf<String?>(null) }
    var folderParents by rememberSaveable { mutableStateOf(listOf<String?>()) }
    var files by remember { mutableStateOf<List<SavedFile>>(emptyList()) }
    var refresh by remember { mutableIntStateOf(0) }
    var storageAllowed by remember { mutableStateOf(DeviceFiles.hasAllFilesAccess) }
    var loading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        storageAllowed = DeviceFiles.hasAllFilesAccess
        refresh++
    }
    var renaming by remember { mutableStateOf<SavedFile?>(null) }
    var deleting by remember { mutableStateOf<SavedFile?>(null) }
    var toolsFor by remember { mutableStateOf<SavedFile?>(null) }
    val selected = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var savedFolders by rememberSaveable { mutableStateOf(mapOf<String,String?>()) }
    var savedParents by rememberSaveable { mutableStateOf(mapOf<String,List<String?>>()) }
    fun selectSource(value: Source) {
        savedFolders = savedFolders + (source.name to folder)
        savedParents = savedParents + (source.name to folderParents)
        selected.clear();source = value
        folder = savedFolders[value.name];folderParents = savedParents[value.name].orEmpty()
    }
    var deletingMany by remember { mutableStateOf(false) }
    val recent by app.recentFiles.items.collectAsStateWithLifecycle()
    val tasks by app.taskList.collectAsStateWithLifecycle()
    val finished = tasks.count { it.status == TaskStatus.DONE }

    val openAny = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val document = pickedDocument(context, uri)
        app.recentFiles.add(uri, document.name, document.mime, 0)
        onOpenDocument(document)
    }

    val openFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } catch (_: SecurityException) { /* Temporary provider grants still work for this session. */ }
            directoryHistory = directoryHistory - Source.FOLDER.name
            selectSource(Source.FOLDER);treeRoot = uri.toString(); folder = null; folderParents = emptyList(); refresh++
        }
    }

    val pendingFolder by app.folderToBrowse.collectAsStateWithLifecycle()
    LaunchedEffect(pendingFolder) {
        pendingFolder?.let { uri ->
            val selectedFolder = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.naeemhashmi.pdfeditor.core.storage.folderForBrowsing(uri)
            }
            directoryHistory = directoryHistory - Source.FOLDER.name
            selectSource(Source.FOLDER);treeRoot = selectedFolder.toString(); folder = null; folderParents = emptyList(); refresh++
            app.browseFolder(null)
        }
    }

    // Reload when the screen resumes, the source changes, or a task finishes.
    LaunchedEffect(source, inlineDirectory, refresh, finished, recent, if (source == Source.FOLDER) folder else null, treeRoot) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            loading = true
            files = emptyList()
            loadError = null
            try {
                files = (if (inlineDirectory != null) DeviceFiles.listFolder(context,Uri.parse(inlineDirectory),null) else when (source) {
                    Source.APP -> app.outputStore.listOwnFiles()
                    Source.RECENT -> recent.map { SavedFile(it.uri, it.name, it.mimeType, it.sizeBytes, "", it.openedMillis) }
                    Source.DEVICE -> DeviceFiles.listDocuments(context)
                    Source.FOLDER -> treeRoot?.let { DeviceFiles.listFolder(context, Uri.parse(it), folder?.let(Uri::parse)) }.orEmpty()
                }).map { entry ->
                    val directory = if (com.naeemhashmi.pdfeditor.core.storage.isDirectoryMime(entry.mimeType) || entry.name.substringAfterLast('.', "").isBlank() || Uri.parse(entry.uri).scheme == "file") kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.naeemhashmi.pdfeditor.core.storage.directoryForOpening(context,Uri.parse(entry.uri),entry.mimeType)
                    } else null
                    if (directory == null) entry else entry.copy(uri = directory.toString(),mimeType = android.provider.DocumentsContract.Document.MIME_TYPE_DIR)
                }.distinctBy { it.uri }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                loadError = "Couldn't load these files. Check storage access, then retry."
            } finally { loading = false }
        }
    }

    val folders = if (source == Source.APP || source == Source.DEVICE) files.map { if (source == Source.DEVICE) it.relativePath else it.folder }.distinct().sorted() else emptyList()
    val shown = files.filter { !com.naeemhashmi.pdfeditor.core.storage.isDirectoryMime(it.mimeType) && it.matches(type) && (if (inlineDirectory != null || source == Source.FOLDER) true else if (source == Source.DEVICE) {
        if (query.isNotBlank()) it.relativePath.startsWith(folder.orEmpty()) else it.relativePath.trimEnd('/') == folder.orEmpty().trimEnd('/')
    } else folder == null || it.folder == folder) && (query.isBlank() || it.name.contains(query, true)) }
        .let { list ->
            when (sort) {
                SortOrder.NEWEST -> list.sortedByDescending { it.modifiedMillis }
                SortOrder.OLDEST -> list.sortedBy { it.modifiedMillis }
                SortOrder.NAME -> list.sortedBy { it.name.lowercase() }
                SortOrder.SIZE -> list.sortedByDescending { it.sizeBytes }
            }
        }

    val childFolders = if (inlineDirectory == null && source == Source.DEVICE && query.isBlank()) files.filter { it.matches(type) }
        .mapNotNull { file ->
            val prefix = folder.orEmpty()
            file.relativePath.takeIf { it.startsWith(prefix) }?.removePrefix(prefix)?.trim('/')?.substringBefore('/')
                ?.takeIf { it.isNotBlank() }?.let { prefix + it + "/" }
        }.distinct().sorted() else emptyList()
    val currentError = loadError
    val isLoading = loading
    fun upFolder() {
        if (inlineDirectory != null) { leaveDirectory(); return }
        if (source == Source.FOLDER) {
            if (folderParents.isNotEmpty()) {
                folder = folderParents.last(); folderParents = folderParents.dropLast(1)
            }
            return
        }
        val parent = folder.orEmpty().trimEnd('/').substringBeforeLast('/', "")
        folder = parent.takeIf { it.isNotEmpty() }?.plus("/")
    }
    androidx.activity.compose.BackHandler(enabled = (inlineDirectory != null || source in setOf(Source.DEVICE, Source.FOLDER) && folder != null) && selected.isEmpty()) { upFolder() }

    fun open(file: SavedFile) {
        val targetSource = source
        val uri = Uri.parse(file.uri)
        scope.launch {
            val directory = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.naeemhashmi.pdfeditor.core.storage.directoryForOpening(context,uri,file.mimeType)
            }
            if (directory != null) enterDirectory(targetSource,directory)
            else if (com.naeemhashmi.pdfeditor.core.storage.isDirectoryMime(file.mimeType) && source == targetSource) {
                snackbar.showSnackbar("Folder access required. Choose this folder to continue.")
                openFolder.launch(uri)
            } else onOpenDocument(DocumentFile(uri,file.name,file.mimeType))
        }
    }

    val filtersActive = type != TypeFilter.ALL || folder != null || sort != SortOrder.NEWEST
    val groups = buildList {
        add(FilterGroup("Type", TypeFilter.entries.map { t -> FilterOption(t.label, type == t) { type = t } }))
        if (source == Source.APP && folders.size > 1) add(FilterGroup("Folder", listOf(FilterOption("All folders", folder == null) { folder = null }) + folders.map { f -> FilterOption(f, folder == f) { folder = f } }))
        add(FilterGroup("Sort", SortOrder.entries.map { o -> FilterOption(o.label, sort == o) { sort = o } }))
    }

    // Selection survives only for files still shown.
    LaunchedEffect(shown.map { it.uri }) { selected.retainAll(shown.map { it.uri }.toSet()) }
    fun toggle(file: SavedFile) { if (!selected.remove(file.uri)) selected += file.uri }
    val chosen = shown.filter { it.uri in selected }
    androidx.activity.compose.BackHandler(enabled = selected.isNotEmpty()) { selected.clear() }

    fun actionsFor(file: SavedFile): List<ItemAction> = buildList {
        val uri = Uri.parse(file.uri)
        add(ItemAction("Share", Icons.Outlined.Share) { shareFiles(context, listOf(uri), listOf(file.mimeType)) })
        if (FileKind.of(file.mimeType, file.name) == FileKind.PDF) add(ItemAction("Add or arrange pages", Icons.Outlined.Add) { onUseTool(Tool.ORGANIZE, uri) })
        add(ItemAction("Use a tool…", Icons.Outlined.Build) { toolsFor = file })
        if (source != Source.RECENT) {
            add(ItemAction("Rename", Icons.Outlined.DriveFileRenameOutline) { renaming = file })
            add(ItemAction("Delete from phone", Icons.Outlined.Delete, destructive = true) { deleting = file })
        } else {
            add(ItemAction("Remove from recent", Icons.Outlined.History) { app.recentFiles.remove(file.uri) })
        }
    }

    Scaffold(
        snackbarHost = { androidx.compose.material3.SnackbarHost(snackbar) },
        topBar = {
            if (selected.isNotEmpty()) SelectionHeader(
                count = chosen.size, total = shown.size,
                onClear = { selected.clear() }, onSelectAll = { selected.clear(); selected += shown.map { it.uri } },
                actions = buildList {
                    add(ItemAction("Share", Icons.Outlined.Share) { shareFiles(context, chosen.map { Uri.parse(it.uri) }, chosen.map { it.mimeType }) })
                    add(ItemAction("Delete from phone", Icons.Outlined.Delete, destructive = true) { deletingMany = true })
                    if (source == Source.RECENT) add(ItemAction("Remove from recent", Icons.Outlined.History) { chosen.forEach { app.recentFiles.remove(it.uri) }; selected.clear() })
                    chosen.singleOrNull()?.let { one -> addAll(actionsFor(one).filter { it.label != "Share" && !it.destructive && it.label != "Remove from recent" }) }
                },
            ) else SearchHeader("Files", query, { query = it }, "Search files by name", searchActions = { FilterMenuButton(groups,active = filtersActive || source != Source.APP);com.naeemhashmi.pdfeditor.ui.components.SettingsHeaderAction() }) {
                IconButton(onClick = { openAny.launch(arrayOf("*/*")) }) { Icon(Icons.Outlined.FolderOpen, "Open a file from anywhere") }
                FilterMenuButton(groups, active = filtersActive || source != Source.APP)
                com.naeemhashmi.pdfeditor.ui.components.SettingsHeaderAction()
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("files_content").swipeTabs(Source.entries,source,::selectSource),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (inlineDirectory != null) item { TextButton(onClick = ::upFolder) { Icon(androidx.compose.material.icons.Icons.AutoMirrored.Outlined.ArrowBack,null); Text("Up folder") } }
            item { com.naeemhashmi.pdfeditor.ui.components.CompactTabs(Source.entries,source,::selectSource) { it.label } }
            item {
                // One line saying what is shown; the choices themselves live in the filter menu.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        listOfNotNull(inlineDirectory?.let { Uri.parse(it).lastPathSegment?.substringAfterLast(':') } ?: source.title, type.takeIf { it != TypeFilter.ALL }?.label, folder.takeUnless { source == Source.FOLDER }, sort.label.takeIf { sort != SortOrder.NEWEST })
                            .joinToString(" · ") + " · ${shown.size} file${if (shown.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                    )
                    if (filtersActive) TextButton(onClick = { type = TypeFilter.ALL; folder = null; sort = SortOrder.NEWEST }) { Text("Reset") }
                }
            }
            if (source == Source.DEVICE && !storageAllowed && DeviceFiles.canRequestAllFilesAccess) item {
                Column {
                    InfoNote("To list indexed PDFs and documents on your phone, allow \"All files access\" in Android settings. Folder browsing is also available without this permission; nothing is uploaded. You can also use \"Open a file from anywhere\" without this permission.")
                    PrimaryButton("Allow access in settings", { requestAllFilesAccess(context) })
                }
            }
            if (isLoading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            currentError?.let { error -> item {
                Text(error)
                TextButton(onClick = { refresh++ }) { Text("Retry") }
                if (source == Source.FOLDER) TextButton(onClick = { openFolder.launch(null) }) { Text("Choose folder access") }
            } }
            if (source in setOf(Source.DEVICE, Source.FOLDER) && folder != null) item {
                TextButton(onClick = ::upFolder) { Text("Up one folder") }
            }
            if (source == Source.FOLDER) item {
                if (treeRoot == null) PrimaryButton("Choose a folder", { openFolder.launch(null) })
                else TextButton(onClick = { openFolder.launch(null) }) { Icon(Icons.Outlined.FolderOpen,null);Text("Change folder") }
            }
            items(files.filter { com.naeemhashmi.pdfeditor.core.storage.isDirectoryMime(it.mimeType) && (query.isBlank() || it.name.contains(query, true)) }.sortedBy { it.name.lowercase() }, key = { "directory:${it.uri}" }) { directory ->
                ListItem(headlineContent = { Text(directory.name) }, leadingContent = { Icon(Icons.Outlined.Folder, null) }, modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Open folder") {
                    if (source == Source.FOLDER) { folderParents += folder; folder = directory.uri } else open(directory)
                })
            }
            items(childFolders, key = { "folder:$it" }) { path ->
                ListItem(
                    headlineContent = { Text(path.trimEnd('/').substringAfterLast('/')) },
                    leadingContent = { Icon(Icons.Outlined.Folder, null) },
                    modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Open folder") { folder = path },
                )
            }
            if (!isLoading && currentError == null && childFolders.isEmpty() && shown.isEmpty() && files.none { com.naeemhashmi.pdfeditor.core.storage.isDirectoryMime(it.mimeType) && (query.isBlank() || it.name.contains(query,true)) } && !(source == Source.DEVICE && !storageAllowed)) item {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.FolderOff, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(
                        when (source) {
                            Source.APP -> if (files.isEmpty()) "Nothing saved yet. Files you create are saved to Documents/${app.outputStore.rootRelativePath.removePrefix("Documents/")}" else "No files match"
                            Source.RECENT -> "Files you open appear here"
                            Source.DEVICE -> "No indexed documents found. Use Browse a folder to see files directly."
                            Source.FOLDER -> "No matching files in this folder"
                        },
                        style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            items(shown, key = { it.uri }) { file ->
                FileRow(file, source, selected = file.uri in selected, selecting = selected.isNotEmpty(), actions = actionsFor(file), onOpen = { open(file) }, onToggle = { toggle(file) })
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
                        val ok = renameFile(Uri.parse(file.uri), FileStore.sanitize(if (ext.isBlank()) name else "$name.$ext"))
                        renaming = null; refresh++
                        snackbar.showSnackbar(if (ok) "File renamed." else "Couldn't rename this file. Check write access and try again.")
                    }
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
    if (deletingMany) {
        AlertDialog(
            onDismissRequest = { deletingMany = false },
            title = { Text("Delete ${chosen.size} file${if (chosen.size == 1) "" else "s"}?") },
            text = { Text("They will be removed from your phone. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    val gone = chosen.toList()
                    scope.launch {
                        val count = gone.count { removeFile(Uri.parse(it.uri)) }
                        selected.clear(); deletingMany = false; refresh++
                        snackbar.showSnackbar(if (count == gone.size) "$count files deleted." else "$count of ${gone.size} files deleted. Some files couldn't be removed; check write access.")
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deletingMany = false }) { Text("Cancel") } },
        )
    }
    deleting?.let { file ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${file.name}?") },
            text = { Text("The file will be removed from your phone.") },
            confirmButton = { TextButton(onClick = { scope.launch {
                val ok = removeFile(Uri.parse(file.uri)); deleting = null; refresh++
                snackbar.showSnackbar(if (ok) "File deleted." else "Couldn't delete this file. Check write access and try again.")
            } }) { Text("Delete") } },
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
private fun FileRow(file: SavedFile, source: Source, selected: Boolean, selecting: Boolean, actions: List<ItemAction>, onOpen: () -> Unit, onToggle: () -> Unit) {
    SelectableCard(
        selected = selected, selecting = selecting,
        openLabel = "Open", moreDescription = "More actions for ${file.name}",
        actions = actions, onOpen = onOpen, onToggle = onToggle,
        leading = { Icon(iconFor(file.mimeType, file.name), null, tint = MaterialTheme.colorScheme.primary) },
    ) {
        Text(file.name, style = MaterialTheme.typography.titleSmall, maxLines = 2)
        val details = listOfNotNull(
            file.sizeBytes.takeIf { it > 0 }?.let(FileStore::formatSize),
            formatDate(file.modifiedMillis),
            file.folder.takeIf { source == Source.APP && it.isNotBlank() },
            File(file.relativePath).path.takeIf { source == Source.DEVICE && it.isNotBlank() },
        ).joinToString(" · ")
        Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
