@file:Suppress("DEPRECATION") // Rotate icons must not mirror in RTL: rotation direction is absolute.

package com.naeemhashmi.pdfeditor.ui.tools

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.files.FileStore
import com.naeemhashmi.pdfeditor.core.files.OutputFile
import com.naeemhashmi.pdfeditor.core.pdf.ImagesToPdfOptions
import com.naeemhashmi.pdfeditor.core.pdf.PageOrientation
import com.naeemhashmi.pdfeditor.core.pdf.PageSize
import com.naeemhashmi.pdfeditor.core.pdf.PdfEngine
import com.naeemhashmi.pdfeditor.ui.AppViewModel
import com.naeemhashmi.pdfeditor.ui.JobResult
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.components.ActionBar
import com.naeemhashmi.pdfeditor.ui.components.ChoiceChips
import com.naeemhashmi.pdfeditor.ui.components.EmptyPicker
import com.naeemhashmi.pdfeditor.ui.components.ImageThumbnail
import com.naeemhashmi.pdfeditor.ui.components.InfoNote
import com.naeemhashmi.pdfeditor.ui.components.PrimaryButton
import com.naeemhashmi.pdfeditor.ui.components.SecondaryButton
import com.naeemhashmi.pdfeditor.ui.components.ToolScaffold
import com.naeemhashmi.pdfeditor.ui.components.rememberAnnouncer
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.io.File

/**
 * A vertical list the user can reorder by dragging the handle, or with the up/down buttons,
 * or through TalkBack actions. Used by Merge PDF and Images to PDF.
 */
@Composable
private fun <T> ReorderableFileList(
    items: List<T>,
    key: (T) -> Any,
    move: (Int, Int) -> Unit,
    contentPadding: PaddingValues,
    header: @Composable () -> Unit,
    row: @Composable (item: T, index: Int, handle: Modifier) -> Unit,
) {
    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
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
            ReorderableItem(reorderState, key = key(item)) {
                row(item, index, Modifier.draggableHandle(onDragStarted = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }))
            }
        }
    }
}

@Suppress("ModifierParameter") // [handle] decorates the drag handle, not the row.
@Composable
private fun OrderedRow(
    title: String,
    subtitle: String,
    index: Int,
    count: Int,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    handle: Modifier,
    leading: @Composable () -> Unit,
    extraActions: List<CustomAccessibilityAction> = emptyList(),
    trailing: @Composable () -> Unit = {},
) {
    val announce = rememberAnnouncer()
    fun moveTo(to: Int): Boolean {
        onMove(to)
        announce("$title moved to position ${to + 1} of $count")
        return true
    }
    Card(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = "${index + 1} of $count. $title. $subtitle"
            customActions = buildList {
                if (index > 0) add(CustomAccessibilityAction("Move up") { moveTo(index - 1) })
                if (index < count - 1) add(CustomAccessibilityAction("Move down") { moveTo(index + 1) })
                if (index > 0) add(CustomAccessibilityAction("Move to top") { moveTo(0) })
                if (index < count - 1) add(CustomAccessibilityAction("Move to bottom") { moveTo(count - 1) })
                addAll(extraActions)
                add(CustomAccessibilityAction("Remove") { onRemove(); announce("$title removed"); true })
            }
        },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.DragHandle, contentDescription = null, modifier = handle.padding(8.dp))
            leading()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Visual buttons; screen readers use the actions above instead.
            Row(Modifier.clearAndSetSemantics { }) {
                trailing()
                IconButton(onClick = { onMove(index - 1) }, enabled = index > 0) { Icon(Icons.Outlined.KeyboardArrowUp, "Move up") }
                IconButton(onClick = { onMove(index + 1) }, enabled = index < count - 1) { Icon(Icons.Outlined.KeyboardArrowDown, "Move down") }
                IconButton(onClick = onRemove) { Icon(Icons.Outlined.Close, "Remove") }
            }
        }
    }
}

@Composable
fun MergeScreen(app: AppViewModel, vm: ToolViewModel, onBack: () -> Unit) {
    val pick = rememberPdfPicker(multiple = true) { vm.importPdfs(it, append = true) }
    ToolScaffold(
        title = Tool.MERGE.title,
        onBack = onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        actions = { if (vm.pdfs.isNotEmpty()) IconButton(onClick = pick) { Icon(Icons.Outlined.Add, "Add more PDFs") } },
        bottomBar = {
            if (vm.pdfs.isNotEmpty()) ActionBar {
                PrimaryButton(
                    if (vm.pdfs.size < 2) "Add at least 2 PDFs" else "Merge ${vm.pdfs.size} PDFs",
                    enabled = vm.pdfs.size >= 2 && !vm.importing,
                    onClick = {
                        val files = vm.pdfs.map { it.picked.file }
                        val totalPages = vm.pdfs.sumOf { it.pageCount }
                        val base = FileStore.baseName(vm.pdfs.first().picked.displayName)
                        app.start(Tool.MERGE.title) {
                            report(null, "Merging ${files.size} files")
                            val out = File(app.fileStore.newJobDir(), "${base}_merged.pdf")
                            PdfEngine.merge(files, out)
                            JobResult("PDFs merged", "${files.size} files combined into one PDF with $totalPages pages.", listOf(OutputFile(out, "application/pdf")))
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
                    header = { InfoNote("Files are merged from top to bottom. Drag the handle or use the arrows to change the order.") },
                ) { item, index, handle ->
                    OrderedRow(
                        title = item.picked.displayName,
                        subtitle = fileDetails(item),
                        index = index,
                        count = vm.pdfs.size,
                        onMove = { to -> vm.move(vm.pdfs, index, to.coerceIn(0, vm.pdfs.lastIndex)) },
                        onRemove = { vm.removePdf(item.id) },
                        handle = handle,
                        leading = { Icon(Icons.Outlined.PictureAsPdf, null, tint = MaterialTheme.colorScheme.primary) },
                    )
                }
            }
        }
    }
}

@Composable
fun ImagesToPdfScreen(app: AppViewModel, vm: ToolViewModel, onBack: () -> Unit) {
    val (pickPhotos, pickFiles) = rememberImagePickers { vm.importImages(it) }
    var pageSize by rememberSaveable { mutableStateOf(PageSize.A4) }
    var orientation by rememberSaveable { mutableStateOf(PageOrientation.AUTO) }
    var margin by rememberSaveable { mutableStateOf(0f) }

    ToolScaffold(
        title = Tool.IMAGES_TO_PDF.title,
        onBack = onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        actions = { if (vm.images.isNotEmpty()) IconButton(onClick = pickPhotos) { Icon(Icons.Outlined.Add, "Add more images") } },
        bottomBar = {
            if (vm.images.isNotEmpty()) ActionBar {
                PrimaryButton("Create PDF · ${vm.images.size} page${if (vm.images.size == 1) "" else "s"}", enabled = !vm.importing, onClick = {
                    val images = vm.images.map { it.picked.file to it.rotation }
                    val options = ImagesToPdfOptions(pageSize = pageSize, orientation = orientation, marginPt = margin)
                    val base = FileStore.baseName(vm.images.first().picked.displayName)
                    app.start(Tool.IMAGES_TO_PDF.title) {
                        val out = File(app.fileStore.newJobDir(), "${base}.pdf")
                        PdfEngine.imagesToPdf(images, out, options) { d, t -> step(d, t, "Adding image $d of $t") }
                        JobResult("PDF created", "${images.size} image${if (images.size == 1) "" else "s"} saved as one PDF.", listOf(OutputFile(out, "application/pdf")))
                    }
                })
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            if (vm.importing) LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = "Adding images" })
            if (vm.images.isEmpty()) {
                EmptyPicker(Tool.IMAGES_TO_PDF.icon, Tool.IMAGES_TO_PDF.title, Tool.IMAGES_TO_PDF.description) {
                    ImagePickButtons(pickPhotos, pickFiles)
                }
            } else {
                ReorderableFileList(
                    items = vm.images,
                    key = { it.id },
                    move = { f, t -> vm.move(vm.images, f, t) },
                    contentPadding = PaddingValues(top = 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
                    header = {
                        Column {
                            ChoiceChips("Page size", PageSize.entries, pageSize, { pageSize = it }) {
                                when (it) { PageSize.A4 -> "A4"; PageSize.LETTER -> "US Letter"; PageSize.FIT -> "Same as image" }
                            }
                            if (pageSize != PageSize.FIT) {
                                ChoiceChips("Orientation", PageOrientation.entries, orientation, { orientation = it }) {
                                    when (it) { PageOrientation.AUTO -> "Automatic"; PageOrientation.PORTRAIT -> "Portrait"; PageOrientation.LANDSCAPE -> "Landscape" }
                                }
                            }
                            ChoiceChips("Margin", listOf(0f, 18f, 36f), margin, { margin = it }) {
                                when (it) { 0f -> "None"; 18f -> "Small"; else -> "Large" }
                            }
                            Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                SecondaryButton("Add photos", pickPhotos, modifier = Modifier.weight(1f))
                                SecondaryButton("Add files", pickFiles, modifier = Modifier.weight(1f))
                            }
                            Text("Page order", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    },
                ) { item, index, handle ->
                    OrderedRow(
                        title = item.picked.displayName,
                        subtitle = "Page ${index + 1}" + if (item.rotation != 0) " · rotated ${item.rotation}°" else "",
                        index = index,
                        count = vm.images.size,
                        onMove = { to -> vm.move(vm.images, index, to.coerceIn(0, vm.images.lastIndex)) },
                        onRemove = { vm.removeImage(item.id) },
                        handle = handle,
                        leading = { ImageThumbnail(item.picked.file, item.rotation, Modifier.size(64.dp)) },
                        extraActions = listOf(CustomAccessibilityAction("Rotate right") { vm.rotateImage(item.id, 90); true }),
                        trailing = { IconButton(onClick = { vm.rotateImage(item.id, 90) }) { Icon(Icons.Outlined.RotateRight, "Rotate") } },
                    )
                }
            }
        }
    }
}
