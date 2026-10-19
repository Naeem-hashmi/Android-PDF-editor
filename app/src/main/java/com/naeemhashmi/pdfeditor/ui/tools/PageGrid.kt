package com.naeemhashmi.pdfeditor.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.image.ImageFilter
import com.naeemhashmi.pdfeditor.ui.components.rememberAnnouncer
import com.naeemhashmi.pdfeditor.ui.components.rememberDragReadyVibration
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

/**
 * Grid of pages. Tap a page to open it full screen (swipe between pages, filters, rotate…);
 * the checkbox on each page selects it; when [reorderable], long-press and drag moves pages.
 * Every gesture has a screen-reader equivalent in the page's TalkBack actions.
 *
 * Set [openViewerAt] to open the viewer from outside (e.g. on the first new page after a scan).
 */
@Composable
fun PageGrid(
    vm: ToolViewModel,
    reorderable: Boolean,
    contentPadding: PaddingValues,
    features: PageViewerFeatures = PageViewerFeatures(structure = reorderable, filters = reorderable),
    onRetake: ((PageItem) -> Unit)? = null,
    openViewerAt: Int? = null,
    viewerShowsFilters: Boolean = false,
    onViewerOpened: () -> Unit = {},
    header: LazyGridScope.() -> Unit = {},
) {
    val gridState = rememberLazyGridState()
    val announce = rememberAnnouncer()
    val haptics = LocalHapticFeedback.current
    val dragReady = rememberDragReadyVibration()
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var viewerFilters by remember { mutableStateOf(false) }
    LaunchedEffect(openViewerAt) {
        if (openViewerAt != null && openViewerAt in vm.pages.indices) {
            viewerFilters = viewerShowsFilters
            viewerIndex = openViewerAt
            onViewerOpened()
        }
    }
    val reorderState = rememberReorderableLazyGridState(gridState) { from, to ->
        val fromIndex = vm.pages.indexOfFirst { it.id == from.key }
        val toIndex = vm.pages.indexOfFirst { it.id == to.key }
        if (fromIndex >= 0 && toIndex >= 0) {
            vm.move(vm.pages, fromIndex, toIndex)
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 104.dp),
        state = gridState,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(horizontal = 12.dp),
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
                    if (reorderable) {
                        if (index > 0) {
                            add(CustomAccessibilityAction("Move earlier") { moveTo(index - 1) })
                            add(CustomAccessibilityAction("Move to start") { moveTo(0) })
                        }
                        if (index < total - 1) {
                            add(CustomAccessibilityAction("Move later") { moveTo(index + 1) })
                            add(CustomAccessibilityAction("Move to end") { moveTo(total - 1) })
                        }
                    }
                    add(CustomAccessibilityAction("Rotate right") { vm.rotate(90, item.id); announce("Rotated to ${(item.rotation + 90) % 360} degrees"); true })
                    add(CustomAccessibilityAction("Rotate left") { vm.rotate(-90, item.id); announce("Rotated to ${(item.rotation + 270) % 360} degrees"); true })
                    if (features.structure) {
                        add(CustomAccessibilityAction("Duplicate page") { vm.duplicatePages(item.id); announce("Page duplicated"); true })
                        if (total > 1) add(CustomAccessibilityAction("Delete page") { vm.deletePages(item.id); announce("Page deleted. ${vm.pages.size} pages left"); true })
                    }
                }
                val description = describePage(vm, index)
                val dragModifier = if (reorderable) {
                    Modifier.longPressDraggableHandle(
                        onDragStarted = { dragReady() },
                        onDragStopped = { announce("Dropped at position ${vm.pages.indexOfFirst { it.id == item.id } + 1}") },
                    )
                } else Modifier

                Card(
                    onClick = { viewerFilters = false; viewerIndex = index },
                    modifier = dragModifier
                        .graphicsLayer { if (isDragging) { scaleX = 1.06f; scaleY = 1.06f } }
                        .semantics {
                            contentDescription = description
                            onClick(label = "Open page") { viewerFilters = false; viewerIndex = index; true }
                            customActions = actions
                        },
                    colors = CardDefaults.cardColors(
                        containerColor = if (item.selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    border = if (item.selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    elevation = CardDefaults.cardElevation(defaultElevation = if (isDragging) 8.dp else 0.dp),
                ) {
                    Box {
                        PageThumbnail(vm, item, Modifier.fillMaxWidth().padding(6.dp))
                        // Its own focus stop for TalkBack: "Select page 3, checkbox, not checked".
                        Surface(
                            shape = RoundedCornerShape(bottomStart = 12.dp, topEnd = 12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            modifier = Modifier.align(Alignment.TopEnd),
                        ) {
                            Checkbox(
                                checked = item.selected,
                                onCheckedChange = { vm.toggle(item.id) },
                                modifier = Modifier.semantics { contentDescription = "Select page ${index + 1}" },
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text("${index + 1}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.dp))
                        }
                        Text(
                            if (item.filter != ImageFilter.ORIGINAL) item.filter.label else "",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                        )
                        if (reorderable) Icon(Icons.Outlined.DragIndicator, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    viewerIndex?.let { start ->
        PageViewer(vm, start, onDismiss = { viewerIndex = null }, features = features, showFiltersAtStart = viewerFilters, onRetake = onRetake)
    }
}

/** Compact bar above a page grid: select all (tri-state), count, clear. */
@Composable
fun SelectionBar(vm: ToolViewModel, modifier: Modifier = Modifier) {
    val count = vm.selectedCount
    val total = vm.pages.size
    val state = when (count) { 0 -> ToggleableState.Off; total -> ToggleableState.On; else -> ToggleableState.Indeterminate }
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.triStateToggleable(state = state, role = Role.Checkbox) { vm.selectAll(count != total) }
                .semantics { stateDescription = "$count of $total selected" }
                .padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TriStateCheckbox(state = state, onClick = null)
            Text("Select all", style = MaterialTheme.typography.labelLarge)
        }
        Text(
            if (count == 0) "$total pages" else "$count of $total selected",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { vm.selectAll(false) }, enabled = count > 0) { Text("Clear") }
    }
}
