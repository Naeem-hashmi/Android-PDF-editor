package com.naeemhashmi.pdfeditor.ui.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.core.notes.*
import com.naeemhashmi.pdfeditor.ui.components.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun NotesScreen(onBack: () -> Unit = {},onSettings: () -> Unit = {},onOpenOrigin: (NoteOrigin) -> Unit = {}) {
    val app = LocalContext.current.applicationContext as PdfEditorApp
    val notes by app.notes.notes.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<DocumentNote?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { app.notes.reload() } }
    val snackbar = remember { SnackbarHostState() }
    var shown by remember { mutableStateOf<List<NoteSummary>>(emptyList()) }
    LaunchedEffect(notes,query) { shown = withContext(Dispatchers.IO) { if (query.isBlank()) notes else app.notes.search(query) } }
    LaunchedEffect(error) { error?.let { snackbar.showSnackbar(it);error = null } }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) },topBar = {
        SearchHeader("Notes",query,{ query = it },"Search notes",searchActions = { IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings,"Settings") } }) {
            IconButton(onClick = { editing = DocumentNote(title = "",body = "") }) { Icon(Icons.Outlined.NoteAdd,"Create note") }
            IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings,"Settings") }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {

            if (notes.isEmpty()) Text("Notes you create while reading appear here.",Modifier.padding(vertical = 16.dp))
            else if (shown.isEmpty()) Text("No matching notes",Modifier.padding(vertical = 16.dp))
            LazyColumn(Modifier.fillMaxSize()) { items(shown,key = { it.id }) { note ->
                ListItem(headlineContent = { Text(note.title) },supportingContent = { Text(note.preview,maxLines = 2) },leadingContent = { Icon(Icons.Outlined.StickyNote2,null) },
                    modifier = Modifier.clickable(role = Role.Button) { scope.launch { try { editing = withContext(Dispatchers.IO) { app.notes.read(note.id) } } catch (_: Exception) { error = "Couldn't open this note. Try again." } } })
            } }
        }
    }
    editing?.let { note -> NoteEditorDialog(note,onClose = { editing = null },onOpenOrigin = onOpenOrigin) }
}

@Composable
internal fun NoteEditorDialog(initial: DocumentNote,onClose: () -> Unit,onOpenOrigin: (NoteOrigin) -> Unit = {}) {
    val app = LocalContext.current.applicationContext as PdfEditorApp
    val scope = rememberCoroutineScope()
    var title by remember(initial.id) { mutableStateOf(initial.title) }
    var body by remember(initial.id) { mutableStateOf(initial.body) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val exists = app.notes.notes.collectAsStateWithLifecycle().value.any { it.id == initial.id }
    fun close() { if (busy) { error = "Saving note…";return };if (title != initial.title || body != initial.body) discard = true else onClose() }
    Dialog(onDismissRequest = ::close,properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BackHandler { close() }
        Surface(Modifier.fillMaxSize()) {
            ToolScaffold(if (exists) "Edit note" else "Create note",onBack = ::close,message = error,onMessageShown = { error = null },actions = {
                initial.origin?.takeIf { exists && (it.taskId != null || it.uri != null) }?.let { origin ->
                    IconButton(onClick = { if (title != initial.title || body != initial.body) error = "Save this note before opening its document." else { onClose();onOpenOrigin(origin) } }) { Icon(Icons.Outlined.Description,"Open source document") }
                }
                if (exists) IconButton(onClick = { deleting = true },enabled = !busy) { Icon(Icons.Outlined.Delete,"Delete note") }
                IconButton(enabled = body.isNotBlank() && !busy,onClick = {
                    busy = true;scope.launch { try { withContext(Dispatchers.IO) { app.notes.save(initial.copy(title = title,body = body)) };onClose() }
                    catch (_: Exception) { error = "Couldn't save this note. Check available storage and try again." } finally { busy = false } }
                }) { Icon(Icons.Outlined.Save,"Save note") }
            }) { padding ->
                Column(Modifier.fillMaxSize().padding(padding).padding(16.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    initial.origin?.let { Text(it.title + (it.page?.let { p -> " · Page ${p+1}" } ?: ""),style = MaterialTheme.typography.bodySmall) }
                    OutlinedTextField(title,{ title = it.take(120) },label = { Text("Title") },singleLine = true,enabled = !busy,modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(body,{ if (it.length <= 256_000) body = it else error = "This note is too long." },label = { Text("Note text") },enabled = !busy,modifier = Modifier.fillMaxWidth().weight(1f))
                }
            }
        }
        if (discard) AlertDialog(onDismissRequest = { discard = false },title = { Text("Discard changes?") },confirmButton = { TextButton(onClick = onClose) { Text("Discard") } },dismissButton = { TextButton(onClick = { discard = false }) { Text("Keep editing") } })
        if (deleting) AlertDialog(onDismissRequest = { deleting = false },title = { Text("Delete this note?") },text = { Text("The source document is kept.") },confirmButton = { TextButton(onClick = {
            deleting = false;scope.launch { try { withContext(Dispatchers.IO) { app.notes.delete(initial.id) };onClose() } catch (_: Exception) { error = "Couldn't delete this note. Try again." } }
        }) { Text("Delete") } },dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } })
    }
}
