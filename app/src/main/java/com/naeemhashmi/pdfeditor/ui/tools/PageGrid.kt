@file:Suppress("DEPRECATION") // Rotate icons must not mirror in RTL: rotation direction is absolute.

package com.naeemhashmi.pdfeditor.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.RotateLeft
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.ui.components.PagePreviewDialog
import com.naeemhashmi.pdfeditor.ui.components.PdfThumbnail
import com.naeemhashmi.pdfeditor.ui.components.PreviewPage
import com.naeemhashmi.pdfeditor.ui.components.rememberAnnouncer
import com.naeemhashmi.pdfeditor.ui.components.rememberDragReadyVibration
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

/**
 * Grid of page thumbnails. Tap opens the full-screen preview; the round check button selects;
 * when [reorderable], long-press and drag moves pages. Every gesture has a screen-reader
 * equivalent in the TalkBack actions menu.
 */
@Composable
fun PageGrid(
    vm: ToolViewModel,
    reorderable: Boolean,
    contentPadding: PaddingValues,
    header: LazyGridScope.() -> Unit = {},
) {
    val gridState = rememberLazyGridState()
    val announce = rememberAnnouncer()
    val haptics = LocalHapticFeedback.current
    val dragReady = rememberDragReadyVibration()
    var previewIndex by remember { mutableStateOf<Int?>(null) }
    val reorderState = rememberReorderableLazyGridState(gridState) { from, to ->
        val fromIndex = vm.pages.indexOfFirst { it.id == from.key }
        val toIndex = vm.pages.indexOfFirst { it.id == to.key }
        if (fromIndex >= 0 && toIndex >= 0) {
            vm.move(vm.pages, fromIndex, toIndex)
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }

    fun describe(index: Int): String {
        val item = vm.pages[index]
        return buildString {
            append("Page ${index + 1} of ${vm.pages.size}")
            if (item.isBlank) append(", blank page")
            else if (vm.pdfs.size > 1) append(", from ${vm.pdfs.getOrNull(item.source)?.picked?.displayName ?: "another file"} page ${item.pageIndex + 1}")
            else if (item.pageIndex != index) append(", originally page ${item.pageIndex + 1}")
            if (item.rotation != 0) append(", rotated ${item.rotation} degrees")
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 112.dp),
        state = gridState,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(horizontal = 16.dp),
    ) {
        header()
        itemsIndexed(vm.pages, key = { _, item -> item.id }) { index, item ->
            ReorderableItem(reorderState, key = item.id, enabled = reorderable) { isDragging ->
                val total = vm.pages.size
                fun moveTo(target: Int): Boolean {
                    val from = vm.pages.indexOfFirst { it.id == item.id }
                    val to = target.coerceIn(0, vm.pages.lastIndex)
                    if (from < 0 || from == to) return false
                    vm.move(vm.pages, from, to)
                    announce("Moved to position ${to + 1} of ${vm.pages.size}")
                    return true
                }
                val actions = buildList {
                    add(CustomAccessibilityAction(if (item.selected) "Deselect" else "Select") { vm.toggle(item.id); true })
                    if (reorderable) {
                        if (index > 0) {
                            add(CustomAccessibilityAction("Move earlier") { moveTo(index - 1) })
                            add(CustomAccessibilityAction("Move to start") { moveTo(0) })
                        }
                        if (index < total - 1) {
                            add(CustomAccessibilityAction("Move later") { moveTo(index + 1) })
                            add(CustomAccessibilityAction("Move to end") { moveTo(total - 1) })
                        }
                        add(CustomAccessibilityAction("Duplicate page") { vm.duplicatePages(item.id); announce("Page duplicated"); true })
                        add(CustomAccessibilityAction("Delete page") { vm.deletePages(item.id); announce("Page deleted. ${vm.pages.size} pages left"); true })
                    }
                    add(CustomAccessibilityAction("Rotate right") { vm.rotate(90, item.id); announce("Rotated to ${(item.rotation + 90) % 360} degrees"); true })
                    add(CustomAccessibilityAction("Rotate left") { vm.rotate(-90, item.id); announce("Rotated to ${(item.rotation + 270) % 360} degrees"); true })
                }
                val description = describe(index)
                val dragModifier = if (reorderable) {
                    Modifier.longPressDraggableHandle(
                        onDragStarted = { dragReady() },
                        onDragStopped = {
                            val pos = vm.pages.indexOfFirst { it.id == item.id }
                            announce("Dropped at position ${pos + 1}")
                        },
                    )
                } else Modifier

                Card(
                    onClick = { previewIndex = index },
                    modifier = dragModifier
                        .graphicsLayer { if (isDragging) { scaleX = 1.06f; scaleY = 1.06f } }
                        .semantics {
                            contentDescription = description
                            stateDescription = if (item.selected) "Selected" else "Not selected"
                            onClick(label = "Preview") { previewIndex = index; true }
                            customActions = actions
                        },
                    colors = CardDefaults.cardColors(
                        containerColor = if (item.selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    ),
                    border = if (item.selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
                    elevation = CardDefaults.cardElevation(defaultElevation = if (isDragging) 8.dp else 0.dp),
                ) {
                    Box {
                        PdfThumbnail(
                            renderer = if (item.isBlank) null else vm.renderer(item.source),
                            pageIndex = item.pageIndex,
                            rotation = item.rotation,
                            modifier = Modifier.fillMaxWidth().padding(6.dp),
                        )
                        // Visual select button; screen readers use the Select action above.
                        IconToggleButton(
                            checked = item.selected,
                            onCheckedChange = { vm.toggle(item.id) },
                            modifier = Modifier.align(Alignment.TopEnd).clearAndSetSemantics { },
                        ) {
                            Surface(shape = CircleShape, color = if (item.selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.85f)) {
                                Icon(
                                    if (item.selected) Icons.Filled.CheckCircle else Icons.Outlined.Circle, contentDescription = null,
                                    tint = if (item.selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.outline,
                                )
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text("${index + 1}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp))
                        }
                        Box(Modifier.weight(1f))
                        if (reorderable) Icon(Icons.Outlined.DragIndicator, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    previewIndex?.let { start ->
        PagePreviewDialog(
            pages = vm.pages.mapIndexed { i, p -> PreviewPage(if (p.isBlank) null else vm.renderer(p.source), p.pageIndex, p.rotation, describe(i)) },
            startIndex = start,
            onDismiss = { previewIndex = null },
        ) { i ->
            val page = vm.pages.getOrNull(i) ?: return@PagePreviewDialog
            IconButton(onClick = { vm.rotate(-90, page.id) }) { Icon(Icons.Outlined.RotateLeft, "Rotate left", tint = Color.White) }
            IconButton(onClick = { vm.rotate(90, page.id) }) { Icon(Icons.Outlined.RotateRight, "Rotate right", tint = Color.White) }
            IconToggleButton(checked = page.selected, onCheckedChange = { vm.toggle(page.id) }) {
                Icon(
                    if (page.selected) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                    if (page.selected) "Deselect page" else "Select page", tint = Color.White,
                )
            }
            if (reorderable && vm.pages.size > 1) {
                IconButton(onClick = {
                    vm.deletePages(page.id)
                    announce("Page deleted")
                    if (vm.pages.isEmpty()) previewIndex = null
                }) { Icon(Icons.Outlined.Delete, "Delete page", tint = Color.White) }
            }
        }
    }
}

/** Header row: select pages by typing numbers (fast and accessible for long documents). */
fun LazyGridScope.selectionHeader(vm: ToolViewModel, hint: String) {
    item(span = { GridItemSpan(maxLineSpan) }, key = "selection-header") {
        var ranges by rememberSaveable { mutableStateOf("") }
        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = ranges,
                    onValueChange = { ranges = it },
                    label = { Text("Select pages, e.g. 1-3, 5") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { vm.selectRanges(ranges) }),
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { vm.selectRanges(ranges) }) { Text("Select") }
            }
            Row {
                TextButton(onClick = { vm.selectAll(true) }) { Text("Select all") }
                TextButton(onClick = { vm.selectAll(false) }, enabled = vm.selectedCount > 0) { Text("Clear") }
                Box(Modifier.weight(1f))
                Text(
                    "${vm.selectedCount} of ${vm.pages.size} selected",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
        }
    }
}
