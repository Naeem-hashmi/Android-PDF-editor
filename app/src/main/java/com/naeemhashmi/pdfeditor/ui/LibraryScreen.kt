package com.naeemhashmi.pdfeditor.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naeemhashmi.pdfeditor.core.ai.*
import com.naeemhashmi.pdfeditor.core.reader.ReaderStore
import com.naeemhashmi.pdfeditor.core.tasks.*
import com.naeemhashmi.pdfeditor.ui.common.ItemAction
import com.naeemhashmi.pdfeditor.ui.common.MenuIconButton
import com.naeemhashmi.pdfeditor.ui.components.CompactTabs
import com.naeemhashmi.pdfeditor.ui.components.swipeTabs
import java.io.File
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

internal val bookFields =
    listOf(
        "title",
        "author",
        "publisher",
        "year",
        "edition",
        "isbn",
        "translator",
        "language",
        "category",
        "description",
        "keywords",
    )

@Composable
private fun Fields(names: List<String>, values: MutableMap<String, String>) {
    names.forEach { name ->
        OutlinedTextField(
            values[name].orEmpty(),
            { values[name] = it },
            Modifier.fillMaxWidth(),
            minLines = if (name == "description") 4 else 1,
            label = {
                Text(if (name == "isbn") "ISBN" else name.replaceFirstChar { it.uppercase() })
            },
        )
    }
}

private fun Map<String, String>.payload() =
    JSONObject(filterValues { it.isNotBlank() }.mapValues { it.value.trim() })

internal fun libraryTabs(signedIn: Boolean) =
    linkedMapOf("public" to "Browse", "offline" to "Downloads").apply {
        if (signedIn) put("mine", "My uploads")
    }

@Composable
internal fun LibraryScreen(app: AppViewModel, open: (String) -> Unit) {
    val context = LocalContext.current
    val signedIn by LibraryApi.signedIn.collectAsStateWithLifecycle()
    val authMessage by LibraryApi.authMessage.collectAsStateWithLifecycle()
    val tasks by app.taskList.collectAsStateWithLifecycle()
    var mode by rememberSaveable { mutableStateOf("public") }
    var query by rememberSaveable { mutableStateOf("") }
    var offset by rememberSaveable { mutableIntStateOf(0) }
    var revision by remember { mutableIntStateOf(0) }
    var books by remember(mode, signedIn) { mutableStateOf(emptyList<LibraryBook>()) }
    var message by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var filtersOpen by remember { mutableStateOf(false) }
    val filters = remember { mutableStateMapOf<String, String>() }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = tasks.firstOrNull { it.id == selectedId }
    var failed by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var importId by rememberSaveable { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf("") }
    var language by rememberSaveable { mutableStateOf(app.settings.ocrLanguage.value) }
    val imported = tasks.firstOrNull { it.id == importId }
    val pickPdf =
        com.naeemhashmi.pdfeditor.ui.tools.rememberPdfPicker(false) { uris ->
            uris.firstOrNull()?.let { uri ->
                importing = true
                importError = ""
                importId = null
                scope.launch {
                    try {
                        importId = preparePdf(app, uri, language)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        importError = "PDF import failed. " + publishingError(e)
                    } finally {
                        importing = false
                    }
                }
            }
        }
    LaunchedEffect(imported?.id, imported?.status) {
        val completed = imported ?: return@LaunchedEffect
        if (!completed.status.isActive)
            withContext(Dispatchers.IO) {
                OcrDiagnostics.record(null, "Library · Offline OCR", completed.status.name, 0, "")
            }
    }
    if (deleting && signedIn)
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete library account?") },
            text = {
                Text(
                    "Permanently delete your sign-in, books, ratings and reports. Copies already downloaded by others will remain."
                )
            },
            confirmButton = {
                TextButton({
                    deleting = false
                    scope.launch {
                        try {
                            LibraryApi.rpc("library_delete_account", JSONObject())
                            LibraryApi.logout()
                            message = "Library account deleted."
                        } catch (_: Exception) {
                            message = "Deletion failed. Try again or contact support."
                        }
                    }
                }) {
                    Text("Delete permanently")
                }
            },
            dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } },
        )
    val prefix = if (com.naeemhashmi.pdfeditor.BuildConfig.DEBUG) "test-library-" else "library-"
    LaunchedEffect(mode, offset, revision, signedIn, query) {
        failed = false
        books = emptyList()
        if (!signedIn && mode !in listOf("public", "offline")) {
            mode = "public"
            return@LaunchedEffect
        }
        status = "Loading…"
        if (query.isNotBlank() && mode !in listOf("offline", "publish")) delay(350)
        try {
            books =
                when (mode) {
                    "offline" ->
                        withContext(Dispatchers.IO) {
                            app.tasks.repo.root
                                .listFiles()
                                .orEmpty()
                                .filter { it.name.startsWith(prefix) }
                                .mapNotNull { dir ->
                                    runCatching {
                                            LibraryBook(
                                                JSONObject(File(dir, "library.json").readText())
                                            )
                                        }
                                        .getOrNull()
                                }
                                .filter { it.label.contains(query.trim(), true) }
                                .sortedBy { it.label }
                        }
                    "publish" -> emptyList()
                    else -> LibraryApi.catalog(mode, query.trim(), offset, filters.payload())
                }
            status =
                when {
                    mode == "publish" -> ""
                    books.isNotEmpty() -> ""
                    mode == "offline" && query.isNotBlank() -> "No matching saved books."
                    mode == "offline" -> "No books saved on this device."
                    mode == "mine" && query.isBlank() && filters.isEmpty() ->
                        "You have not submitted any books yet."
                    else -> "No books found."
                }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
            status = "Could not load the library. Check your connection and retry."
        }
    }

    selected?.let { task ->
        PublishDialog(app, task, { selectedId = null }) {
            selectedId = null
            message = it
            query = ""
            filters.clear()
            mode = "mine"
            offset = 0
            revision++
        }
    }
    val modes = libraryTabs(signedIn)
    val secondary = mode !in modes
    var returnMode by rememberSaveable { mutableStateOf("public") }
    val choices = modes.keys.toList()
    val remote = mode !in listOf("offline", "publish")
    fun changeMode(next: String) {
        if (!secondary && next !in modes) returnMode = mode
        mode = next
        query = ""
        filters.clear()
        offset = 0
        message = ""
    }
    val back = { changeMode(returnMode.takeIf { it in modes } ?: "public") }
    androidx.activity.compose.BackHandler(
        enabled = secondary && selected == null && !filtersOpen && !deleting,
        onBack = back,
    )
    val login =
        ItemAction("Sign in with Google", Icons.AutoMirrored.Outlined.Login) {
            runCatching { LibraryApi.login(context) }
                .onFailure { message = "No browser available." }
        }
    val menu = buildList {
        if (!signedIn && mode != "public") add(login)
        if (signedIn && mode != "publish")
            add(ItemAction("Publish book", Icons.Outlined.Upload) { changeMode("publish") })
        if (signedIn && mode != "blocked")
            add(
                ItemAction("Blocked publishers", Icons.Outlined.PersonOff) { changeMode("blocked") }
            )
        add(ItemAction("Refresh", Icons.Outlined.Refresh) { revision++ })
        if (signedIn) {
            add(
                ItemAction("Sign out", Icons.AutoMirrored.Outlined.Logout) {
                    LibraryApi.logout()
                    changeMode("public")
                }
            )
            add(
                ItemAction("Delete library account", Icons.Outlined.DeleteForever, true) {
                    deleting = true
                }
            )
        }
    }
    if (filtersOpen) {
        val draft = remember { mutableStateMapOf<String, String>().apply { putAll(filters) } }
        val rating = draft["rating"].orEmpty()
        AlertDialog(
            onDismissRequest = { filtersOpen = false },
            title = { Text("Filter books") },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Fields(
                        listOf("author", "publisher", "year", "language", "category", "rating"),
                        draft,
                    )
                    Text("Rating is the minimum average, from 1 to 5.")
                    TextButton({ draft.clear() }) { Text("Clear filters") }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = rating.isBlank() || rating.toIntOrNull() in 1..5,
                    onClick = {
                        filters.clear()
                        filters.putAll(draft.filterValues { it.isNotBlank() })
                        offset = 0
                        filtersOpen = false
                        revision++
                    },
                ) {
                    Text("Apply")
                }
            },
            dismissButton = { TextButton({ filtersOpen = false }) { Text("Cancel") } },
        )
    }
    Scaffold(
        topBar = {
            key(mode) {
                LibraryHeader(
                    when (mode) {
                        "publish" -> "Publish book"
                        "blocked" -> "Blocked"
                        else -> "Library"
                    },
                    query,
                    {
                        query = it
                        offset = 0
                    },
                    when (mode) {
                        "offline" -> "Search saved books"
                        "publish" -> "Search OCR tasks"
                        else -> "Search books"
                    },
                    menu,
                ) {
                    if (remote)
                        MenuIconButton({ filtersOpen = true }) {
                            Icon(Icons.Outlined.FilterList, "Filter books")
                        }
                }
            }
        }
    ) { padding ->
        val listState = rememberLazyListState()
        LaunchedEffect(mode, query, offset) { listState.scrollToItem(0) }
        LazyColumn(
            Modifier.fillMaxSize()
                .padding(padding)
                .then(if (secondary) Modifier else Modifier.swipeTabs(choices, mode, ::changeMode)),
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                if (secondary) TextButton(back) { Text("Back to library") }
                else CompactTabs(choices, mode, ::changeMode) { modes.getValue(it) }
            }
            if (mode == "mine")
                item {
                    Text(
                        "Books you submitted, including those under review.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton({ changeMode("publish") }) {
                        Icon(Icons.Outlined.Upload, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Publish book")
                    }
                }
            if (mode == "offline" && books.isNotEmpty())
                item {
                    Text(
                        "Saved on this device for offline reading.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            if (mode == "blocked")
                item {
                    Text(
                        "Books from blocked publishers. Use More actions to unblock a publisher.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            if (!signedIn && mode == "public")
                item {
                    TextButton(login.run) {
                        Icon(login.icon, null)
                        Spacer(Modifier.width(8.dp))
                        Text(login.label)
                    }
                }
            if (filters.isNotEmpty())
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            filters.entries.joinToString(" · ") { "${it.key} ${it.value}" },
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        TextButton({
                            filters.clear()
                            offset = 0
                            revision++
                        }) {
                            Text("Reset")
                        }
                    }
                }
            if (authMessage.isNotBlank() || message.isNotBlank())
                item {
                    LibraryNotice(
                        listOf(authMessage, message).filter { it.isNotBlank() }.joinToString("\n")
                    )
                }
            if (status.isNotBlank())
                item {
                    if (status == "Loading…") LinearProgressIndicator(Modifier.fillMaxWidth())
                    else
                        LibraryNotice(
                            status,
                            Icons.Outlined.LocalLibrary,
                            if (failed) ({ revision++ }) else null,
                        )
                }
            if (mode == "publish") {
                if (query.isBlank())
                    item {
                        PublishSource(
                            language,
                            { language = it },
                            {
                                runCatching { pickPdf() }
                                    .onFailure {
                                        importError =
                                            "Cannot open the PDF picker. Check your file manager."
                                    }
                            },
                            importing,
                            importError,
                            imported,
                            { imported?.let { app.tasks.retry(it.id) } },
                            { imported?.let { open(it.id) } },
                            { selectedId = importId },
                        )
                    }
                val eligible =
                    tasks.filter {
                        (it.id != importId || query.isNotBlank()) &&
                            it.status == TaskStatus.DONE &&
                            it.spec is ExtractTextSpec &&
                            it.spec.title.contains(query.trim(), true)
                    }
                if (eligible.isEmpty())
                    item {
                        LibraryNotice(
                            if (query.isBlank())
                                "You can also finish an OCR task in Tools and select it here."
                            else "No matching tasks.",
                            Icons.Outlined.TaskAlt,
                        )
                    }
                else
                    item {
                        Text(
                            "Choose a completed OCR task",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                items(eligible, key = { it.id }) { task ->
                    val publish =
                        ItemAction("Publish book", Icons.Outlined.Upload) { selectedId = task.id }
                    LibraryRow(
                        task.spec.title,
                        "Completed OCR task",
                        Icons.Outlined.TaskAlt,
                        publish,
                        listOf(publish),
                    )
                }
            }
            items(books, key = { it.id }) { book ->
                BookCard(app, book, mode, signedIn, open) {
                    message = it
                    revision++
                }
            }
            if (remote) item { LibraryPages(offset, books.size) { offset = it } }
        }
    }
}

@Composable
internal fun BookCard(
    app: AppViewModel,
    book: LibraryBook,
    mode: String,
    signedIn: Boolean,
    open: (String) -> Unit,
    refresh: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var comparing by remember { mutableStateOf(false) }
    if (comparing) CompareVersionsDialog(book) { comparing = false }
    var expanded by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    val isAdmin by LibraryApi.admin.collectAsStateWithLifecycle()
    val dir = book.dir(app)
    var saved by remember(book) { mutableStateOf(File(dir, "library.json").exists()) }
    var update by remember(book) { mutableStateOf<LibraryBook?>(null) }
    val state = book.json.getString("state")
    var confirmAction by remember { mutableStateOf<String?>(null) }
    val detail = remember { mutableStateMapOf<String, String>() }
    fun launch(block: suspend () -> Unit) {
        job =
            scope.launch {
                try {
                    message = ""
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    message = e.message ?: "Try again."
                } finally {
                    job = null
                }
            }
    }
    fun act(op: String) = launch {
        LibraryApi.rpc(
            "library_action",
            JSONObject()
                .put("book", book.id)
                .put("op", op)
                .put("detail", detail[if (op == "rate") "review" else "reason"].orEmpty())
                .put("quality_score", detail["OCR quality"]?.toIntOrNull())
                .put("authenticity_score", detail["Content authenticity"]?.toIntOrNull()),
        )
        refresh("Saved.")
    }
    var reports by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf(false) }
    val title = book.meta.getString("title")
    val author = book.meta.getString("author")
    val votes = book.json.getInt("votes")
    val scores =
        if (votes == 0) ""
        else
            "OCR ${book.json.getDouble("quality")}/5 · Authenticity ${book.json.getDouble("authenticity")}/5"
    val info = ItemAction("Book details", Icons.Outlined.Info) { expanded = true }
    val read =
        if (saved)
            ItemAction("Read offline", Icons.AutoMirrored.Outlined.MenuBook) { open(book.localId) }
        else
            ItemAction("Read online", Icons.AutoMirrored.Outlined.MenuBook) {
                if (job == null)
                    launch {
                        withContext(Dispatchers.IO) { book.prepareOnline(dir) }
                        open(book.localId)
                    }
            }
    fun download(target: LibraryBook) = launch {
        downloading = true
        try {
            LibraryApi.download(app, target) { progress = it }
            if (target.id == book.id) {
                saved = true
                open(book.localId)
            } else refresh("New edition saved. Your previous copy is still available.")
        } finally {
            downloading = false
        }
    }
    val actions =
        buildList<ItemAction> {
            add(read)
            add(info)
            if (job != null) {
                if (downloading)
                    add(ItemAction("Pause download", Icons.Outlined.Pause) { job?.cancel() })
                return@buildList
            }
            if (!saved)
                add(
                    ItemAction(
                        if (progress > 0) "Resume download" else "Save offline",
                        Icons.Outlined.Download,
                    ) {
                        download(book)
                    }
                )
            if (mode == "offline") {
                val newer = update
                if (newer != null)
                    add(
                        ItemAction("Save newer edition", Icons.Outlined.SystemUpdateAlt) {
                            download(newer)
                        }
                    )
                else
                    add(
                        ItemAction("Check for updates", Icons.Outlined.Sync) {
                            launch {
                                val id =
                                    LibraryApi.rpc(
                                            "library_revision",
                                            JSONObject().put("previous_id", book.id),
                                        )
                                        .trim('"')
                                if (id.isNotBlank() && id != "null")
                                    update =
                                        LibraryApi.catalog(
                                                "public",
                                                "",
                                                0,
                                                JSONObject().put("id", id),
                                            )
                                            .firstOrNull()
                                message =
                                    if (update == null) "No newer edition found."
                                    else "New edition available in More actions."
                            }
                        }
                    )
            }
            fun action(
                op: String,
                label: String,
                icon: androidx.compose.ui.graphics.vector.ImageVector,
                destructive: Boolean = false,
            ) {
                add(
                    ItemAction(label, icon, destructive) {
                        detail.clear()
                        confirmAction = op
                    }
                )
            }
            if (mode == "admin" || (mode == "public" && isAdmin)) {
                if (!book.json.isNull("match_id"))
                    add(ItemAction("Compare versions", Icons.Outlined.Compare) { comparing = true })
                when (state) {
                    "pending" -> {
                        action("approve", "Approve book", Icons.Outlined.CheckCircle)
                        action("reject", "Reject book", Icons.Outlined.Cancel, true)
                    }
                    "published" -> action("suspend", "Suspend book", Icons.Outlined.Block, true)
                    "suspended" -> action("restore", "Restore book", Icons.Outlined.Restore)
                }
                add(
                    ItemAction("View reports", Icons.Outlined.Flag) {
                        launch {
                            val data =
                                JSONArray(
                                    LibraryApi.rpc(
                                        "library_reports",
                                        JSONObject().put("book_id", book.id),
                                    )
                                )
                            reports =
                                List(data.length()) { i ->
                                        val entry = data.getJSONObject(i)
                                        entry.getString("kind").replace('_', ' ') +
                                            " · " +
                                            entry.getString("reason")
                                    }
                                    .joinToString("\n\n")
                                    .ifBlank { "No reports." }
                        }
                    }
                )
            }
            if (signedIn && mode == "public")
                action("rate", "Rate book", Icons.Outlined.StarOutline)
            if (signedIn && mode in listOf("public", "blocked")) {
                val block = mode == "public"
                action(
                    "block",
                    if (block) "Block publisher" else "Unblock publisher",
                    if (block) Icons.Outlined.PersonOff else Icons.Outlined.PersonAdd,
                    block,
                )
                action("report_book", "Report book", Icons.Outlined.Report)
                action("report_user", "Report user", Icons.Outlined.Person)
                action("copyright", "Copyright complaint", Icons.Outlined.Copyright)
            }
            if (mode == "mine" && state != "removed")
                action("remove", "Remove publication", Icons.Outlined.DeleteForever, true)
            if (dir.exists()) action("delete", "Delete local copy", Icons.Outlined.Delete, true)
        }
    val statusText =
        buildList {
                if (mode == "mine" || mode == "admin")
                    add(state.replaceFirstChar { it.uppercase() })
                if (saved && mode != "offline") add("Saved offline")
                if (downloading) add("$progress / ${book.count} pages")
                else if (job != null) add("Working…")
                else if (progress > 0 && !saved) add("Paused · $progress / ${book.count}")
            }
            .joinToString(" · ")
    LibraryRow(
        title,
        "$author · ${book.count} pages" + if (scores.isBlank()) "" else "\n$scores",
        when {
            saved -> Icons.Outlined.OfflinePin
            state == "pending" -> Icons.Outlined.Schedule
            state == "suspended" -> Icons.Outlined.Block
            else -> Icons.AutoMirrored.Outlined.MenuBook
        },
        read,
        actions,
        statusText,
        if (downloading) progress.toFloat() / book.count.coerceAtLeast(1) else null,
        preview = book.meta.optString("description").trim().replace(Regex("\\s+"), " "),
    )
    if (message.isNotBlank()) LibraryNotice(message)
    if (expanded)
        InfoDialog("Book details", { expanded = false }, read) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text("Author · $author")
            Text(
                "About this book",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                book.meta.optString("description").trim().ifBlank {
                    "The publisher has not provided a description."
                }
            )
            bookFields
                .filterNot { it in listOf("title", "author", "description") }
                .forEach { field ->
                    book.meta
                        .optString(field)
                        .takeIf { it.isNotBlank() }
                        ?.let {
                            Text(
                                (if (field == "isbn") "ISBN"
                                else field.replaceFirstChar { c -> c.uppercase() }) + " · " + it
                            )
                        }
                }
            Text("${book.count} pages")
            if (scores.isNotBlank()) Text("$scores · $votes ratings")
            if (mode == "admin" || mode == "mine") {
                Text(state.replaceFirstChar { it.uppercase() })
                if (!book.json.isNull("reason")) Text(book.json.getString("reason"))
            }
        }
    reports?.let { InfoDialog("Reports for $title", { reports = null }) { Text(it) } }
    confirmAction?.let { op ->
        val label =
            when (op) {
                "delete" -> "Delete local copy"
                "remove" -> "Remove publication"
                "rate" -> "Rate book"
                "block" -> if (mode == "public") "Block publisher" else "Unblock publisher"
                "copyright" -> "Copyright complaint"
                else -> op.replace('_', ' ').replaceFirstChar { it.uppercase() }
            }
        val reasonRequired = op in listOf("report_book", "report_user", "copyright", "reject")
        val categories = listOf("OCR quality", "Content authenticity")
        val valid =
            when {
                reasonRequired -> !detail["reason"].isNullOrBlank()
                op == "rate" -> categories.all { !detail[it].isNullOrBlank() }
                else -> true
            }
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            properties =
                androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier.padding(horizontal = 16.dp).widthIn(max = 560.dp).fillMaxWidth(),
            title = { Text(label) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(book.label)
                    if (op == "delete")
                        Text("Your local copy and edits will be deleted. Notes will remain.")
                    if (op == "remove")
                        Text("This book will no longer be available in the public library.")
                    if (op == "rate") {
                        categories.forEach { category ->
                            Text(category, Modifier.semantics { heading() })
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()).selectableGroup()
                            ) {
                                (1..5).forEach { value ->
                                    val selected = detail[category] == "$value"
                                    Box(
                                        Modifier.size(48.dp)
                                            .selectable(
                                                selected,
                                                role = Role.RadioButton,
                                                onClick = { detail[category] = "$value" },
                                            )
                                            .semantics {
                                                contentDescription = "$category, $value out of 5"
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            if (value <= (detail[category]?.toIntOrNull() ?: 0))
                                                Icons.Outlined.Star
                                            else Icons.Outlined.StarOutline,
                                            null,
                                        )
                                    }
                                }
                            }
                        }
                        OutlinedTextField(
                            detail["review"].orEmpty(),
                            { detail["review"] = it.take(1000) },
                            label = { Text("Review (optional)") },
                            supportingText = { Text("Visible to moderators") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (reasonRequired)
                        OutlinedTextField(
                            detail["reason"].orEmpty(),
                            { detail["reason"] = it.take(1000) },
                            label = { Text("Reason") },
                        )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = valid,
                    onClick = {
                        confirmAction = null
                        when (op) {
                            "delete" ->
                                launch {
                                    check(withContext(Dispatchers.IO) { dir.deleteRecursively() })
                                    saved = false
                                    progress = 0
                                    refresh("Local copy deleted.")
                                }
                            "block" ->
                                launch {
                                    LibraryApi.rpc(
                                        "library_block",
                                        JSONObject()
                                            .put("book", book.id)
                                            .put("blocked", mode == "public"),
                                    )
                                    refresh(
                                        if (mode == "public") "Publisher blocked."
                                        else "Publisher unblocked."
                                    )
                                }
                            else -> act(op)
                        }
                    },
                ) {
                    Text(if (op == "rate") "Save rating" else "Confirm")
                }
            },
            dismissButton = { TextButton({ confirmAction = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PublishDialog(
    app: AppViewModel,
    task: TaskRecord,
    close: () -> Unit,
    done: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val values =
        rememberSaveable(
            task.id,
            saver =
                androidx.compose.runtime.saveable.mapSaver(
                    save = { it.toMap() },
                    restore = { saved ->
                        mutableStateMapOf<String, String>().apply {
                            saved.forEach { (k, v) -> put(k, v as String) }
                        }
                    },
                ),
        ) {
            mutableStateMapOf<String, String>()
        }
    var pages by remember { mutableStateOf(emptyList<String>()) }
    var confirmed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var requestPending by rememberSaveable(task.id) { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableIntStateOf(0) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var stage by remember { mutableStateOf("Checking OCR pages…") }
    var reasonRequired by rememberSaveable(task.id) { mutableStateOf(false) }
    LaunchedEffect(task.id, attempt) {
        loading = true
        message =
            if (requestPending) "Upload interrupted. Check My uploads before retrying." else ""
        requestPending = false
        progress = null
        try {
            pages =
                withContext(Dispatchers.IO) {
                    publicationStep("Prepare pages") {
                        val job = coroutineContext.job
                        ReaderStore(app.tasks.repo.dir(task.id)).publishablePages { n, total ->
                            job.ensureActive()
                            if (n == 1 || n == total || n % maxOf(1, total / 50) == 0) {
                                progress = n.toFloat() / total
                                stage = "Checking page $n of $total"
                            }
                        }
                    }
                }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            message = publishingError(e)
        } finally {
            loading = false
            progress = null
        }
    }
    val context = LocalContext.current
    val config = remember { AiPreferences(context).activeConfig() }
    var analyzing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf<BookDraft?>(null) }
    var aiMessage by remember { mutableStateOf("") }
    val blanks = remember(pages) { pages.indices.filter { pages[it].isBlank() }.map { it + 1 } }
    val scroll = rememberScrollState()
    LaunchedEffect(message, aiMessage, draft) {
        if (message.isNotBlank() || aiMessage.isNotBlank() || draft != null) scroll.scrollTo(0)
    }
    val working = loading || analyzing || busy
    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        title = { Text("Publish book") },
        text = {
            if (working) PublicationProgress(stage, progress)
            else
                Column(
                    Modifier.verticalScroll(scroll),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (message.isNotBlank()) LibraryNotice(message)
                    if (pages.isEmpty()) {
                        TextButton({ attempt++ }) { Text("Retry page check") }
                    } else {
                        LibraryNotice(aiMessage)
                        Text(
                            "${pages.size} pages · Only text, corrections and metadata will be shared publicly."
                        )
                        Text(
                            "Check the title page and imprint. Distinguish the author from the translator or editor. Write a short introduction in Description.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (config == null)
                            Text(
                                "Optional book suggestions require a tested model enabled in AI OCR settings.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        else {
                            Text(
                                "Optional AI summary and book details use the corrected text from pages 1–${minOf(10,pages.size)} only. Send this text to " +
                                    config.provider.label +
                                    ". Charges may apply. Check the credit against the original. AI cannot certify authorship or rights.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            TextButton(
                                enabled = !busy && !analyzing && pages.isNotEmpty(),
                                onClick = {
                                    stage =
                                        "Preparing the first ${minOf(10,pages.size)} pages for " +
                                            config.provider.label +
                                            "…"
                                    progress = null
                                    analyzing = true
                                    message = ""
                                    aiMessage = ""
                                    draft = null
                                    scope.launch {
                                        try {
                                            draft =
                                                withContext(Dispatchers.IO) {
                                                    publicationStep(
                                                        "AI book summary · first ${minOf(10,pages.size)} pages",
                                                        config.provider,
                                                    ) {
                                                        if (
                                                            !RecognitionModels.usable(
                                                                context,
                                                                config,
                                                            )
                                                        )
                                                            throw PublishProblem(
                                                                "model_setup",
                                                                "Test your current API key and model in AI OCR settings, then retry.",
                                                            )
                                                        val key =
                                                            ProviderKeyVault(context)
                                                                .read(config.provider)
                                                                ?: throw PublishProblem(
                                                                    "missing_key",
                                                                    "Save your API key in AI OCR settings.",
                                                                )
                                                        stage =
                                                            "Waiting for " +
                                                                config.provider.label +
                                                                " to summarize the opening pages and extract book details…"
                                                        suggestBook(config, key, pages)
                                                    }
                                                }
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            aiMessage =
                                                "AI suggestions failed. " + publishingError(e)
                                        } finally {
                                            analyzing = false
                                        }
                                    }
                                },
                            ) {
                                Text(
                                    if (analyzing) "Checking credits…"
                                    else "Generate summary and book details"
                                )
                            }
                            draft?.let { result ->
                                Text("Review suggestions", Modifier.semantics { heading() })
                                Text(result.evidence)
                                if (result.concerns.isNotBlank()) Text(result.concerns)
                                result.suggestions.forEach { (name, value) ->
                                    Text(name.replaceFirstChar { it.uppercase() } + " · " + value)
                                }
                                if (result.suggestions.isNotEmpty())
                                    TextButton({
                                        result.suggestions.forEach { (name, value) ->
                                            if (values[name].isNullOrBlank()) values[name] = value
                                        }
                                        confirmed = false
                                        draft = null
                                        aiMessage =
                                            "Blank fields filled. Verify the details before publishing."
                                    }) {
                                        Text("Fill empty fields")
                                    }
                                TextButton({ draft = null }) { Text("Discard suggestions") }
                            }
                        }
                        Fields(bookFields + "reason", values)
                        if (blanks.isNotEmpty()) Text("Blank pages: " + blanks.joinToString())
                        Row(
                            Modifier.toggleable(confirmed, role = Role.Checkbox) { confirmed = it }
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(confirmed, null)
                            Text(
                                "I have publishing rights and verified all pages, including blanks and corrections."
                            )
                        }
                    }
                }
        },
        confirmButton = {
            Button(
                enabled = !working && pages.isNotEmpty(),
                onClick = submit@{
                        val problem =
                            publicationValidation(values, confirmed, draft != null, reasonRequired)
                        if (problem != null) {
                            message = problem
                            scope.launch { scroll.scrollTo(0) }
                            return@submit
                        }
                        val meta = (values - "reason").payload()
                        val reason = values["reason"].orEmpty()
                        busy = true
                        requestPending = true
                        stage = "Preparing ${pages.size} pages for upload…"
                        progress = null
                        message = ""
                        scope.launch {
                            try {
                                val result =
                                    withContext(Dispatchers.IO) {
                                        publicationStep("Publish book · ${pages.size} pages") {
                                            if (
                                                app.tasks.repo.get(task.id)?.status !=
                                                    TaskStatus.DONE
                                            )
                                                throw PublishProblem(
                                                    "task_unavailable",
                                                    "The OCR task is no longer complete. Check Tasks.",
                                                )
                                            val payload =
                                                JSONObject()
                                                    .put("meta", meta)
                                                    .put("content", JSONArray(pages))
                                                    .put("blank_pages", JSONArray(blanks))
                                                    .put("justification", reason)
                                            stage = "Connecting to the library…"
                                            publicationResult(
                                                LibraryApi.rpc("publish_book", payload) {
                                                    sent,
                                                    total ->
                                                    if (sent < total) {
                                                        progress = sent.toFloat() / total
                                                        stage =
                                                            "Uploading book · ${sent*100L/total}%"
                                                    } else {
                                                        progress = null
                                                        stage =
                                                            "Upload sent. Checking for duplicates and saving the book…"
                                                    }
                                                }
                                            )
                                        }
                                    }
                                requestPending = false
                                done(result)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                if (e is PublishProblem && e.kind == "reason_required")
                                    reasonRequired = true
                                requestPending = false
                                message = publishingError(e, true)
                            } finally {
                                busy = false
                                progress = null
                            }
                        }
                    },
            ) {
                Text(if (busy) "Publishing…" else "Publish")
            }
        },
        dismissButton = { TextButton(close, enabled = !busy) { Text("Cancel") } },
    )
}

@Composable
private fun CompareVersionsDialog(book: LibraryBook, close: () -> Unit) {
    var index by rememberSaveable(book.id) { mutableIntStateOf(0) }
    var retry by remember { mutableIntStateOf(0) }
    var text by remember { mutableStateOf("") }
    var original by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(index, retry) {
        loading = true
        failed = false
        original = ""
        try {
            text = LibraryApi.page(book.id, index)
            original =
                try {
                    LibraryApi.page(book.json.getString("match_id"), index)
                } catch (_: org.json.JSONException) {
                    "No corresponding page."
                }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Page ${index+1} of ${book.count}") },
        text = {
            key(index) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    when {
                        loading -> Text("Loading page…")
                        failed -> TextButton({ retry++ }) { Text("Could not read page. Retry") }
                        else -> {
                            Text("Submitted version", Modifier.semantics { heading() })
                            Text(text.ifBlank { "Blank page" })
                            HorizontalDivider(Modifier.padding(vertical = 12.dp))
                            Text("Original", Modifier.semantics { heading() })
                            Text(original.ifBlank { "Blank page" })
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ index-- }, enabled = index > 0) { Text("Previous") }
            TextButton({ index++ }, enabled = index + 1 < book.count) { Text("Next") }
        },
        dismissButton = { TextButton(close) { Text("Close") } },
    )
}
