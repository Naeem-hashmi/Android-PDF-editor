package com.naeemhashmi.pdfeditor.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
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
    var search by rememberSaveable { mutableStateOf("") }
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
        search = ""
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
                Column {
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

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        Text(
            "Dashboard",
            Modifier.semantics { heading() }.padding(top = 12.dp),
            style = MaterialTheme.typography.headlineMedium,
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DashboardSection.entries.forEach { tab ->
                FilterChip(section == tab, { switchTo(tab) }, { Text(tab.name) })
            }
        }
        key(section, state, search, offset, refresh, bookId) {
            var rows by remember { mutableStateOf(emptyList<JSONObject>()) }
            var status by remember { mutableStateOf("Loading…") }
            LaunchedEffect(Unit) {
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
                    status =
                        if (rows.isEmpty()) "No matching " + section.name.lowercase() + "." else ""
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    status = "Could not load this section. Refresh to try again."
                }
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                item {
                    if (books)
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf("All", "Pending", "Published", "Suspended", "Rejected")
                                .forEach { label ->
                                    FilterChip(
                                        state == label && bookId == null,
                                        {
                                            state = label
                                            offset = 0
                                            bookId = null
                                        },
                                        { Text(label) },
                                    )
                                }
                        }
                    OutlinedTextField(
                        query,
                        { query = it },
                        Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Search " + section.name.lowercase()) },
                    )
                    Row {
                        TextButton({
                            offset = 0
                            bookId = null
                            search = query.trim()
                            refresh++
                        }) {
                            Text("Search")
                        }
                        TextButton({
                            refresh++
                            message = ""
                        }) {
                            Text("Refresh")
                        }
                    }
                    if (message.isNotBlank())
                        Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    if (status.isNotBlank()) Text(status)
                }
                items(rows, key = { it.getString("id") }) { row ->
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
                item {
                    Row {
                        if (offset > 0) TextButton({ offset -= 30 }) { Text("Previous") }
                        if (rows.size == 30) TextButton({ offset += 30 }) { Text("Next") }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ModerationRow(
    section: DashboardSection,
    row: JSONObject,
    act: () -> Unit,
    openBook: () -> Unit,
) {
    val flagged = row.getBoolean("flagged")
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                row.getString("label"),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            when (section) {
                DashboardSection.Users -> {
                    Text(if (flagged) "Suspended" else "Active")
                    Text("${row.getInt("books")} books · ${row.getInt("reviews")} ratings")
                }
                DashboardSection.Reports -> {
                    Text(if (flagged) "Resolved" else "Open")
                    Text(row.getString("kind").replace('_', ' '))
                    Text("Reported by " + row.optString("reporter", "Deleted account"))
                    Text("Publisher " + row.optString("publisher", "Deleted account"))
                    Text(row.getString("created").take(10))
                }
                DashboardSection.Reviews -> {
                    Text(if (flagged) "Hidden" else "Included in ratings")
                    Text(row.getString("reviewer"))
                    Text(
                        "OCR ${row.getInt("quality")}/5 · Authenticity ${row.getInt("authenticity")}/5"
                    )
                }
                else -> Unit
            }
            for (field in listOf("detail", "resolution")) if (
                !row.isNull(field) && row.getString(field).isNotBlank()
            )
                Text(
                    if (field == "resolution") "Resolution · " + row.getString(field)
                    else row.getString(field)
                )
            if (row.has("book")) TextButton(openBook) { Text("Manage book") }
            if (!row.optBoolean("protected"))
                OutlinedButton(act) { Text(actionLabel(moderationAction(section, flagged))) }
        }
    }
}
