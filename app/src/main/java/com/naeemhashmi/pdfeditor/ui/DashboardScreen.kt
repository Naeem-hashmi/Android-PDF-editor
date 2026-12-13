package com.naeemhashmi.pdfeditor.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.ui.common.ItemAction
import com.naeemhashmi.pdfeditor.ui.components.CompactTabs
import com.naeemhashmi.pdfeditor.ui.components.FilterGroup
import com.naeemhashmi.pdfeditor.ui.components.FilterMenuButton
import com.naeemhashmi.pdfeditor.ui.components.FilterOption
import com.naeemhashmi.pdfeditor.ui.components.swipeTabs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

internal enum class DashboardSection {
    Books,
    Users,
    Reports,
    Reviews,
}

internal fun moderationAction(section: DashboardSection, flagged: Boolean): String =
    when (section) {
        DashboardSection.Users -> if (flagged) "restore_user" else "suspend_user"
        DashboardSection.Reports -> if (flagged) "reopen" else "resolve"
        DashboardSection.Reviews -> if (flagged) "restore_review" else "hide_review"
        DashboardSection.Books -> error("Use book actions")
    }

private fun actionLabel(op: String) = op.replace('_', ' ').replaceFirstChar { it.uppercase() }

@Composable
internal fun DashboardScreen(app: AppViewModel, open: (String) -> Unit) {
    var section by rememberSaveable { mutableStateOf(DashboardSection.Books) }
    var state by rememberSaveable { mutableStateOf("All") }
    var query by rememberSaveable { mutableStateOf("") }

    var offset by rememberSaveable { mutableIntStateOf(0) }
    var refresh by remember { mutableIntStateOf(0) }
    var bookId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    val books = section == DashboardSection.Books
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun switchTo(next: DashboardSection, id: String? = null) {
        section = next
        state = "All"
        bookId = id

        query = ""
        offset = 0
        message = ""
        refresh++
    }

    confirm?.let { row ->
        val op = moderationAction(section, row.getBoolean("flagged"))
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!busy) confirm = null },
            title = { Text(actionLabel(op)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(row.getString("label"))
                    if (op == "suspend_user")
                        Text(
                            "Stops new publications, reports and ratings. Existing books stay visible until suspended separately."
                        )
                    OutlinedTextField(
                        note,
                        { note = it.take(500) },
                        label = { Text("Reason or resolution") },
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !busy && note.isNotBlank(),
                    onClick = {
                        busy = true
                        scope.launch {
                            try {
                                LibraryApi.rpc(
                                    "dashboard_action",
                                    JSONObject()
                                        .put("target", row.getString("id"))
                                        .put("op", op)
                                        .put("note", note.trim()),
                                )
                                message = "Saved."
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                message = e.message ?: "Could not save. Try again."
                            } finally {
                                busy = false
                                confirm = null
                                refresh++
                            }
                        }
                    },
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { confirm = null }) { Text("Cancel") }
            },
        )
    }

    var limitFor by remember { mutableStateOf<String?>(null) }
    var rows by remember(section) { mutableStateOf(emptyList<JSONObject>()) }
    var status by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    LaunchedEffect(section, state, query, offset, refresh, bookId) {
        failed = false
        rows = emptyList()
        status = "Loading…"
        listState.scrollToItem(0)
        if (query.isNotBlank()) delay(350)
        val search = query.trim()
        try {
            rows =
                if (books) {
                    val filters = JSONObject()
                    if (state != "All") filters.put("state", state.lowercase())
                    bookId?.let { filters.put("id", it) }
                    LibraryApi.catalog("admin", search, offset, filters).map { it.json }
                } else {
                    val data =
                        JSONArray(
                            LibraryApi.rpc(
                                "dashboard_rows",
                                JSONObject()
                                    .put("section", section.name)
                                    .put("search", search)
                                    .put("start_at", offset),
                            )
                        )
                    List(data.length()) { data.getJSONObject(it) }
                }
            status = if (rows.isEmpty()) "No matching " + section.name.lowercase() + "." else ""
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
            status = "Could not load this section. Refresh to try again."
        }
    }
    limitFor?.let { id ->
        var value by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { limitFor = null },
            title = { Text("Daily publication limit") },
            text = {
                OutlinedTextField(
                    value,
                    { value = it.filter(Char::isDigit).take(3) },
                    label = { Text("Books per user (1–100)") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = value.toIntOrNull() in 1..100,
                    onClick = {
                        limitFor = null
                        scope.launch {
                            try {
                                LibraryApi.rpc(
                                    "library_action",
                                    JSONObject()
                                        .put("op", "limit")
                                        .put("book", id)
                                        .put("detail", value),
                                )
                                message = "Daily limit saved."
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                message = "Unable to set daily limit."
                            }
                        }
                    },
                ) {
                    Text("Save")
                }
            },
            dismissButton = { TextButton({ limitFor = null }) { Text("Cancel") } },
        )
    }
    val menu = buildList {
        add(
            ItemAction("Refresh", Icons.Outlined.Refresh) {
                message = ""
                refresh++
            }
        )
        if (books && rows.isNotEmpty())
            add(
                ItemAction("Daily publication limit", Icons.Outlined.Tune) {
                    limitFor = rows.first().getString("id")
                }
            )
    }
    val states = listOf("All", "Pending", "Published", "Suspended", "Rejected")
    val select: (DashboardSection) -> Unit = { switchTo(it) }
    Scaffold(
        topBar = {
            key(section) {
                LibraryHeader(
                    "Dashboard",
                    query,
                    {
                        query = it
                        offset = 0
                        bookId = null
                    },
                    "Search " + section.name.lowercase(),
                    menu,
                ) {
                    if (books)
                        FilterMenuButton(
                            listOf(
                                FilterGroup(
                                    "Publication status",
                                    states.map { option ->
                                        FilterOption(option, state == option) {
                                            state = option
                                            offset = 0
                                            bookId = null
                                        }
                                    },
                                )
                            ),
                            state != "All",
                            "Filter books",
                        )
                }
            }
        }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize()
                .padding(padding)
                .swipeTabs(DashboardSection.entries, section, select),
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { CompactTabs(DashboardSection.entries, section, select) { it.name } }
            if (books && (state != "All" || bookId != null))
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (bookId != null) "Selected book" else "$state books",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        TextButton({ switchTo(DashboardSection.Books) }) { Text("Show all") }
                    }
                }
            if (message.isNotBlank()) item { LibraryNotice(message) }
            if (status.isNotBlank())
                item {
                    if (status == "Loading…") LinearProgressIndicator(Modifier.fillMaxWidth())
                    else
                        LibraryNotice(status, section.icon(), if (failed) ({ refresh++ }) else null)
                }
            items(rows, key = { section.name + it.getString("id") }) { row ->
                if (books)
                    BookCard(app, LibraryBook(row), "admin", true, open) {
                        message = it
                        refresh++
                    }
                else
                    ModerationRow(
                        section,
                        row,
                        { confirm = row },
                        { switchTo(DashboardSection.Books, row.getString("book")) },
                    )
            }
            item { LibraryPages(offset, rows.size) { offset = it } }
        }
    }
}

private fun DashboardSection.icon() =
    when (this) {
        DashboardSection.Users -> Icons.Outlined.Person
        DashboardSection.Reports -> Icons.Outlined.Flag
        DashboardSection.Reviews -> Icons.Outlined.RateReview
        DashboardSection.Books -> Icons.Outlined.LocalLibrary
    }

@Composable
internal fun ModerationRow(
    section: DashboardSection,
    row: JSONObject,
    act: () -> Unit,
    openBook: () -> Unit,
) {
    val flagged = row.getBoolean("flagged")
    val title = row.getString("label")
    var show by remember { mutableStateOf(false) }
    val status =
        when (section) {
            DashboardSection.Users -> if (flagged) "Suspended" else "Active"
            DashboardSection.Reports -> if (flagged) "Resolved" else "Open"
            DashboardSection.Reviews -> if (flagged) "Hidden" else "Included in ratings"
            else -> ""
        }
    val subtitle =
        when (section) {
            DashboardSection.Users ->
                "${row.getInt("books")} books · ${row.getInt("reviews")} ratings"
            DashboardSection.Reports ->
                row.getString("kind").replace('_', ' ').replaceFirstChar { it.uppercase() } +
                    " · " +
                    row.getString("created").take(10)
            DashboardSection.Reviews ->
                "OCR ${row.getInt("quality")}/5 · Authenticity ${row.getInt("authenticity")}/5"
            else -> ""
        }
    val details = ItemAction("View details", Icons.Outlined.Info) { show = true }
    val actions = buildList {
        add(details)
        if (row.has("book"))
            add(ItemAction("Manage book", Icons.Outlined.LocalLibrary) { openBook() })
        if (!row.optBoolean("protected")) {
            val op = moderationAction(section, flagged)
            val icon =
                when (op) {
                    "resolve" -> Icons.Outlined.CheckCircle
                    "reopen" -> Icons.Outlined.Refresh
                    "suspend_user" -> Icons.Outlined.PersonOff
                    "hide_review" -> Icons.Outlined.VisibilityOff
                    "restore_review" -> Icons.Outlined.Visibility
                    else -> Icons.Outlined.Restore
                }
            add(ItemAction(actionLabel(op), icon, op in listOf("suspend_user", "hide_review"), act))
        }
    }
    LibraryRow(title, subtitle, section.icon(), details, actions, status)
    if (show)
        InfoDialog(title, { show = false }) {
            Text(status)
            Text(subtitle)
            if (section == DashboardSection.Reports) {
                Text("Reported by " + row.optString("reporter", "Deleted account"))
                Text("Publisher " + row.optString("publisher", "Deleted account"))
            }
            if (section == DashboardSection.Reviews) Text(row.getString("reviewer"))
            for (field in listOf("detail", "resolution")) if (
                !row.isNull(field) && row.getString(field).isNotBlank()
            )
                Text(
                    if (field == "resolution") "Resolution · " + row.getString(field)
                    else row.getString(field)
                )
            actions.drop(1).forEach { action ->
                TextButton({
                    show = false
                    action.run()
                }) {
                    Icon(action.icon, null)
                    Spacer(Modifier.width(8.dp))
                    Text(action.label)
                }
            }
        }
}
