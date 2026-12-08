package com.naeemhashmi.pdfeditor.ui.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.mutableIntStateOf
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.naeemhashmi.pdfeditor.ui.common.MenuIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import com.naeemhashmi.pdfeditor.ui.common.MenuTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.naeemhashmi.pdfeditor.ui.components.rememberAnnouncer
import com.naeemhashmi.pdfeditor.core.text.CopyUnit
import com.naeemhashmi.pdfeditor.core.text.TextSegments
import com.naeemhashmi.pdfeditor.core.text.segmentText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun CopyDocumentDialog(
    loadText: suspend () -> String,
    onClose: () -> Unit,
    onCopy: ((String) -> Boolean)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var feedbackEvent by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }
    var unit by remember { mutableStateOf(CopyUnit.PARAGRAPH) }
    val selected = remember(unit) { mutableStateMapOf<Int, Boolean>() }
    var segments by remember(source, unit) { mutableStateOf<TextSegments?>(null) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var visible by remember(segments, query) { mutableStateOf<IntArray?>(null) }
    var copying by remember { mutableStateOf(false) }
    val count = selected.size
    val copyLabel = if (count == 0) "Copy all" else "Copy selected ($count)"
    val copyToClipboard = onCopy ?: { text: String ->
        // Clipboard transactions have a Binder size limit. Keep large selections safe to retry.
        text.length <= 300_000 && runCatching {
            context.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("Document text", text))
        }.isSuccess
    }

    LaunchedEffect(Unit) {
        try {
            source = loadText()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = "Couldn't load the document text."
        }
    }
    LaunchedEffect(source, unit) {
        val text = source ?: return@LaunchedEffect
        segments = withContext(Dispatchers.Default) {
            val job = currentCoroutineContext()
            segmentText(text, unit) { job.ensureActive() }
        }
    }

    LaunchedEffect(segments, query) {
        val parts = segments ?: return@LaunchedEffect
        visible = withContext(Dispatchers.Default) {
            val job = currentCoroutineContext()
            parts.matchingIndices(query) { job.ensureActive() }
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val announce = rememberAnnouncer()
        val filterFocus = remember { FocusRequester() }
        LaunchedEffect(searching) { if (searching) filterFocus.requestFocus() }
        LaunchedEffect(feedbackEvent) {
            if (feedbackEvent > 0) status?.let(announce)
        }
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Close copy selection") }
                    Text("Select text", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    if (count > 0) TextButton(onClick = { selected.clear(); status = null; announce("Selection cleared") }) { Text("Clear") }
                    IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                        Icon(Icons.Outlined.Search, if (searching) "Close filter" else "Search selection")
                    }
                    IconButton(
                        enabled = source?.isNotEmpty() == true && !copying && (count == 0 || segments != null),
                        onClick = {
                            val text = source ?: return@IconButton
                            val parts = segments
                            val picks = selected.keys.toSet()
                            copying = true
                            scope.launch {
                                try {
                                    val result = withContext(Dispatchers.Default) {
                                        if (picks.isEmpty()) text else checkNotNull(parts).copy(picks)
                                    }
                                    val feedback = if (copyToClipboard(result)) {
                                        if (picks.isEmpty()) "Document text copied" else if (picks.size == 1) "1 selected item copied" else "${picks.size} selected items copied"
                                    } else "Couldn't copy this text. Select fewer items and try again."
                                    status = feedback
                                    feedbackEvent++
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    val feedback = "Couldn't copy this text. Please try again."
                                    status = feedback
                                    feedbackEvent++
                                } finally {
                                    copying = false
                                }
                            }
                        },
                    ) { Icon(Icons.Outlined.ContentCopy, copyLabel) }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    AnimatedContent(
                        targetState = status ?: if (count == 0) "Copy all" else "$count selected",
                        modifier = Modifier.weight(1f),
                        label = "Copy feedback",
                    ) { feedback ->
                        Text(feedback, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    }
                }

                if (searching) OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Filter text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(filterFocus),
                )
                val parts = segments
                val matches = visible
                if (searching && matches != null) Text(
                    "${matches.size} matching items. $count selected.",
                    Modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
                when {
                    error != null -> Text(error.orEmpty(), Modifier.weight(1f).padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite })
                    source == "" -> Text("No text to copy", Modifier.weight(1f).padding(16.dp))
                    parts == null || matches == null -> Column(Modifier.weight(1f).padding(16.dp)) { CircularProgressIndicator() }
                    else -> key(unit) {
                        LazyColumn(state = rememberLazyListState(), modifier = Modifier.weight(1f)) {
                            items(matches.size, key = { matches[it] }) { position ->
                                val index = matches[position]
                                val part = parts.part(index)
                                val checked = selected.containsKey(index)
                                Row(
                                    Modifier.fillMaxWidth()
                                        .toggleable(value = checked, role = Role.Checkbox, onValueChange = {
                                            if (it) selected[index] = true else selected.remove(index)
                                            status = null
                                        })
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Checkbox(checked = checked, onCheckedChange = null)
                                    Text(
                                        when (part) {
                                            " " -> "Space"
                                            "\n", "\r", "\r\n" -> "New line"
                                            "\t" -> "Tab character"
                                            else -> part
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                ScrollableTabRow(selectedTabIndex = unit.ordinal, edgePadding = 0.dp) {
                    CopyUnit.entries.forEach { item ->
                        Tab(selected = unit == item, onClick = { unit = item; status = null }, text = { Text(item.label) })
                    }
                }
            }
        }
    }
}

@Composable
internal fun FindTextDialog(
    onClose: () -> Unit,
    search: suspend (String) -> List<TextMatch>,
    onPick: (Int) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<TextMatch>?>(emptyList()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(query) {
        results = if (query.isBlank()) emptyList() else {
            results = null
            try {
                search(query.trim())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
    ActionDialog("Find in text", onClose = onClose) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().focusRequester(focus), label = { Text("Search text") }, singleLine = true)
                LaunchedEffect(Unit) { focus.requestFocus() }
                val found = results
                if (query.isNotBlank()) {
                    Text(
                        when {
                            found == null -> "Searching"
                            found.isEmpty() -> "No matches"
                            found.size == 200 -> "First 200 matches"
                            else -> "${found.size} matches"
                        },
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                if (!found.isNullOrEmpty()) LazyColumn(Modifier.heightIn(max = 240.dp)) {
                    items(found.size) { index ->
                        val hit = found[index]
                        Text(
                            hit.preview,
                            Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(hit.index) }.padding(12.dp),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
    }
}

internal data class TextMatch(val index: Int, val preview: String)

internal fun findTextMatches(parts: Sequence<Pair<Int, String>>, query: String, checkCancelled: () -> Unit): List<TextMatch> =
    parts.mapNotNull { (index, text) ->
        checkCancelled()
        val match = text.indexOf(query, ignoreCase = true)
        if (match < 0) null else {
            val start = (match - 40).coerceAtLeast(0)
            val end = (match + query.length + 60).coerceAtMost(text.length)
            TextMatch(index, text.substring(start, end).trim())
        }
    }.take(200).toList()
