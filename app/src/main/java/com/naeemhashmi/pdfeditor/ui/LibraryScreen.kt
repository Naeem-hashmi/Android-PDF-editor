package com.naeemhashmi.pdfeditor.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naeemhashmi.pdfeditor.core.reader.ReaderStore
import com.naeemhashmi.pdfeditor.core.tasks.*
import java.io.File
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

private val fields =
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
            label = {
                Text(if (name == "isbn") "ISBN" else name.replaceFirstChar { it.uppercase() })
            },
        )
    }
}

private fun Map<String, String>.payload() =
    JSONObject(filterValues { it.isNotBlank() }.mapValues { it.value.trim() })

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
    var books by remember { mutableStateOf(emptyList<LibraryBook>()) }
    var message by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var filtersOpen by remember { mutableStateOf(false) }
    val filters = remember { mutableStateMapOf<String, String>() }
    var selected by remember { mutableStateOf<TaskRecord?>(null) }
    val isAdmin by LibraryApi.admin.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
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
    LaunchedEffect(mode, offset, revision, signedIn) {
        books = emptyList()
        if (!signedIn && mode !in listOf("public", "offline")) {
            mode = "public"
            return@LaunchedEffect
        }
        status = "Loading…"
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
                                .sortedBy { it.label }
                        }
                    "publish" -> emptyList()
                    else -> LibraryApi.catalog(mode, query.trim(), offset, filters.payload())
                }
            status =
                when {
                    mode == "publish" -> "Choose a completed OCR task."
                    books.isNotEmpty() -> ""
                    mode == "offline" -> "No books saved on this device."
                    else -> "No books found."
                }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            status = "Could not load the library. Check your connection and retry."
        }
    }

    selected?.let { task ->
        PublishDialog(app, task, { selected = null }) {
            selected = null
            message = it
            mode = "mine"
            offset = 0
            revision++
        }
    }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Library",
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                )
                TextButton(
                    onClick = {
                        if (signedIn) LibraryApi.logout()
                        else
                            runCatching { LibraryApi.login(context) }
                                .onFailure { message = "No browser available." }
                    }
                ) {
                    Text(if (signedIn) "Sign out" else "Sign in with Google")
                }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val modes = linkedMapOf("public" to "Browse", "offline" to "Offline")
                if (signedIn)
                    modes.putAll(
                        mapOf("publish" to "Publish", "mine" to "My books", "blocked" to "Blocked")
                    )
                if (isAdmin) modes["admin"] = "Admin"
                modes.forEach { (key, label) ->
                    FilterChip(
                        mode == key,
                        {
                            mode = key
                            offset = 0
                            query = ""
                            filters.clear()
                            message = ""
                            revision++
                        },
                        { Text(label) },
                    )
                }
            }
            if (mode !in listOf("offline", "publish")) {
                OutlinedTextField(
                    query,
                    { query = it },
                    Modifier.fillMaxWidth(),
                    label = { Text("Title, author or keyword") },
                    singleLine = true,
                )
                if (filtersOpen)
                    Fields(
                        listOf("author", "publisher", "year", "language", "category", "rating"),
                        filters,
                    )
                Row {
                    TextButton({ filtersOpen = !filtersOpen }) { Text("Filters") }
                    Button({
                        offset = 0
                        revision++
                    }) {
                        Text("Search")
                    }
                    TextButton({ revision++ }) { Text("Retry") }
                }
            }
            if (mode == "mine" && signedIn)
                TextButton({ deleting = true }) { Text("Delete library account") }
            listOf(authMessage, message, status).filter { it.isNotEmpty() }.forEach { Text(it) }
        }
        if (mode == "publish") {
            val eligible =
                tasks.filter { it.status == TaskStatus.DONE && it.spec is ExtractTextSpec }
            if (eligible.isEmpty()) item { Text("Use Tools → Recognize text (OCR) first.") }
            items(eligible, key = { it.id }) { task ->
                OutlinedButton({ selected = task }) { Text(task.spec.title) }
            }
        }
        items(books, key = { it.id }) { book ->
            BookCard(app, book, mode, signedIn, open) {
                message = it
                revision++
            }
        }
        if (mode !in listOf("publish", "offline"))
            item {
                Row {
                    if (offset > 0) TextButton({ offset -= 30 }) { Text("Previous") }
                    if (books.size == 30) TextButton({ offset += 30 }) { Text("Next") }
                }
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
    var online by remember { mutableStateOf<Boolean?>(null) }
    online?.let { compare -> OnlineReader(book, compare) { online = null } }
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
                .put(
                    "detail",
                    detail[
                            when (op) {
                                "limit" -> "daily limit"
                                "rate" -> "review"
                                else -> "reason"
                            }]
                        .orEmpty(),
                )
                .put("quality_score", detail["OCR quality"]?.toIntOrNull())
                .put("authenticity_score", detail["Content authenticity"]?.toIntOrNull()),
        )
        refresh("Saved.")
    }
    confirmAction?.let { op ->
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            title = { Text(if (op == "delete") "Delete downloaded book?" else "Confirm $op?") },
            text = {
                Text(
                    if (op == "delete")
                        "Your local copy and edits will be deleted. Notes will remain."
                    else book.label
                )
            },
            confirmButton = {
                TextButton({
                    confirmAction = null
                    if (op == "delete")
                        launch {
                            check(withContext(Dispatchers.IO) { dir.deleteRecursively() })
                            saved = false
                            refresh("Local copy deleted.")
                        }
                    else act(op)
                }) {
                    Text("Confirm")
                }
            },
            dismissButton = { TextButton({ confirmAction = null }) { Text("Cancel") } },
        )
    }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                book.meta.getString("title"),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(book.meta.getString("author") + " · " + book.count + " pages")
            if (book.json.getInt("votes") > 0)
                Text(
                    "OCR ${book.json.getDouble("quality")}/5 · Authenticity ${book.json.getDouble("authenticity")}/5"
                )
            if (mode == "mine" || mode == "admin")
                Text(state + " " + book.json.optString("reason", ""))
            if (message.isNotEmpty()) Text(message)
            if (job != null) {
                Text("$progress / ${book.count}")
                TextButton({ job?.cancel() }) { Text("Pause") }
            } else {
                if (!saved) TextButton({ online = false }) { Text("Read online") }
                if (saved) Button({ open(book.localId) }) { Text("Read") }
                else
                    Button({
                        launch {
                            LibraryApi.download(app, book) { progress = it }
                            saved = true
                            open(book.localId)
                        }
                    }) {
                        Text(if (progress > 0) "Resume" else "Save offline & read")
                    }
                TextButton({ expanded = !expanded }) {
                    Text(if (expanded) "Less" else "Details & actions")
                }
                if (expanded) {
                    fields.drop(2).forEach { field ->
                        book.meta
                            .optString(field)
                            .takeIf { it.isNotBlank() }
                            ?.let { Text("$field · $it") }
                    }
                    if (mode == "offline") {
                        val newer = update
                        if (newer == null)
                            TextButton({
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
                                    if (update == null) message = "No newer edition found."
                                }
                            }) {
                                Text("Check for updates")
                            }
                        else
                            Button({
                                launch {
                                    LibraryApi.download(app, newer) { progress = it }
                                    refresh(
                                        "New edition saved. Your previous copy is still available."
                                    )
                                }
                            }) {
                                Text("Save newer edition")
                            }
                    }
                    if (isAdmin && mode == "public") {
                        Text("Administrator", Modifier.semantics { heading() })
                        OutlinedButton({ confirmAction = "suspend" }) { Text("Suspend book") }
                    }
                    if (mode == "admin" || (mode == "public" && isAdmin))
                        TextButton({
                            launch {
                                val reports =
                                    JSONArray(
                                        LibraryApi.rpc(
                                            "library_reports",
                                            JSONObject().put("book_id", book.id),
                                        )
                                    )
                                message =
                                    List(reports.length()) {
                                            val entry = reports.getJSONObject(it)
                                            entry.getString("kind") +
                                                " · " +
                                                entry.getString("reason")
                                        }
                                        .joinToString("\n")
                                        .ifBlank { "No reports." }
                            }
                        }) {
                            Text("View reports")
                        }
                    if (dir.exists())
                        TextButton({ confirmAction = "delete" }) { Text("Delete local copy") }
                    if (signedIn && mode == "public") {
                        listOf("OCR quality", "Content authenticity").forEach { field ->
                            Text(field)
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                (1..5).forEach { n ->
                                    FilterChip(
                                        detail[field] == "$n",
                                        { detail[field] = "$n" },
                                        { Text("$n ★") },
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            detail["review"].orEmpty(),
                            { detail["review"] = it.take(1000) },
                            label = { Text("Review for moderators (optional)") },
                        )
                        Button(
                            { act("rate") },
                            enabled =
                                detail.keys.containsAll(
                                    listOf("OCR quality", "Content authenticity")
                                ),
                        ) {
                            Text("Save rating")
                        }
                    }
                    if (signedIn && mode != "offline") {
                        if (mode == "public" || mode == "blocked")
                            TextButton({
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
                            }) {
                                Text(
                                    if (mode == "public") "Block publisher" else "Unblock publisher"
                                )
                            }
                        Fields(
                            if (mode == "admin" && state != "pending") listOf("daily limit")
                            else listOf("reason"),
                            detail,
                        )
                        val actions =
                            when (mode) {
                                "mine" -> listOf("remove")
                                "admin" ->
                                    when (state) {
                                        "pending" -> listOf("approve", "reject")
                                        "suspended" -> listOf("restore")
                                        "published" -> listOf("suspend")
                                        else -> emptyList()
                                    } + (if (state == "pending") emptyList() else listOf("limit"))
                                else -> listOf("report_book", "report_user", "copyright")
                            }
                        if (mode == "admin" && !book.json.isNull("match_id"))
                            TextButton({ online = true }) { Text("Compare versions") }
                        actions.forEach { op ->
                            TextButton({ confirmAction = op }) {
                                Text(
                                    if (op == "limit") "Set daily limit"
                                    else op.replace('_', ' ').replaceFirstChar { it.uppercase() }
                                )
                            }
                        }
                    }
                }
            }
        }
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
    val values = remember { mutableStateMapOf<String, String>() }
    var pages by remember { mutableStateOf(emptyList<String>()) }
    var confirmed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    LaunchedEffect(task.id) {
        try {
            pages =
                withContext(Dispatchers.IO) {
                    ReaderStore(app.tasks.repo.dir(task.id)).publishablePages()
                }
        } catch (e: Exception) {
            message = e.message.orEmpty()
        }
    }
    val blanks = remember(pages) { pages.indices.filter { pages[it].isBlank() }.map { it + 1 } }
    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        title = { Text("Publish book") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "${pages.size} pages · Only text, corrections and metadata will be shared publicly."
                )
                Fields(fields + "reason", values)
                if (blanks.isNotEmpty()) Text("Blank pages: " + blanks.joinToString())
                Row {
                    Checkbox(confirmed, { confirmed = it })
                    Text(
                        "I have publishing rights and verified all pages, including blanks and corrections."
                    )
                }
                Text(message)
            }
        },
        confirmButton = {
            Button(
                enabled =
                    confirmed &&
                        !busy &&
                        pages.isNotEmpty() &&
                        !values["author"].isNullOrBlank() &&
                        !values["title"].isNullOrBlank(),
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            check(app.tasks.repo.get(task.id)?.status == TaskStatus.DONE)
                            val result =
                                LibraryApi.rpc(
                                    "publish_book",
                                    JSONObject()
                                        .put("meta", (values - "reason").payload())
                                        .put("content", JSONArray(pages))
                                        .put("blank_pages", JSONArray(blanks))
                                        .put("justification", values["reason"].orEmpty()),
                                )
                            when (result.trim('"')) {
                                "published" -> done("Book published.")
                                "pending" -> done("Submitted for admin review.")
                                else ->
                                    message =
                                        "Possible duplicate. Explain why this edition should be published in Reason."
                            }
                        } catch (e: Exception) {
                            message = e.message.orEmpty()
                        } finally {
                            busy = false
                        }
                    }
                },
            ) {
                Text("Publish")
            }
        },
        dismissButton = { TextButton(close, enabled = !busy) { Text("Cancel") } },
    )
}

@Composable
private fun OnlineReader(book: LibraryBook, compare: Boolean, close: () -> Unit) {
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
            if (compare) {
                original =
                    try {
                        LibraryApi.page(book.json.getString("match_id"), index)
                    } catch (_: org.json.JSONException) {
                        "No corresponding page."
                    }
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
                            if (compare) Text("Submitted version", Modifier.semantics { heading() })
                            Text(text.ifBlank { "Blank page" })
                            if (compare) {
                                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                                Text("Original", Modifier.semantics { heading() })
                                Text(original.ifBlank { "Blank page" })
                            }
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
