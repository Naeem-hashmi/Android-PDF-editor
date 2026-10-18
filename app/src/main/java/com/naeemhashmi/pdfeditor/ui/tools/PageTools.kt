@file:Suppress("DEPRECATION") // Rotate icons must not mirror in RTL: rotation direction is absolute.

package com.naeemhashmi.pdfeditor.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.RotateLeft
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.storage.FileStore
import com.naeemhashmi.pdfeditor.core.tasks.AssembleSpec
import com.naeemhashmi.pdfeditor.core.tasks.Folders
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.common.AddPagesAction
import com.naeemhashmi.pdfeditor.ui.common.AddPagesMenuItems
import com.naeemhashmi.pdfeditor.ui.scan.rememberScanLauncher
import com.naeemhashmi.pdfeditor.core.image.ImageFilter
import androidx.compose.runtime.LaunchedEffect
import com.naeemhashmi.pdfeditor.ui.help
import com.naeemhashmi.pdfeditor.ui.components.ActionBar
import com.naeemhashmi.pdfeditor.ui.components.ChoiceChips
import com.naeemhashmi.pdfeditor.ui.components.InfoNote
import com.naeemhashmi.pdfeditor.ui.components.PrimaryButton
import com.naeemhashmi.pdfeditor.ui.components.ToolScaffold

private fun pages(n: Int) = "$n page${if (n == 1) "" else "s"}"

/** Organize PDF: the full page editor with drag-and-drop and previews. */
@Composable
fun OrganizeScreen(host: ToolHost, vm: ToolViewModel) {
    val pickFirst = rememberPdfPicker(multiple = false) { vm.importPdfs(it) }
    val pickMore = rememberPdfPicker(multiple = true) { vm.importPdfs(it, append = true) }
    val pickPhotos = rememberPhotoPicker { vm.importImagesAsPages(it) }
    val scanPages = rememberScanLauncher { vm.importImagesAsPages(it, ImageFilter.WHITEN) }
    var menuOpen by remember { mutableStateOf(false) }
    fun add(action: AddPagesAction) = when (action) {
        AddPagesAction.SCAN -> scanPages()
        AddPagesAction.PHOTOS -> pickPhotos()
        AddPagesAction.PDF -> pickMore()
        AddPagesAction.BLANK -> vm.addBlankPage()
    }
    // Opened from "+ Add pages" in the viewer or a task: run the chosen action once the PDF is loaded.
    LaunchedEffect(vm.pdf?.id) {
        if (vm.pdf != null) host.app.pendingAddPages?.let { host.app.pendingAddPages = null; add(it) }
    }

    ToolScaffold(
        title = Tool.ORGANIZE.title, help = Tool.ORGANIZE.help,
        onBack = host.onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        confirmDiscard = vm.hasWork,
        actions = {
            if (vm.pdf != null) {
                Box {
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Outlined.Add, contentDescription = "Add pages") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        AddPagesMenuItems { menuOpen = false; add(it) }
                    }
                }
            }
        },
        bottomBar = {
            val pdf = vm.pdf ?: return@ToolScaffold
            ActionBar {
                SelectionActions(vm, allowStructureEdits = true)
                PrimaryButton("Save PDF · ${pages(vm.pages.size)}", enabled = vm.pages.isNotEmpty() && !vm.importing, icon = Icons.Outlined.Save, onClick = {
                    val base = FileStore.baseName(pdf.picked.displayName)
                    val sources = vm.pdfs.map { it.picked }
                    val items = vm.pages.toList()
                    host.start { stage ->
                        AssembleSpec(
                            Tool.ORGANIZE.name, "Organize ${pdf.picked.displayName}",
                            sources.map { stage.stage(it.file, it.displayName) }, vm.pageDtos(items),
                            "${base}_organized.pdf", Folders.ORGANIZED,
                        )
                    }
                })
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            if (vm.importing) LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = "Loading pages" })
            if (vm.pdf == null) {
                PickPdfPrompt(Tool.ORGANIZE, pickFirst)
            } else {
                PageGrid(vm, reorderable = true, contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 16.dp)) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "organize-hint") {
                        InfoNote(
                            "Tap a page to see it full size. Long-press and drag to move it. Use the round button to select pages. " +
                                "With TalkBack, open the actions menu on a page to move, rotate, duplicate or delete it.",
                        )
                    }
                    selectionHeader(vm, "Select pages, then rotate, duplicate or delete them together.")
                }
            }
        }
    }
}

/** Buttons acting on the selection (or on every page when none is selected, for rotation). */
@Composable
private fun SelectionActions(vm: ToolViewModel, allowStructureEdits: Boolean) {
    val count = vm.selectedCount
    val target = if (count == 0) "all pages" else pages(count)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        LabeledIcon(Icons.Outlined.RotateLeft, "Rotate left", "Rotate $target left") { vm.rotate(-90) }
        LabeledIcon(Icons.Outlined.RotateRight, "Rotate right", "Rotate $target right") { vm.rotate(90) }
        if (allowStructureEdits) {
            LabeledIcon(Icons.Outlined.ContentCopy, "Duplicate", "Duplicate $target", enabled = count > 0) { vm.duplicatePages() }
            LabeledIcon(Icons.Outlined.Delete, "Delete", "Delete $target", enabled = count > 0 && count < vm.pages.size) { vm.deletePages() }
        }
    }
}

@Composable
private fun LabeledIcon(icon: ImageVector, label: String, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.semantics { contentDescription = description }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null)
            Text(label)
        }
    }
}

/** Remove pages, Extract pages and Rotate PDF share one page-picking screen. */
@Composable
fun PageSelectScreen(host: ToolHost, vm: ToolViewModel, tool: Tool) {
    val pick = rememberPdfPicker(multiple = false) { vm.importPdfs(it) }
    var separateFiles by rememberSaveable { mutableStateOf(false) }
    val selected = vm.selectedCount
    val total = vm.pages.size

    fun start(items: List<PageItem>, outName: String, folder: String, title: String, separate: Boolean = false) {
        val pdf = vm.pdf ?: return
        host.start { stage ->
            AssembleSpec(tool.name, title, listOf(stage.stage(pdf.picked.file, pdf.picked.displayName)), vm.pageDtos(items), outName, folder, separate)
        }
    }

    ToolScaffold(
        title = tool.title, help = tool.help,
        onBack = host.onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        confirmDiscard = vm.hasWork,
        bottomBar = {
            val pdf = vm.pdf ?: return@ToolScaffold
            val base = FileStore.baseName(pdf.picked.displayName)
            ActionBar {
                when (tool) {
                    Tool.REMOVE_PAGES -> PrimaryButton(
                        if (selected == 0) "Select pages to remove" else "Remove ${pages(selected)}",
                        enabled = selected in 1 until total,
                        onClick = { start(vm.pages.filter { !it.selected }, "${base}_pages_removed.pdf", Folders.ORGANIZED, "Remove pages from ${pdf.picked.displayName}") },
                    )
                    Tool.EXTRACT_PAGES -> {
                        ChoiceChips("Save as", listOf(false, true), separateFiles, { separateFiles = it }) {
                            if (it) "A PDF for each page" else "One PDF"
                        }
                        PrimaryButton(
                            if (selected == 0) "Select pages to extract" else "Extract ${pages(selected)}",
                            enabled = selected > 0,
                            onClick = {
                                start(vm.pages.filter { it.selected }, "${base}_extracted.pdf", Folders.ORGANIZED, "Extract pages from ${pdf.picked.displayName}", separateFiles)
                            },
                        )
                    }
                    else -> {
                        SelectionActions(vm, allowStructureEdits = false)
                        PrimaryButton("Save rotated PDF", enabled = vm.pages.any { it.rotation != 0 }, icon = Icons.Outlined.Save, onClick = {
                            start(vm.pages.toList(), "${base}_rotated.pdf", Folders.EDITED, "Rotate ${pdf.picked.displayName}")
                        })
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            if (vm.importing) LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = "Loading pages" })
            if (vm.pdf == null) {
                PickPdfPrompt(tool, pick)
            } else {
                val hint = when (tool) {
                    Tool.REMOVE_PAGES -> "Select the pages you want to delete. Tap a page to preview it."
                    Tool.EXTRACT_PAGES -> "Select the pages to copy into a new PDF. Tap a page to preview it."
                    else -> "Select pages to rotate, or rotate all pages when none are selected."
                }
                PageGrid(vm, reorderable = false, contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 16.dp)) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "file") {
                        FileCard(vm.pdf!!.picked.displayName, fileDetails(vm.pdf!!), onChange = pick)
                    }
                    selectionHeader(vm, hint)
                }
            }
        }
    }
}
