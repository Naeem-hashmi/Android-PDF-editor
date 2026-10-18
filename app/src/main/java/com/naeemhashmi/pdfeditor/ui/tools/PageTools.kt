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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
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
import com.naeemhashmi.pdfeditor.core.files.FileStore
import com.naeemhashmi.pdfeditor.core.files.OutputFile
import com.naeemhashmi.pdfeditor.core.pdf.PdfEngine
import com.naeemhashmi.pdfeditor.ui.AppViewModel
import com.naeemhashmi.pdfeditor.ui.JobResult
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.components.ActionBar
import com.naeemhashmi.pdfeditor.ui.components.ChoiceChips
import com.naeemhashmi.pdfeditor.ui.components.InfoNote
import com.naeemhashmi.pdfeditor.ui.components.PrimaryButton
import com.naeemhashmi.pdfeditor.ui.components.ToolScaffold
import java.io.File

private const val PDF = "application/pdf"

private fun pages(n: Int) = "$n page${if (n == 1) "" else "s"}"

/** Organize PDF: the full page editor with drag-and-drop. */
@Composable
fun OrganizeScreen(app: AppViewModel, vm: ToolViewModel, onBack: () -> Unit) {
    val pickFirst = rememberPdfPicker(multiple = false) { vm.importPdfs(it) }
    val pickMore = rememberPdfPicker(multiple = true) { vm.importPdfs(it, append = true) }
    val (pickPhotos, _) = rememberImagePickers { vm.importImagesAsPages(it) }
    var menuOpen by remember { mutableStateOf(false) }

    ToolScaffold(
        title = Tool.ORGANIZE.title,
        onBack = onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        actions = {
            if (vm.pdf != null) {
                Box {
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Outlined.Add, contentDescription = "Add pages") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Blank page") }, leadingIcon = { Icon(Icons.AutoMirrored.Outlined.NoteAdd, null) },
                            onClick = { menuOpen = false; vm.addBlankPage() },
                        )
                        DropdownMenuItem(
                            text = { Text("Pages from another PDF") }, leadingIcon = { Icon(Icons.Outlined.PictureAsPdf, null) },
                            onClick = { menuOpen = false; pickMore() },
                        )
                        DropdownMenuItem(
                            text = { Text("Images as pages") }, leadingIcon = { Icon(Icons.Outlined.AddPhotoAlternate, null) },
                            onClick = { menuOpen = false; pickPhotos() },
                        )
                    }
                }
            }
        },
        bottomBar = {
            if (vm.pdf != null) ActionBar {
                SelectionActions(vm, allowStructureEdits = true)
                PrimaryButton("Save PDF · ${pages(vm.pages.size)}", enabled = vm.pages.isNotEmpty() && !vm.importing, icon = Icons.Outlined.Save, onClick = {
                    val sources = vm.pdfs.map { it.picked.file }
                    val base = FileStore.baseName(vm.pdf!!.picked.displayName)
                    val items = vm.pages.toList()
                    app.start(Tool.ORGANIZE.title) {
                        val out = File(app.fileStore.newJobDir(), "${base}_organized.pdf")
                        PdfEngine.assemble(sources, vm.pageSpecs(items), out) { d, t -> step(d, t, "Page $d of $t") }
                        JobResult("PDF saved", "Your new PDF has ${pages(items.size)}.", listOf(OutputFile(out, PDF)))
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
                            "Long-press a page and drag it to move it. Tap pages to select them. " +
                                "With TalkBack, open the actions menu on a page to move, rotate, duplicate or delete it.",
                        )
                    }
                    selectionHeader(vm, "Select pages, then rotate, duplicate or delete them together.")
                }
            }
        }
    }
}

/** Icon buttons acting on the selection. Hidden until something is selected (except rotate). */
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
fun PageSelectScreen(app: AppViewModel, vm: ToolViewModel, tool: Tool, onBack: () -> Unit) {
    val pick = rememberPdfPicker(multiple = false) { vm.importPdfs(it) }
    var separateFiles by rememberSaveable { mutableStateOf(false) }
    val selected = vm.selectedCount
    val total = vm.pages.size

    ToolScaffold(
        title = tool.title,
        onBack = onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        bottomBar = {
            val pdf = vm.pdf ?: return@ToolScaffold
            val base = FileStore.baseName(pdf.picked.displayName)
            ActionBar {
                when (tool) {
                    Tool.REMOVE_PAGES -> PrimaryButton(
                        if (selected == 0) "Select pages to remove" else "Remove ${pages(selected)}",
                        enabled = selected in 1 until total,
                        onClick = {
                            val keep = vm.pages.filter { !it.selected }
                            app.start(tool.title) {
                                val out = File(app.fileStore.newJobDir(), "${base}_pages_removed.pdf")
                                PdfEngine.assemble(listOf(pdf.picked.file), vm.pageSpecs(keep), out) { d, t -> step(d, t, "Page $d of $t") }
                                JobResult("Pages removed", "Removed ${pages(selected)}. ${pages(keep.size)} left.", listOf(OutputFile(out, PDF)))
                            }
                        },
                    )
                    Tool.EXTRACT_PAGES -> {
                        ChoiceChips("Save as", listOf(false, true), separateFiles, { separateFiles = it }) {
                            if (it) "A PDF for each page" else "One PDF"
                        }
                        PrimaryButton(
                            if (selected == 0) "Select pages to extract" else "Extract ${pages(selected)}",
                            enabled = selected > 0,
                            onClick = {
                                val chosen = vm.pages.filter { it.selected }
                                val separate = separateFiles
                                app.start(tool.title) {
                                    val dir = app.fileStore.newJobDir()
                                    val outputs = if (separate) {
                                        chosen.mapIndexed { i, page ->
                                            step(i, chosen.size, "Saving page ${i + 1} of ${chosen.size}")
                                            val out = File(dir, "${base}_page_${page.pageIndex + 1}.pdf")
                                            PdfEngine.assemble(listOf(pdf.picked.file), vm.pageSpecs(listOf(page)), out)
                                            OutputFile(out, PDF)
                                        }
                                    } else {
                                        val out = File(dir, "${base}_extracted.pdf")
                                        PdfEngine.assemble(listOf(pdf.picked.file), vm.pageSpecs(chosen), out) { d, t -> step(d, t, "Page $d of $t") }
                                        listOf(OutputFile(out, PDF))
                                    }
                                    JobResult("Pages extracted", "Extracted ${pages(chosen.size)}.", outputs)
                                }
                            },
                        )
                    }
                    else -> {
                        SelectionActions(vm, allowStructureEdits = false)
                        PrimaryButton("Save rotated PDF", enabled = vm.pages.any { it.rotation != 0 }, icon = Icons.Outlined.Save, onClick = {
                            val items = vm.pages.toList()
                            app.start(tool.title) {
                                val out = File(app.fileStore.newJobDir(), "${base}_rotated.pdf")
                                PdfEngine.assemble(listOf(pdf.picked.file), vm.pageSpecs(items), out) { d, t -> step(d, t, "Page $d of $t") }
                                JobResult("PDF rotated", "Rotated ${pages(items.count { it.rotation != 0 })}.", listOf(OutputFile(out, PDF)))
                            }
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
                    Tool.REMOVE_PAGES -> "Tap the pages you want to delete."
                    Tool.EXTRACT_PAGES -> "Tap the pages you want to copy into a new PDF."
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
