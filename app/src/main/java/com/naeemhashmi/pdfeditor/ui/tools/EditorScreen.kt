package com.naeemhashmi.pdfeditor.ui.tools

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.storage.FileStore
import com.naeemhashmi.pdfeditor.core.tasks.BoxDto
import com.naeemhashmi.pdfeditor.core.tasks.EditItem
import com.naeemhashmi.pdfeditor.core.tasks.EditPdfSpec
import com.naeemhashmi.pdfeditor.core.tasks.Folders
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
import java.io.File

private enum class EditMode(val label: String, val icon: ImageVector) {
    SELECT("Move", Icons.Outlined.PanTool),
    PEN("Pen", Icons.Outlined.Edit),
    HIGHLIGHT("Highlight", Icons.Outlined.BorderColor),
    TEXT("Text", Icons.Outlined.TextFields),
    RECT("Box", Icons.Outlined.CropSquare),
    ELLIPSE("Oval", Icons.Outlined.Circle),
    LINE("Line", Icons.Outlined.HorizontalRule),
    ARROW("Arrow", Icons.AutoMirrored.Filled.ArrowForward),
}

private val PALETTE = listOf(
    "Black" to 0xFF000000, "Blue" to 0xFF1E4FD8, "Red" to 0xFFD32F2F, "Green" to 0xFF2E7D32, "Yellow" to 0xFFFFD600, "White" to 0xFFFFFFFF,
)

private fun EditItem.bounds(pageW: Float, pageH: Float): BoxDto = when (this) {
    is EditItem.Text -> {
        val lines = text.lines()
        val w = lines.maxOf { it.length } * sizePt * 0.55f / pageW
        val h = lines.size * sizePt * 1.2f / pageH
        BoxDto(page, x, y, x + w, y + h)
    }
    is EditItem.Image -> box
    is EditItem.Shape -> BoxDto(page, minOf(box.left, box.right), minOf(box.top, box.bottom), maxOf(box.left, box.right), maxOf(box.top, box.bottom))
    is EditItem.Ink -> {
        val xs = points.filterIndexed { i, _ -> i % 2 == 0 }
        val ys = points.filterIndexed { i, _ -> i % 2 == 1 }
        BoxDto(page, xs.min(), ys.min(), xs.max(), ys.max())
    }
}

private fun EditItem.moved(dx: Float, dy: Float): EditItem = when (this) {
    is EditItem.Text -> copy(x = x + dx, y = y + dy)
    is EditItem.Image -> copy(box = box.copy(left = box.left + dx, right = box.right + dx, top = box.top + dy, bottom = box.bottom + dy))
    is EditItem.Shape -> copy(box = box.copy(left = box.left + dx, right = box.right + dx, top = box.top + dy, bottom = box.bottom + dy))
    is EditItem.Ink -> copy(points = points.mapIndexed { i, v -> if (i % 2 == 0) v + dx else v + dy })
}

private fun EditItem.scaled(factor: Float): EditItem = when (this) {
    is EditItem.Text -> copy(sizePt = (sizePt * factor).coerceIn(6f, 96f))
    is EditItem.Image -> {
        val cx = (box.left + box.right) / 2; val cy = (box.top + box.bottom) / 2
        val hw = (box.right - box.left) / 2 * factor; val hh = (box.bottom - box.top) / 2 * factor
        copy(box = box.copy(left = cx - hw, right = cx + hw, top = cy - hh, bottom = cy + hh))
    }
    else -> this
}

private fun EditItem.describe(): String = when (this) {
    is EditItem.Text -> "Text \"${text.take(30)}\""
    is EditItem.Image -> "Image or signature"
    is EditItem.Shape -> when (kind) { "ellipse" -> "Oval"; "line" -> "Line"; "arrow" -> "Arrow"; else -> "Box" }
    is EditItem.Ink -> if (highlighter) "Highlight" else "Drawing"
}

/**
 * Edit PDF and Sign PDF. Draw directly on the page, or use the buttons below the page to add,
 * move, resize and delete items (the accessible path for screen-reader users).
 */
@Composable
fun EditorScreen(host: ToolHost, vm: ToolViewModel, tool: Tool) {
    val context = LocalContext.current
    val announce = rememberAnnouncer()
    val pick = rememberPdfPicker(multiple = false) { vm.importPdfs(it) }
    var mode by rememberSaveable { mutableStateOf(if (tool == Tool.SIGN) EditMode.SELECT else EditMode.PEN) }
    var color by rememberSaveable { mutableStateOf(PALETTE[1].second) }
    var width by rememberSaveable { mutableStateOf(2f) }
    var selected by remember { mutableStateOf<Int?>(null) }
    var textDialog by remember { mutableStateOf<Offset?>(null) }
    var showSignature by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pageIndex = vm.editPage.coerceIn(0, (vm.pages.size - 1).coerceAtLeast(0))
    val renderer = vm.renderer(0)
    val bitmap = rememberPageBitmap(renderer, pageIndex)
    val pageSize by produceState(Size(595f, 842f), renderer, pageIndex) {
        renderer?.let { r -> val (w, h) = r.pageSize(pageIndex); value = Size(w.toFloat(), h.toFloat()) }
    }
    val imageCache = remember { mutableStateMapOf<String, ImageBitmap>() }
    var draft by remember { mutableStateOf<EditItem?>(null) }

    fun placeImage(file: File, widthFraction: Float) {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, opts)
        val aspect = if (opts.outWidth > 0) opts.outHeight.toFloat() / opts.outWidth else 0.4f
        val h = widthFraction * aspect * pageSize.width / pageSize.height
        vm.addItem(EditItem.Image(pageIndex, file.path, BoxDto(pageIndex, 0.5f - widthFraction / 2, 0.5f - h / 2, 0.5f + widthFraction / 2, 0.5f + h / 2)))
        selected = vm.editItems.lastIndex
        mode = EditMode.SELECT
        announce("Added to the middle of the page. Use the arrows below to move it.")
    }
    val pickImage = rememberPhotoPicker { uris ->
        uris.firstOrNull()?.let { uri -> scope.launch { val f = withContext(Dispatchers.IO) { host.app.fileStore.import(uri) }; placeImage(f.file, 0.4f) } }
    }

    ToolScaffold(
        title = tool.title, help = tool.help, onBack = host.onBack, message = vm.message, onMessageShown = { vm.message = null }, confirmDiscard = vm.hasWork,
        actions = {
            if (vm.pdf != null) {
                IconButton(onClick = { vm.undo(); selected = null }, enabled = vm.editItems.isNotEmpty()) { Icon(Icons.AutoMirrored.Filled.Undo, "Undo") }
                IconButton(onClick = { vm.redo() }, enabled = vm.canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, "Redo") }
            }
        },
        bottomBar = {
            val pdf = vm.pdf ?: return@ToolScaffold
            ActionBar {
                PrimaryButton(if (tool == Tool.SIGN) "Save signed PDF" else "Save PDF", enabled = vm.editItems.isNotEmpty(), onClick = {
                    val items = vm.editItems.toList()
                    val base = FileStore.baseName(pdf.picked.displayName)
                    host.start { stage ->
                        val staged = items.map { if (it is EditItem.Image) it.copy(path = stage.stage(File(it.path), File(it.path).name)) else it }
                        EditPdfSpec(
                            tool.name, "${if (tool == Tool.SIGN) "Sign" else "Edit"} ${pdf.picked.displayName}",
                            stage.stage(pdf.picked.file, pdf.picked.displayName), staged,
                            "${base}_${if (tool == Tool.SIGN) "signed" else "edited"}.pdf", if (tool == Tool.SIGN) Folders.SIGNED else Folders.EDITED,
                        )
                    }
                })
            }
        },
    ) { padding ->
        if (vm.pdf == null) {
            Column(Modifier.padding(padding)) { PickPdfPrompt(tool, pick) }
            return@ToolScaffold
        }
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            // Tool modes.
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EditMode.entries.forEach { m ->
                    FilterChip(
                        selected = mode == m, onClick = { mode = m; selected = null },
                        label = { Text(m.label) }, leadingIcon = { Icon(m.icon, null, Modifier.size(18.dp)) },
                        modifier = Modifier.semantics { role = Role.RadioButton; this.selected = mode == m },
                    )
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                PALETTE.forEach { (name, value) ->
                    Box(
                        Modifier.padding(4.dp).size(36.dp).background(Color(value), CircleShape)
                            .border(if (color == value) 3.dp else 1.dp, if (color == value) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                            .semantics { contentDescription = "$name color"; role = Role.RadioButton; this.selected = color == value }
                            .pointerInput(Unit) { detectTapGestures { color = value } },
                    )
                }
                listOf(1f to "Thin", 2f to "Medium", 4f to "Thick").forEach { (w, label) ->
                    FilterChip(selected = width == w, onClick = { width = w }, label = { Text(label) }, modifier = Modifier.padding(start = 4.dp))
                }
            }

            PageSwitcher(pageIndex, vm.pages.size) { vm.editPage = it; selected = null }

            val gestures = Modifier
                .pointerInput(mode, pageIndex, color, width) {
                    val w = size.width.toFloat(); val h = size.height.toFloat()
                    when (mode) {
                        EditMode.TEXT -> detectTapGestures { p -> textDialog = Offset(p.x / w, p.y / h) }
                        EditMode.SELECT -> detectTapGestures { p ->
                            val fx = p.x / w; val fy = p.y / h
                            selected = vm.editItems.indices.lastOrNull { i ->
                                val it = vm.editItems[i]
                                it.page == pageIndex && it.bounds(pageSize.width, pageSize.height).let { b -> fx in b.left - 0.02f..b.right + 0.02f && fy in b.top - 0.02f..b.bottom + 0.02f }
                            }
                        }
                        EditMode.PEN, EditMode.HIGHLIGHT -> detectDragGestures(
                            onDragStart = { p -> draft = EditItem.Ink(pageIndex, listOf(p.x / w, p.y / h), if (mode == EditMode.HIGHLIGHT) 0xFFFFD600 else color, if (mode == EditMode.HIGHLIGHT) 12f else width * 1.5f, mode == EditMode.HIGHLIGHT) },
                            onDrag = { change, _ -> (draft as? EditItem.Ink)?.let { d -> draft = d.copy(points = d.points + listOf(change.position.x / w, change.position.y / h)) } },
                            onDragEnd = { draft?.let { vm.addItem(it) }; draft = null },
                        )
                        else -> detectDragGestures(
                            onDragStart = { p ->
                                val kind = when (mode) { EditMode.ELLIPSE -> "ellipse"; EditMode.LINE -> "line"; EditMode.ARROW -> "arrow"; else -> "rect" }
                                draft = EditItem.Shape(pageIndex, kind, BoxDto(pageIndex, p.x / w, p.y / h, p.x / w, p.y / h), color, width)
                            },
                            onDrag = { change, _ -> (draft as? EditItem.Shape)?.let { d -> draft = d.copy(box = d.box.copy(right = change.position.x / w, bottom = change.position.y / h)) } },
                            onDragEnd = { draft?.let { vm.addItem(it) }; draft = null },
                        )
                    }
                }
                .pointerInput(mode, selected, pageIndex) {
                    if (mode != EditMode.SELECT) return@pointerInput
                    val w = size.width.toFloat(); val h = size.height.toFloat()
                    detectDragGestures { change, drag ->
                        val i = selected ?: return@detectDragGestures
                        change.consume()
                        vm.editItems[i] = vm.editItems[i].moved(drag.x / w, drag.y / h)
                    }
                }

            PageWorkArea(
                bitmap, "Page ${pageIndex + 1}. ${vm.editItems.count { it.page == pageIndex }} items added. Use the buttons below to add items without drawing.",
                gestures = gestures,
            ) {
                val scale = size.width / pageSize.width
                (vm.editItems.filter { it.page == pageIndex } + listOfNotNull(draft)).forEach { item ->
                    drawItem(item, scale, imageCache)
                }
                selected?.let { i -> vm.editItems.getOrNull(i) }?.takeIf { it.page == pageIndex }?.let { item ->
                    val b = item.bounds(pageSize.width, pageSize.height)
                    drawRect(
                        Color(0xFF1E88E5), Offset(b.left * size.width - 4, b.top * size.height - 4),
                        Size((b.right - b.left) * size.width + 8, (b.bottom - b.top) * size.height + 8), style = Stroke(2f),
                    )
                }
            }

            // Accessible editing: add items with buttons and adjust the selected one.
            SectionTitle("Add to this page")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                TextButton(onClick = { textDialog = Offset(0.1f, 0.1f) }) { Icon(Icons.Outlined.TextFields, null); Text(" Text") }
                TextButton(onClick = { showSignature = true }) { Icon(Icons.Outlined.Draw, null); Text(" Signature") }
                TextButton(onClick = pickImage) { Icon(Icons.Outlined.AddPhotoAlternate, null); Text(" Image") }
            }
            selected?.let { i -> vm.editItems.getOrNull(i) }?.let { item ->
                SectionTitle("Selected: ${item.describe()}")
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    val step = 0.02f
                    IconButton(onClick = { vm.editItems[selected!!] = item.moved(-step, 0f) }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Move left") }
                    IconButton(onClick = { vm.editItems[selected!!] = item.moved(0f, -step) }) { Icon(Icons.Outlined.KeyboardArrowUp, "Move up") }
                    IconButton(onClick = { vm.editItems[selected!!] = item.moved(0f, step) }) { Icon(Icons.Outlined.KeyboardArrowDown, "Move down") }
                    IconButton(onClick = { vm.editItems[selected!!] = item.moved(step, 0f) }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Move right") }
                    if (item is EditItem.Image || item is EditItem.Text) {
                        IconButton(onClick = { vm.editItems[selected!!] = item.scaled(0.85f) }) { Icon(Icons.Outlined.Remove, "Smaller") }
                        IconButton(onClick = { vm.editItems[selected!!] = item.scaled(1.15f) }) { Icon(Icons.Outlined.Add, "Bigger") }
                    }
                    IconButton(onClick = { vm.editItems.removeAt(selected!!); selected = null; announce("Deleted") }) { Icon(Icons.Outlined.Delete, "Delete") }
                }
            }
            val onPage = vm.editItems.withIndex().filter { it.value.page == pageIndex }
            if (onPage.isNotEmpty()) {
                SectionTitle("On this page")
                onPage.forEach { (i, item) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item.describe(), Modifier.weight(1f))
                        TextButton(onClick = { selected = i; mode = EditMode.SELECT }) { Text(if (selected == i) "Selected" else "Select") }
                    }
                }
            }
            if (tool == Tool.SIGN && vm.editItems.isEmpty()) InfoNote("Tap Signature to draw, type or reuse your signature. It is placed in the middle of the page; drag it or use the arrows to move it.")
        }
    }

    textDialog?.let { at ->
        TextItemDialog(
            initialColor = color,
            onDismiss = { textDialog = null },
            onAdd = { text, size, bold, c, preset ->
                val pos = when (preset) { 1 -> Offset(0.1f, 0.06f); 2 -> Offset(0.1f, 0.47f); 3 -> Offset(0.1f, 0.9f); else -> at }
                vm.addItem(EditItem.Text(pageIndex, pos.x, pos.y, text, size, c, bold))
                selected = vm.editItems.lastIndex
                textDialog = null
            },
        )
    }
    if (showSignature) SignatureDialog(onDismiss = { showSignature = false }) { file -> showSignature = false; placeImage(file, 0.32f) }
}

private fun DrawScope.drawItem(item: EditItem, scale: Float, cache: MutableMap<String, ImageBitmap>) {
    val w = size.width; val h = size.height
    when (item) {
        is EditItem.Text -> {
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = item.color.toInt(); textSize = item.sizePt * scale; isFakeBoldText = item.bold
            }
            item.text.lines().forEachIndexed { n, line ->
                drawContext.canvas.nativeCanvas.drawText(line, item.x * w, item.y * h + item.sizePt * scale * (0.85f + n * 1.2f), paint)
            }
        }
        is EditItem.Image -> {
            val bmp = cache.getOrPut(item.path) { BitmapFactory.decodeFile(item.path)?.asImageBitmap() ?: return }
            drawImage(
                bmp, dstOffset = androidx.compose.ui.unit.IntOffset((item.box.left * w).toInt(), (item.box.top * h).toInt()),
                dstSize = IntSize(((item.box.right - item.box.left) * w).toInt().coerceAtLeast(1), ((item.box.bottom - item.box.top) * h).toInt().coerceAtLeast(1)),
            )
        }
        is EditItem.Shape -> {
            val c = Color(item.strokeColor)
            val stroke = Stroke(item.strokeWidthPt * scale)
            val l = minOf(item.box.left, item.box.right) * w; val t = minOf(item.box.top, item.box.bottom) * h
            val r = maxOf(item.box.left, item.box.right) * w; val b = maxOf(item.box.top, item.box.bottom) * h
            when (item.kind) {
                "ellipse" -> drawOval(c, Offset(l, t), Size(r - l, b - t), style = stroke)
                "line", "arrow" -> {
                    val start = Offset(item.box.left * w, item.box.top * h)
                    val end = Offset(item.box.right * w, item.box.bottom * h)
                    drawLine(c, start, end, item.strokeWidthPt * scale, StrokeCap.Round)
                    if (item.kind == "arrow") {
                        val angle = kotlin.math.atan2(end.y - start.y, end.x - start.x)
                        val len = (item.strokeWidthPt * 5 + 6) * scale
                        for (d in listOf(-0.45f, 0.45f)) {
                            drawLine(c, end, Offset(end.x - len * kotlin.math.cos(angle + d), end.y - len * kotlin.math.sin(angle + d)), item.strokeWidthPt * scale, StrokeCap.Round)
                        }
                    }
                }
                else -> drawRect(c, Offset(l, t), Size(r - l, b - t), style = stroke)
            }
        }
        is EditItem.Ink -> {
            if (item.points.size < 4) return
            val path = Path().apply {
                moveTo(item.points[0] * w, item.points[1] * h)
                var i = 2
                while (i + 1 < item.points.size) { lineTo(item.points[i] * w, item.points[i + 1] * h); i += 2 }
            }
            drawPath(path, Color(item.color).copy(alpha = if (item.highlighter) 0.35f else 1f), style = Stroke(item.widthPt * scale, cap = StrokeCap.Round))
        }
    }
}

/** Add text: content, size, weight, color and (for screen-reader users) a preset position. */
@Composable
private fun TextItemDialog(initialColor: Long, onDismiss: () -> Unit, onAdd: (String, Float, Boolean, Long, Int) -> Unit) {
    var text by remember { mutableStateOf("") }
    var size by remember { mutableStateOf(14f) }
    var bold by remember { mutableStateOf(false) }
    var color by remember { mutableStateOf(if (initialColor == 0xFFFFFFFF) 0xFF000000 else initialColor) }
    var preset by remember { mutableStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add text") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(text, { text = it }, label = { Text("Text (English or Urdu)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                ChoiceChips("Size", listOf(10f, 14f, 18f, 24f, 32f), size, { size = it }) { "${it.toInt()} pt" }
                ChoiceChips("Color", PALETTE.dropLast(1).map { it.second }, color, { color = it }) { v -> PALETTE.first { it.second == v }.first }
                LabeledSwitch("Bold", bold, { bold = it })
                ChoiceChips("Place at", listOf(0, 1, 2, 3), preset, { preset = it }) {
                    when (it) { 0 -> "Where I tapped"; 1 -> "Top"; 2 -> "Middle"; else -> "Bottom" }
                }
            }
        },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onAdd(text.trim(), size, bold, color, preset) }) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
