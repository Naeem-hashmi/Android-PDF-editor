@file:Suppress("DEPRECATION") // Rotate icons must not mirror in RTL: rotation direction is absolute.

package com.naeemhashmi.pdfeditor.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.VerticalAlignBottom
import androidx.compose.material.icons.outlined.VerticalAlignTop
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import com.naeemhashmi.pdfeditor.ui.common.MenuIconButton as IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.image.ImageFilter
import com.naeemhashmi.pdfeditor.core.pdf.PageOrientation
import com.naeemhashmi.pdfeditor.core.pdf.PageSize
import com.naeemhashmi.pdfeditor.core.storage.FileStore
import com.naeemhashmi.pdfeditor.core.tasks.Folders
import com.naeemhashmi.pdfeditor.core.tasks.ImageDto
import com.naeemhashmi.pdfeditor.core.tasks.ImagesToPdfSpec
import com.naeemhashmi.pdfeditor.core.tasks.MergeSpec
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.help
import com.naeemhashmi.pdfeditor.ui.components.ActionBar
import com.naeemhashmi.pdfeditor.ui.components.ChoiceChips
import com.naeemhashmi.pdfeditor.ui.components.EmptyPicker
import com.naeemhashmi.pdfeditor.ui.components.ImageThumbnail
import com.naeemhashmi.pdfeditor.ui.components.InfoNote
import com.naeemhashmi.pdfeditor.ui.components.PrimaryButton
import com.naeemhashmi.pdfeditor.ui.components.SecondaryButton
import com.naeemhashmi.pdfeditor.ui.components.ToolScaffold
import com.naeemhashmi.pdfeditor.ui.components.rememberAnnouncer
import com.naeemhashmi.pdfeditor.ui.components.rememberDragReadyVibration
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Extra action in a row's "More" menu. */
data class RowAction(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/**
 * A vertical list the user reorders by long-pressing a row and dragging, with the Up/Down
 * buttons, or through TalkBack actions. Used by Merge PDF and Images to PDF.
 */
@Composable
fun <T> ReorderableFileList(
    items: List<T>,
    key: (T) -> Any,
    move: (Int, Int) -> Unit,
    contentPadding: PaddingValues,
    header: @Composable () -> Unit,
    row: @Composable ReorderableCollectionItemScope.(item: T, index: Int, isDragging: Boolean) -> Unit,
) {
    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val dragReady = rememberDragReadyVibration()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val f = items.indexOfFirst { key(it) == from.key }
        val t = items.indexOfFirst { key(it) == to.key }
        if (f >= 0 && t >= 0) {
            move(f, t)
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }
    LazyColumn(
        state = listState,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 16.dp),
    ) {
        item(key = "header") { header() }
        itemsIndexed(items, key = { _, item -> key(item) }) { index, item ->
            ReorderableItem(reorderState, key = key(item)) { isDragging -> row(item, index, isDragging) }
        }
    }
}

/**
 * One reorderable row: thumbnail, full file name, Up, Down and a More menu. Long-press anywhere
 * on the row to drag it.
 */
@Composable
fun ReorderableCollectionItemScope.OrderedRow(
    title: String,
    subtitle: String,
    index: Int,
    count: Int,
    isDragging: Boolean,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    leading: @Composable () -> Unit,
    moreActions: List<RowAction> = emptyList(),
    onPreview: (() -> Unit)? = null,
) {
    val announce = rememberAnnouncer()
    val haptics = LocalHapticFeedback.current
    val dragReady = rememberDragReadyVibration()
    var menu by remember { mutableStateOf(false) }
    fun moveTo(to: Int): Boolean {
        onMove(to)
        announce("$title moved to position ${to + 1} of $count")
        return true
    }
    Card(
        onClick = { onPreview?.invoke() },
        enabled = true,
        modifier = Modifier.fillMaxWidth()
            .longPressDraggableHandle(onDragStarted = { dragReady() })
            .graphicsLayer { if (isDragging) { scaleX = 1.03f; scaleY = 1.03f } }
            .semantics(mergeDescendants = true) {
                contentDescription = "${index + 1} of $count. $title. $subtitle"
                if (onPreview != null) onClick(label = "Preview") { onPreview(); true }
                customActions = buildList {
                    if (index > 0) add(CustomAccessibilityAction("Move up") { moveTo(index - 1) })
                    if (index < count - 1) add(CustomAccessibilityAction("Move down") { moveTo(index + 1) })
                    if (index > 0) add(CustomAccessibilityAction("Move to top") { moveTo(0) })
                    if (index < count - 1) add(CustomAccessibilityAction("Move to bottom") { moveTo(count - 1) })
                    moreActions.forEach { a -> add(CustomAccessibilityAction(a.label) { a.onClick(); true }) }
                    add(CustomAccessibilityAction("Remove") { onRemove(); announce("$title removed"); true })
                }
            },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant,contentColor = MaterialTheme.colorScheme.onSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDragging) 8.dp else 0.dp),
    ) {
        Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            leading()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 3)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Visual buttons; screen readers use the actions above instead.
            Row(Modifier.clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { moveTo(index - 1) }, enabled = index > 0) { Icon(Icons.Outlined.KeyboardArrowUp, "Move up") }
                IconButton(onClick = { moveTo(index + 1) }, enabled = index < count - 1) { Icon(Icons.Outlined.KeyboardArrowDown, "Move down") }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More actions") }
                    if (menu) com.naeemhashmi.pdfeditor.ui.common.ActionDialog("Actions", onClose = { menu = false }) {
                        moreActions.forEach { a ->
                            DropdownMenuItem(text = { Text(a.label) }, leadingIcon = { Icon(a.icon, null) }, onClick = { menu = false; a.onClick() })
                        }
                        if (index > 0) DropdownMenuItem(text = { Text("Move to top") }, leadingIcon = { Icon(Icons.Outlined.VerticalAlignTop, null) }, onClick = { menu = false; moveTo(0) })
                        if (index < count - 1) DropdownMenuItem(text = { Text("Move to bottom") }, leadingIcon = { Icon(Icons.Outlined.VerticalAlignBottom, null) }, onClick = { menu = false; moveTo(count - 1) })
                        DropdownMenuItem(text = { Text("Remove") }, leadingIcon = { Icon(Icons.Outlined.Delete, null) }, onClick = { menu = false; onRemove() })
                    }
                }
            }
        }
    }
}

@Composable
fun MergeScreen(host: ToolHost, vm: ToolViewModel) {
    val pick = rememberPdfPicker(multiple = true) { vm.importPdfs(it, append = true) }
    var preview by remember { mutableStateOf<PdfItem?>(null) }
    preview?.let { item -> PdfFilePreview(item) { preview = null } }
    ToolScaffold(
        title = Tool.MERGE.title, help = Tool.MERGE.help,
        onBack = host.onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        confirmDiscard = vm.hasWork,
        actions = { if (vm.pdfs.isNotEmpty()) IconButton(onClick = pick) { Icon(Icons.Outlined.Add, "Add more PDFs") } },
        bottomBar = {
            if (vm.pdfs.isNotEmpty()) ActionBar {
                PrimaryButton(
                    if (vm.pdfs.size < 2) "Add at least 2 PDFs" else "Merge ${vm.pdfs.size} PDFs",
                    enabled = vm.pdfs.size >= 2 && !vm.importing,
                    onClick = {
                        val files = vm.pdfs.map { it.picked }
                        val base = FileStore.baseName(files.first().displayName)
                        host.start { stage ->
                            MergeSpec(Tool.MERGE.name, "Merge ${files.size} PDFs", files.map { stage.stage(it.file, it.displayName) }, "${base}_merged.pdf")
                        }
                    },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            if (vm.importing) LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = "Opening files" })
            if (vm.pdfs.isEmpty()) {
                EmptyPicker(Tool.MERGE.icon, Tool.MERGE.title, Tool.MERGE.description) {
                    PrimaryButton("Choose PDFs", pick, icon = Icons.Outlined.FolderOpen)
                }
            } else {
                ReorderableFileList(
                    items = vm.pdfs,
                    key = { it.id },
                    move = { f, t -> vm.move(vm.pdfs, f, t) },
                    contentPadding = PaddingValues(top = 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
                    header = { InfoNote("Files are merged from top to bottom. Long-press a file and drag it, or use the arrows, to change the order.") },
                ) { item, index, dragging ->
                    OrderedRow(
                        title = item.picked.displayName,
                        subtitle = fileDetails(item),
                        index = index,
                        count = vm.pdfs.size,
                        isDragging = dragging,
                        onMove = { to -> vm.move(vm.pdfs, index, to.coerceIn(0, vm.pdfs.lastIndex)) },
                        onRemove = { vm.removePdf(item.id) },
                        leading = { Icon(Icons.Outlined.PictureAsPdf, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp)) },
                        moreActions = listOf(RowAction("Preview", Icons.Outlined.ZoomIn) { preview = item }),
                        onPreview = { preview = item },
                    )
                }
            }
        }
    }
}

@Composable
fun ImagesToPdfScreen(host: ToolHost, vm: ToolViewModel) {
    val pickPhotos = rememberPhotoPicker { vm.importImages(it) }
    var pageSize by rememberSaveable { mutableStateOf(PageSize.A4) }
    var orientation by rememberSaveable { mutableStateOf(PageOrientation.AUTO) }
    var margin by rememberSaveable { mutableStateOf(0f) }
    var filter by rememberSaveable { mutableStateOf(ImageFilter.ORIGINAL) }
    var viewerAt by remember { mutableStateOf<Int?>(null) }

    ToolScaffold(
        title = Tool.IMAGES_TO_PDF.title, help = Tool.IMAGES_TO_PDF.help,
        onBack = host.onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        confirmDiscard = vm.hasWork,
        actions = { if (vm.pages.isNotEmpty()) IconButton(onClick = pickPhotos) { Icon(Icons.Outlined.Add, "Add more photos") } },
        bottomBar = {
            if (vm.pages.isNotEmpty()) ActionBar {
                PrimaryButton("Create PDF · ${vm.pages.size} page${if (vm.pages.size == 1) "" else "s"}", enabled = !vm.importing, onClick = {
                    val photos = vm.pages.filter { it.image != null }
                    val base = FileStore.baseName(photos.first().name ?: "Photos")
                    val chosen = Triple(pageSize, orientation, margin)
                    host.start { stage ->
                        ImagesToPdfSpec(
                            Tool.IMAGES_TO_PDF.name, "Images to PDF (${photos.size})",
                            photos.map { ImageDto(stage.stage(it.image!!, it.name ?: it.image.name), it.rotation, it.filter.name, it.corners) },
                            chosen.first.name, chosen.second.name, chosen.third, "$base.pdf", Folders.IMAGES,
                        )
                    }
                })
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            if (vm.importing) LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = "Adding photos" })
            if (vm.pages.isEmpty()) {
                EmptyPicker(Tool.IMAGES_TO_PDF.icon, Tool.IMAGES_TO_PDF.title, Tool.IMAGES_TO_PDF.description) {
                    PrimaryButton("Choose photos", pickPhotos, icon = Icons.Outlined.PhotoLibrary)
                }
            } else {
                ReorderableFileList(
                    items = vm.pages,
                    key = { it.id },
                    move = { f, t -> vm.move(vm.pages, f, t) },
                    contentPadding = PaddingValues(top = 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
                    header = {
                        Column {
                            var expanded by rememberSaveable { mutableStateOf(false) }
                            val summary = listOf(
                                when (pageSize) { PageSize.A4 -> "A4"; PageSize.LETTER -> "US Letter"; PageSize.FIT -> "Same as photo" },
                                if (pageSize == PageSize.FIT) null else when (orientation) { PageOrientation.AUTO -> "Automatic"; PageOrientation.PORTRAIT -> "Portrait"; PageOrientation.LANDSCAPE -> "Landscape" },
                                when (margin) { 0f -> "No margin"; 18f -> "Small margin"; else -> "Large margin" },
                                filter.label,
                            ).filterNotNull().joinToString(" · ")
                            Card(
                                onClick = { expanded = !expanded },
                                modifier = Modifier.fillMaxWidth().semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                            ) {
                                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Page settings", style = MaterialTheme.typography.titleMedium)
                                        Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, contentDescription = null)
                                }
                            }
                            if (expanded) {
                                ChoiceChips("Page size", PageSize.entries, pageSize, { pageSize = it }) {
                                    when (it) { PageSize.A4 -> "A4"; PageSize.LETTER -> "US Letter"; PageSize.FIT -> "Same as photo" }
                                }
                                if (pageSize != PageSize.FIT) {
                                    ChoiceChips("Orientation", PageOrientation.entries, orientation, { orientation = it }) {
                                        when (it) { PageOrientation.AUTO -> "Automatic"; PageOrientation.PORTRAIT -> "Portrait"; PageOrientation.LANDSCAPE -> "Landscape" }
                                    }
                                }
                                ChoiceChips("Margin", listOf(0f, 18f, 36f), margin, { margin = it }) {
                                    when (it) { 0f -> "None"; 18f -> "Small"; else -> "Large" }
                                }
                                ChoiceChips("Clean-up filter (all photos)", ImageFilter.entries, filter, { filter = it; vm.setFilterForAllPages(it) }) { it.label }
                                Text(filter.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            SecondaryButton("Add more photos", pickPhotos, Modifier.fillMaxWidth().padding(vertical = 12.dp), icon = Icons.Outlined.PhotoLibrary)
                            Text("Page order", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            Text(
                                "Tap a photo to open it: swipe through pages, filter, crop or rotate each one. Long-press and drag, or use the arrows, to change the order.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                ) { item, index, dragging ->
                    OrderedRow(
                        title = item.name ?: "Photo ${index + 1}",
                        subtitle = "Page ${index + 1}" + (if (item.rotation != 0) " · rotated ${item.rotation}°" else "") +
                            (if (item.filter != ImageFilter.ORIGINAL) " · ${item.filter.label}" else "") +
                            (if (item.corners != null) " · cropped" else ""),
                        index = index,
                        count = vm.pages.size,
                        isDragging = dragging,
                        onMove = { to -> vm.move(vm.pages, index, to.coerceIn(0, vm.pages.lastIndex)) },
                        onRemove = { vm.deletePages(item.id) },
                        leading = { PageThumbnail(vm, item, Modifier.size(56.dp)) },
                        moreActions = listOf(
                            RowAction("Open page", Icons.Outlined.ZoomIn) { viewerAt = vm.pages.indexOfFirst { it.id == item.id } },
                            RowAction("Rotate right", Icons.Outlined.RotateRight) { vm.rotate(90, item.id) },
                        ),
                        onPreview = { viewerAt = vm.pages.indexOfFirst { it.id == item.id } },
                    )
                }
            }
        }
    }
    // The same full page viewer as Organize and Scan: swipe or Previous / Next, filter, crop, rotate.
    viewerAt?.let { start -> PageViewer(vm, start, onDismiss = { viewerAt = null }) }
}

/** Full-screen preview of every page of a PDF in a list (Merge). */
@Composable
fun PdfFilePreview(item: PdfItem, onDismiss: () -> Unit) {
    val renderer = remember(item.id) { runCatching { com.naeemhashmi.pdfeditor.core.render.PdfPageRenderer(item.picked.file) }.getOrNull() }
    androidx.compose.runtime.DisposableEffect(renderer) { onDispose { renderer?.close() } }
    if (renderer == null) { onDismiss(); return }
    com.naeemhashmi.pdfeditor.ui.components.PagePreviewDialog(
        pages = (0 until renderer.pageCount).map {
            com.naeemhashmi.pdfeditor.ui.components.PreviewPage(renderer, it, 0, "${item.picked.displayName}, page ${it + 1} of ${renderer.pageCount}")
        },
        startIndex = 0, onDismiss = onDismiss,
    )
}
