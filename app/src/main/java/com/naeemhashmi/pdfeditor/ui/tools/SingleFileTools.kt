package com.naeemhashmi.pdfeditor.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.pdf.CompressionLevel
import com.naeemhashmi.pdfeditor.core.pdf.NumberFormat
import com.naeemhashmi.pdfeditor.core.pdf.NumberPosition
import com.naeemhashmi.pdfeditor.core.pdf.PageRanges
import com.naeemhashmi.pdfeditor.core.pdf.PdfPageTools
import com.naeemhashmi.pdfeditor.core.pdf.WatermarkColor
import com.naeemhashmi.pdfeditor.core.pdf.WatermarkPosition
import com.naeemhashmi.pdfeditor.core.storage.FileStore
import com.naeemhashmi.pdfeditor.core.tasks.CompressSpec
import com.naeemhashmi.pdfeditor.core.tasks.MetadataSpec
import com.naeemhashmi.pdfeditor.core.tasks.PageNumbersSpec
import com.naeemhashmi.pdfeditor.core.tasks.PdfASpec
import com.naeemhashmi.pdfeditor.core.tasks.ProtectSpec
import com.naeemhashmi.pdfeditor.core.tasks.RepairSpec
import com.naeemhashmi.pdfeditor.core.tasks.SplitSpec
import com.naeemhashmi.pdfeditor.core.tasks.UnlockSpec
import com.naeemhashmi.pdfeditor.core.tasks.WatermarkSpec
import com.naeemhashmi.pdfeditor.core.text.isRightToLeft
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.components.ChoiceChips
import com.naeemhashmi.pdfeditor.ui.components.DescribedChoice
import com.naeemhashmi.pdfeditor.ui.components.InfoNote
import com.naeemhashmi.pdfeditor.ui.components.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class SplitMode { RANGES, EVERY_N, EVERY_PAGE }

private fun ToolViewModel.base() = FileStore.baseName(pdf!!.picked.displayName)

@Composable
fun SplitScreen(host: ToolHost, vm: ToolViewModel) {
    var mode by rememberSaveable { mutableStateOf(SplitMode.RANGES) }
    var ranges by rememberSaveable { mutableStateOf("") }
    var everyN by rememberSaveable { mutableStateOf("2") }
    val pdf = vm.pdf
    val n = everyN.toIntOrNull()
    SinglePdfTool(
        Tool.SPLIT, vm, host,
        actionLabel = "Split PDF",
        actionEnabled = when (mode) {
            SplitMode.RANGES -> ranges.isNotBlank()
            SplitMode.EVERY_N -> n != null && n >= 1
            SplitMode.EVERY_PAGE -> (pdf?.pageCount ?: 0) > 1
        },
        onAction = {
            val p = pdf ?: return@SinglePdfTool
            val groups = try {
                when (mode) {
                    SplitMode.RANGES -> PageRanges.parse(ranges, p.pageCount)
                    SplitMode.EVERY_N -> PageRanges.everyN(p.pageCount, n!!)
                    SplitMode.EVERY_PAGE -> PageRanges.everyN(p.pageCount, 1)
                }
            } catch (e: PageRanges.InvalidRangeException) {
                vm.message = e.message
                return@SinglePdfTool
            }
            val base = vm.base()
            host.start { stage ->
                SplitSpec(Tool.SPLIT.name, "Split ${p.picked.displayName}", stage.stage(p.picked.file, p.picked.displayName), groups.map { it.toList() }, base)
            }
        },
    ) {
        ChoiceChips("Split by", SplitMode.entries, mode, { mode = it }) {
            when (it) { SplitMode.RANGES -> "Page ranges"; SplitMode.EVERY_N -> "Every few pages"; SplitMode.EVERY_PAGE -> "Every page" }
        }
        when (mode) {
            SplitMode.RANGES -> OutlinedTextField(
                value = ranges, onValueChange = { ranges = it },
                label = { Text("Ranges") },
                supportingText = { Text("Each range becomes its own PDF. Example: 1-3, 4-6, 9") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            SplitMode.EVERY_N -> OutlinedTextField(
                value = everyN, onValueChange = { everyN = it.filter(Char::isDigit).take(4) },
                label = { Text("Pages per file") },
                isError = n == null || n < 1,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            SplitMode.EVERY_PAGE -> InfoNote("Each of the ${pdf?.pageCount ?: 0} pages will become a separate PDF.")
        }
    }
}

@Composable
fun CompressScreen(host: ToolHost, vm: ToolViewModel) {
    var level by rememberSaveable { mutableStateOf(CompressionLevel.RECOMMENDED) }
    SinglePdfTool(
        Tool.COMPRESS, vm, host,
        actionLabel = "Compress PDF",
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val base = vm.base()
            val chosen = level
            host.start { stage -> CompressSpec(Tool.COMPRESS.name, "Compress ${p.picked.displayName}", stage.stage(p.picked.file, p.picked.displayName), chosen.name, "${base}_compressed.pdf") }
        },
    ) {
        SectionTitle("Compression level")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DescribedChoice("Extreme", "Smallest file. Images look softer.", level == CompressionLevel.EXTREME) { level = CompressionLevel.EXTREME }
            DescribedChoice("Recommended", "Good quality and a much smaller file.", level == CompressionLevel.RECOMMENDED) { level = CompressionLevel.RECOMMENDED }
            DescribedChoice("Less", "Almost original quality, smaller savings.", level == CompressionLevel.LESS) { level = CompressionLevel.LESS }
        }
        InfoNote("Compression mostly shrinks photos and scans. PDFs that are only text are usually already small.")
    }
}

@Composable
fun PageNumbersScreen(host: ToolHost, vm: ToolViewModel) {
    var position by rememberSaveable { mutableStateOf(NumberPosition.BOTTOM_CENTER) }
    var format by rememberSaveable { mutableStateOf(NumberFormat.NUMBER) }
    var size by rememberSaveable { mutableFloatStateOf(11f) }
    var start by rememberSaveable { mutableStateOf("1") }
    val startAt = start.toIntOrNull()
    SinglePdfTool(
        Tool.PAGE_NUMBERS, vm, host,
        actionLabel = "Add page numbers",
        actionEnabled = startAt != null,
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val base = vm.base()
            val spec = { input: String ->
                PageNumbersSpec(Tool.PAGE_NUMBERS.name, "Number ${p.picked.displayName}", input, position.name, format.name, startAt ?: 1, size, "${base}_numbered.pdf")
            }
            host.start { stage -> spec(stage.stage(p.picked.file, p.picked.displayName)) }
        },
    ) {
        ChoiceChips("Position", NumberPosition.entries, position, { position = it }) {
            (if (it.top) "Top " else "Bottom ") + it.horizontal.name.lowercase()
        }
        ChoiceChips("Format", NumberFormat.entries, format, { format = it }) {
            when (it) {
                NumberFormat.NUMBER -> "1"; NumberFormat.PAGE_N -> "Page 1"; NumberFormat.PAGE_N_OF_TOTAL -> "Page 1 of N"
                NumberFormat.N_SLASH_TOTAL -> "1 / N"; NumberFormat.URDU -> "صفحہ ۱ از N (Urdu)"
            }
        }
        ChoiceChips("Text size", listOf(9f, 11f, 14f), size, { size = it }) {
            when (it) { 9f -> "Small"; 11f -> "Medium"; else -> "Large" }
        }
        OutlinedTextField(
            value = start, onValueChange = { start = it.filter(Char::isDigit).take(5) },
            label = { Text("First number") },
            isError = startAt == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        )
    }
}

@Composable
fun WatermarkScreen(host: ToolHost, vm: ToolViewModel) {
    var text by rememberSaveable { mutableStateOf("CONFIDENTIAL") }
    var position by rememberSaveable { mutableStateOf(WatermarkPosition.DIAGONAL) }
    var color by rememberSaveable { mutableStateOf(WatermarkColor.GRAY) }
    var opacity by rememberSaveable { mutableFloatStateOf(0.3f) }
    var size by rememberSaveable { mutableFloatStateOf(60f) }
    SinglePdfTool(
        Tool.WATERMARK, vm, host,
        actionLabel = "Add watermark",
        actionEnabled = text.isNotBlank(),
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val base = vm.base()
            val values = listOf(text.trim(), position.name, color.name)
            val numbers = size to opacity
            host.start { stage ->
                WatermarkSpec(
                    Tool.WATERMARK.name, "Watermark ${p.picked.displayName}", stage.stage(p.picked.file, p.picked.displayName),
                    values[0], numbers.first, numbers.second, values[1], values[2], "${base}_watermarked.pdf",
                )
            }
        },
    ) {
        OutlinedTextField(
            value = text, onValueChange = { text = it.take(80) },
            label = { Text("Watermark text") },
            supportingText = { Text(if (text.isRightToLeft()) "Urdu text is drawn with the Nastaliq font" else "English or Urdu") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        )
        ChoiceChips("Position", WatermarkPosition.entries, position, { position = it }) {
            when (it) { WatermarkPosition.DIAGONAL -> "Diagonal"; WatermarkPosition.CENTER -> "Center"; WatermarkPosition.TOP -> "Top"; WatermarkPosition.BOTTOM -> "Bottom" }
        }
        ChoiceChips("Color", WatermarkColor.entries, color, { color = it }) { it.name.lowercase().replaceFirstChar(Char::uppercase) }
        ChoiceChips("Text size", listOf(36f, 60f, 90f), size, { size = it }) {
            when (it) { 36f -> "Small"; 60f -> "Medium"; else -> "Large" }
        }
        SectionTitle("Opacity: ${(opacity * 100).toInt()}%")
        Slider(
            value = opacity, onValueChange = { opacity = it }, valueRange = 0.1f..1f, steps = 8,
            modifier = Modifier.semantics {
                contentDescription = "Opacity"
                stateDescription = "${(opacity * 100).toInt()} percent"
            },
        )
    }
}

@Composable
fun PasswordField(value: String, onChange: (String) -> Unit, label: String, isError: Boolean = false, supporting: String? = null) {
    var visible by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = value, onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        supportingText = supporting?.let { { Text(it) } },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, contentDescription = if (visible) "Hide password" else "Show password")
            }
        },
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    )
}

@Composable
fun LabeledSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit, description: String? = null, enabled: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp).toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            description?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
fun ProtectScreen(host: ToolHost, vm: ToolViewModel) {
    var password by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    var allowPrint by rememberSaveable { mutableStateOf(true) }
    val mismatch = confirm.isNotEmpty() && confirm != password
    SinglePdfTool(
        Tool.PROTECT, vm, host,
        actionLabel = "Protect PDF",
        actionEnabled = password.length >= 4 && password == confirm,
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val base = vm.base()
            val print = allowPrint
            host.start(secret = password) { stage ->
                ProtectSpec(Tool.PROTECT.name, "Protect ${p.picked.displayName}", stage.stage(p.picked.file, p.picked.displayName), print, "${base}_protected.pdf")
            }
        },
    ) {
        PasswordField(password, { password = it }, "Password", supporting = "At least 4 characters")
        PasswordField(confirm, { confirm = it }, "Confirm password", isError = mismatch, supporting = if (mismatch) "Passwords do not match" else null)
        LabeledSwitch("Allow printing", allowPrint, { allowPrint = it })
        InfoNote("Uses AES-256 encryption. The password is kept only in memory while the task runs; it is never saved.")
    }
}

@Composable
fun UnlockScreen(host: ToolHost, vm: ToolViewModel) {
    var password by rememberSaveable { mutableStateOf("") }
    val locked = vm.pdf?.locked == true
    SinglePdfTool(
        Tool.UNLOCK, vm, host,
        actionLabel = "Unlock PDF",
        actionEnabled = !locked || password.isNotEmpty(),
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val base = vm.base()
            host.start(secret = password) { stage ->
                UnlockSpec(Tool.UNLOCK.name, "Unlock ${p.picked.displayName}", stage.stage(p.picked.file, p.picked.displayName), "${base}_unlocked.pdf")
            }
        },
    ) {
        if (locked) {
            PasswordField(password, { password = it }, "Current password")
            InfoNote("You need the current password. This tool does not crack passwords.")
        } else {
            InfoNote("This PDF opens without a password. Unlocking removes any editing or printing restrictions.")
        }
    }
}

@Composable
fun RepairScreen(host: ToolHost, vm: ToolViewModel) {
    SinglePdfTool(
        Tool.REPAIR, vm, host, actionLabel = "Repair PDF",
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val base = vm.base()
            host.start { stage -> RepairSpec(Tool.REPAIR.name, "Repair ${p.picked.displayName}", stage.stage(p.picked.file, p.picked.displayName), "${base}_repaired.pdf") }
        },
    ) {
        InfoNote("Rebuilds the file's internal structure and keeps every page that can be read. If the file opens with a page count above, repair will most likely work.")
    }
}

@Composable
fun PdfAScreen(host: ToolHost, vm: ToolViewModel) {
    var strict by rememberSaveable { mutableStateOf(false) }
    SinglePdfTool(
        Tool.PDF_TO_PDFA, vm, host, actionLabel = "Convert to PDF/A",
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val base = vm.base()
            val s = strict
            host.start { stage -> PdfASpec(Tool.PDF_TO_PDFA.name, "PDF/A ${p.picked.displayName}", stage.stage(p.picked.file, p.picked.displayName), s, "${base}_pdfa.pdf") }
        },
    ) {
        SectionTitle("Mode")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DescribedChoice("Keep text", "Adds PDF/A-2b archive information and keeps selectable text. Best effort: some files may still fail strict validation.", !strict) { strict = false }
            DescribedChoice("Strict (image pages)", "Rebuilds every page as an image. Reliably meets PDF/A-2b, but text is no longer selectable (you can run OCR PDF afterwards).", strict) { strict = true }
        }
    }
}

@Composable
fun MetadataScreen(host: ToolHost, vm: ToolViewModel) {
    var title by rememberSaveable { mutableStateOf("") }
    var author by rememberSaveable { mutableStateOf("") }
    var subject by rememberSaveable { mutableStateOf("") }
    var keywords by rememberSaveable { mutableStateOf("") }
    var removeAll by rememberSaveable { mutableStateOf(false) }
    var details by rememberSaveable { mutableStateOf("") }
    val pdf = vm.pdf
    LaunchedEffect(pdf?.id) {
        val p = pdf ?: return@LaunchedEffect
        val m = withContext(Dispatchers.IO) { runCatching { PdfPageTools.readMetadata(p.picked.file) }.getOrDefault(emptyMap()) }
        title = m["title"].orEmpty(); author = m["author"].orEmpty(); subject = m["subject"].orEmpty(); keywords = m["keywords"].orEmpty()
        details = listOfNotNull(m["creator"]?.takeIf { it.isNotBlank() }?.let { "Created with: $it" }, m["producer"]?.takeIf { it.isNotBlank() }?.let { "Producer: $it" }).joinToString("\n")
    }
    SinglePdfTool(
        Tool.METADATA, vm, host, actionLabel = if (removeAll) "Remove all properties" else "Save properties",
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val base = vm.base()
            val fields = listOf(title, author, subject, keywords)
            val remove = removeAll
            host.start { stage ->
                MetadataSpec(Tool.METADATA.name, "Properties of ${p.picked.displayName}", stage.stage(p.picked.file, p.picked.displayName), fields[0], fields[1], fields[2], fields[3], remove, "${base}_edited.pdf")
            }
        },
    ) {
        LabeledSwitch("Remove all properties", removeAll, { removeAll = it }, "Strips hidden details such as author and software before sharing")
        if (!removeAll) {
            listOf(
                Triple("Title", title) { v: String -> title = v },
                Triple("Author", author) { v: String -> author = v },
                Triple("Subject", subject) { v: String -> subject = v },
                Triple("Keywords", keywords) { v: String -> keywords = v },
            ).forEach { (label, value, set) ->
                OutlinedTextField(value, set, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            }
        }
        if (details.isNotBlank()) InfoNote(details)
    }
}
