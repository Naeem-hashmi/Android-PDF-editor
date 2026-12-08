package com.naeemhashmi.pdfeditor.ui.tools

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import com.naeemhashmi.pdfeditor.ui.common.MenuIconButton as IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import com.naeemhashmi.pdfeditor.ui.common.MenuTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.pdf.FieldType
import com.naeemhashmi.pdfeditor.core.pdf.FormField
import com.naeemhashmi.pdfeditor.core.pdf.PdfForms
import com.naeemhashmi.pdfeditor.core.pdf.PdfPageTools
import com.naeemhashmi.pdfeditor.core.storage.FileStore
import com.naeemhashmi.pdfeditor.core.tasks.BoxDto
import com.naeemhashmi.pdfeditor.core.tasks.CropSpec
import com.naeemhashmi.pdfeditor.core.tasks.FillFormSpec
import com.naeemhashmi.pdfeditor.core.tasks.RedactSpec
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.help
import com.naeemhashmi.pdfeditor.ui.components.ActionBar
import com.naeemhashmi.pdfeditor.ui.components.ChoiceChips
import com.naeemhashmi.pdfeditor.ui.components.InfoNote
import com.naeemhashmi.pdfeditor.ui.components.PrimaryButton
import com.naeemhashmi.pdfeditor.ui.components.SectionTitle
import com.naeemhashmi.pdfeditor.ui.components.ToolScaffold
import com.naeemhashmi.pdfeditor.ui.components.rememberAnnouncer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun MarginSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Text("$label: ${(value * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
    Slider(
        value, onChange, valueRange = 0f..0.45f,
        modifier = Modifier.semantics { contentDescription = "$label margin"; stateDescription = "${(value * 100).toInt()} percent" },
    )
}

@Composable
fun CropScreen(host: ToolHost, vm: ToolViewModel) {
    val pick = rememberPdfPicker(multiple = false) { vm.importPdfs(it) }
    var left by rememberSaveable { mutableFloatStateOf(0.05f) }
    var top by rememberSaveable { mutableFloatStateOf(0.05f) }
    var right by rememberSaveable { mutableFloatStateOf(0.05f) }
    var bottom by rememberSaveable { mutableFloatStateOf(0.05f) }
    var allPages by rememberSaveable { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val announce = rememberAnnouncer()
    val page = vm.editPage.coerceIn(0, (vm.pages.size - 1).coerceAtLeast(0))
    val bitmap = rememberPageBitmap(vm.renderer(0), page, 1200)

    ToolScaffold(
        title = Tool.CROP.title, help = Tool.CROP.help, onBack = host.onBack, message = vm.message, onMessageShown = { vm.message = null }, confirmDiscard = vm.hasWork,
        bottomBar = {
            val pdf = vm.pdf ?: return@ToolScaffold
            ActionBar {
                PrimaryButton(if (allPages) "Crop all pages" else "Crop page ${page + 1}", onClick = {
                    val margins = floatArrayOf(left, top, right, bottom)
                    val pages = if (allPages) emptyList() else listOf(page)
                    host.start { stage ->
                        CropSpec(Tool.CROP.name, "Crop ${pdf.picked.displayName}", stage.stage(pdf.picked.file, pdf.picked.displayName), margins[0], margins[1], margins[2], margins[3], pages, "${FileStore.baseName(pdf.picked.displayName)}_cropped.pdf")
                    }
                })
            }
        },
    ) { padding ->
        if (vm.pdf == null) { Column(Modifier.padding(padding)) { PickPdfPrompt(Tool.CROP, pick) }; return@ToolScaffold }
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
            PageSwitcher(page, vm.pages.size) { vm.editPage = it }
            PageWorkArea(bitmap, "Page ${page + 1} with the crop area outlined", Modifier.padding(horizontal = 32.dp)) {
                val dim = Color(0x88000000)
                val l = left * size.width; val t = top * size.height
                val r = size.width - right * size.width; val b = size.height - bottom * size.height
                drawRect(dim, Offset.Zero, Size(size.width, t))
                drawRect(dim, Offset(0f, b), Size(size.width, size.height - b))
                drawRect(dim, Offset(0f, t), Size(l, b - t))
                drawRect(dim, Offset(r, t), Size(size.width - r, b - t))
                drawRect(Color(0xFF1E88E5), Offset(l, t), Size(r - l, b - t), style = Stroke(3f))
            }
            TextButton(onClick = {
                scope.launch {
                    val m = vm.renderer(0)?.let { PdfPageTools.detectMargins(it, page) } ?: return@launch
                    left = m[0]; top = m[1]; right = m[2]; bottom = m[3]
                    announce("Margins detected")
                }
            }) { Icon(Icons.Outlined.AutoFixHigh, null); Text(" Detect margins automatically") }
            MarginSlider("Left", left) { left = it }
            MarginSlider("Top", top) { top = it }
            MarginSlider("Right", right) { right = it }
            MarginSlider("Bottom", bottom) { bottom = it }
            ChoiceChips("Apply to", listOf(true, false), allPages, { allPages = it }) { if (it) "All pages" else "This page only" }
            InfoNote("Cropping hides the margins; nothing is deleted, so you can undo it later with another crop.")
        }
    }
}

@Composable
fun RedactScreen(host: ToolHost, vm: ToolViewModel) {
    val pick = rememberPdfPicker(multiple = false) { vm.importPdfs(it) }
    val announce = rememberAnnouncer()
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var draft by remember { mutableStateOf<BoxDto?>(null) }
    val page = vm.editPage.coerceIn(0, (vm.pages.size - 1).coerceAtLeast(0))
    val bitmap = rememberPageBitmap(vm.renderer(0), page, 1600)

    ToolScaffold(
        title = Tool.REDACT.title, help = Tool.REDACT.help, onBack = host.onBack, message = vm.message, onMessageShown = { vm.message = null },
        confirmDiscard = vm.hasWork || vm.redactBoxes.isNotEmpty(),
        bottomBar = {
            val pdf = vm.pdf ?: return@ToolScaffold
            ActionBar {
                PrimaryButton("Redact ${vm.redactBoxes.size} area${if (vm.redactBoxes.size == 1) "" else "s"}", enabled = vm.redactBoxes.isNotEmpty(), onClick = {
                    val boxes = vm.redactBoxes.toList()
                    host.start { stage -> RedactSpec(Tool.REDACT.name, "Redact ${pdf.picked.displayName}", stage.stage(pdf.picked.file, pdf.picked.displayName), boxes, "${FileStore.baseName(pdf.picked.displayName)}_redacted.pdf") }
                })
            }
        },
    ) { padding ->
        if (vm.pdf == null) { Column(Modifier.padding(padding)) { PickPdfPrompt(Tool.REDACT, pick) }; return@ToolScaffold }
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
            SectionTitle("Find text to black out")
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(query, { query = it }, label = { Text("Name, number, email…") }, singleLine = true, modifier = Modifier.weight(1f))
                IconButton(enabled = query.isNotBlank(), onClick = {
                    val file = vm.pdf?.picked?.file ?: return@IconButton
                    scope.launch {
                        val found = withContext(Dispatchers.IO) { PdfPageTools.findText(file, query) }
                        vm.redactBoxes += found
                        announce(if (found.isEmpty()) "No matches found" else "Marked ${found.size} matches on ${found.map { it.page }.distinct().size} pages")
                    }
                }) { Icon(Icons.Outlined.Search, "Find and mark all") }
            }
            SectionTitle("Or draw boxes on the page")
            PageSwitcher(page, vm.pages.size) { vm.editPage = it }
            PageWorkArea(
                bitmap, "Page ${page + 1}. ${vm.redactBoxes.count { it.page == page }} areas marked. Drag on the page to mark an area.",
                gestures = Modifier.pointerInput(page) {
                    val w = size.width.toFloat(); val h = size.height.toFloat()
                    detectDragGestures(
                        onDragStart = { p -> draft = BoxDto(page, p.x / w, p.y / h, p.x / w, p.y / h) },
                        onDrag = { c, _ -> draft = draft?.copy(right = c.position.x / w, bottom = c.position.y / h) },
                        onDragEnd = {
                            draft?.let { d -> vm.redactBoxes += d.copy(left = minOf(d.left, d.right), right = maxOf(d.left, d.right), top = minOf(d.top, d.bottom), bottom = maxOf(d.top, d.bottom)) }
                            draft = null
                        },
                    )
                },
            ) {
                (vm.redactBoxes.filter { it.page == page } + listOfNotNull(draft)).forEach { b ->
                    drawRect(Color.Black.copy(alpha = 0.75f), Offset(minOf(b.left, b.right) * size.width, minOf(b.top, b.bottom) * size.height),
                        Size(kotlin.math.abs(b.right - b.left) * size.width, kotlin.math.abs(b.bottom - b.top) * size.height))
                }
            }
            val onPage = vm.redactBoxes.withIndex().filter { it.value.page == page }
            onPage.forEachIndexed { n, (i, _) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Area ${n + 1} on page ${page + 1}", Modifier.weight(1f))
                    IconButton(onClick = { vm.redactBoxes.removeAt(i) }) { Icon(Icons.Outlined.Delete, "Remove area ${n + 1}") }
                }
            }
            InfoNote("Redacted pages are turned into images with black boxes, so the hidden text can never be copied or recovered. Other pages stay as they are.")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FillFormScreen(host: ToolHost, vm: ToolViewModel) {
    val pick = rememberPdfPicker(multiple = false) { vm.importPdfs(it) }
    var fields by remember { mutableStateOf<List<FormField>?>(null) }
    val values = remember { mutableStateMapOf<String, String>() }
    var flatten by rememberSaveable { mutableStateOf(false) }
    val pdf = vm.pdf
    LaunchedEffect(pdf?.id) {
        val p = pdf ?: return@LaunchedEffect
        fields = null
        val read = withContext(Dispatchers.IO) { runCatching { PdfForms.read(p.picked.file) }.getOrDefault(emptyList()) }
        values.clear()
        read.forEach { values[it.name] = it.value }
        fields = read
    }
    ToolScaffold(
        title = Tool.FILL_FORM.title, help = Tool.FILL_FORM.help, onBack = host.onBack, message = vm.message, onMessageShown = { vm.message = null }, confirmDiscard = vm.hasWork,
        bottomBar = {
            val p = pdf ?: return@ToolScaffold
            if (fields.isNullOrEmpty()) return@ToolScaffold
            ActionBar {
                PrimaryButton("Save filled form", onClick = {
                    val chosen = values.toMap(); val f = flatten
                    host.start { stage -> FillFormSpec(Tool.FILL_FORM.name, "Fill ${p.picked.displayName}", stage.stage(p.picked.file, p.picked.displayName), chosen, f, "${FileStore.baseName(p.picked.displayName)}_filled.pdf") }
                })
            }
        },
    ) { padding ->
        if (pdf == null) { Column(Modifier.padding(padding)) { PickPdfPrompt(Tool.FILL_FORM, pick) }; return@ToolScaffold }
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FileCard(pdf.picked.displayName, fileDetails(pdf), onChange = pick)
            when {
                fields == null -> LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = "Reading form fields" })
                fields!!.isEmpty() -> InfoNote("This PDF has no fillable fields. Use Edit PDF to type on the page instead.")
                else -> {
                    Text("${fields!!.size} fields", style = MaterialTheme.typography.titleMedium)
                    fields!!.forEach { field ->
                        when (field.type) {
                            FieldType.TEXT -> OutlinedTextField(
                                values[field.name].orEmpty(), { values[field.name] = it }, label = { Text(field.label) },
                                singleLine = !field.multiline, minLines = if (field.multiline) 3 else 1, modifier = Modifier.fillMaxWidth(),
                            )
                            FieldType.CHECKBOX -> Row(
                                Modifier.fillMaxWidth().selectable(values[field.name] == "true", role = Role.Checkbox) {
                                    values[field.name] = if (values[field.name] == "true") "false" else "true"
                                },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = values[field.name] == "true", onCheckedChange = null)
                                Text(field.label, Modifier.padding(start = 8.dp))
                            }
                            FieldType.RADIO -> Column(Modifier.selectableGroup()) {
                                Text(field.label, style = MaterialTheme.typography.titleSmall)
                                field.options.forEach { option ->
                                    Row(
                                        Modifier.fillMaxWidth().selectable(values[field.name] == option, role = Role.RadioButton) { values[field.name] = option },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        RadioButton(selected = values[field.name] == option, onClick = null)
                                        Text(option, Modifier.padding(start = 8.dp))
                                    }
                                }
                            }
                            FieldType.CHOICE -> {
                                var expanded by remember { mutableStateOf(false) }
                                ExposedDropdownMenuBox(expanded, { expanded = it }) {
                                    OutlinedTextField(
                                        values[field.name].orEmpty(), {}, readOnly = true, label = { Text(field.label) },
                                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                                        modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                                    )
                                    if (expanded) com.naeemhashmi.pdfeditor.ui.common.ActionDialog(field.label, onClose = { expanded = false }) {
                                        field.options.forEach { o -> DropdownMenuItem(text = { Text(o) }, onClick = { values[field.name] = o; expanded = false }) }
                                    }
                                }
                            }
                        }
                    }
                    LabeledSwitch("Flatten form", flatten, { flatten = it }, "Turns answers into ordinary page content so they can't be changed")
                }
            }
        }
    }
}
