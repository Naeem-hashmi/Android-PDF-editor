package com.naeemhashmi.pdfeditor.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.files.FileStore
import com.naeemhashmi.pdfeditor.core.files.OutputFile
import com.naeemhashmi.pdfeditor.core.pdf.CompressionLevel
import com.naeemhashmi.pdfeditor.core.pdf.NumberFormat
import com.naeemhashmi.pdfeditor.core.pdf.NumberPosition
import com.naeemhashmi.pdfeditor.core.pdf.PageNumberOptions
import com.naeemhashmi.pdfeditor.core.pdf.PageRanges
import com.naeemhashmi.pdfeditor.core.pdf.PdfCompressor
import com.naeemhashmi.pdfeditor.core.pdf.PdfEngine
import com.naeemhashmi.pdfeditor.core.pdf.WatermarkColor
import com.naeemhashmi.pdfeditor.core.pdf.WatermarkOptions
import com.naeemhashmi.pdfeditor.core.pdf.WatermarkPosition
import com.naeemhashmi.pdfeditor.ui.AppViewModel
import com.naeemhashmi.pdfeditor.ui.JobResult
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.components.ChoiceChips
import com.naeemhashmi.pdfeditor.ui.components.DescribedChoice
import com.naeemhashmi.pdfeditor.ui.components.InfoNote
import com.naeemhashmi.pdfeditor.ui.components.SectionTitle
import java.io.File

private const val PDF = "application/pdf"

private enum class SplitMode { RANGES, EVERY_N, EVERY_PAGE }

@Composable
fun SplitScreen(app: AppViewModel, vm: ToolViewModel, onBack: () -> Unit) {
    var mode by rememberSaveable { mutableStateOf(SplitMode.RANGES) }
    var ranges by rememberSaveable { mutableStateOf("") }
    var everyN by rememberSaveable { mutableStateOf("2") }
    val pdf = vm.pdf
    val n = everyN.toIntOrNull()
    SinglePdfTool(
        Tool.SPLIT, vm, onBack,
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
            val base = FileStore.baseName(p.picked.displayName)
            app.start(Tool.SPLIT.title) {
                val dir = app.fileStore.newJobDir()
                val outs = groups.map { r ->
                    File(dir, if (r.first == r.last) "${base}_page_${r.first + 1}.pdf" else "${base}_pages_${r.first + 1}-${r.last + 1}.pdf")
                }
                PdfEngine.split(p.picked.file, groups.map { it.toList() }, outs) { d, t -> step(d, t, "Saved file $d of $t") }
                JobResult("PDF split", "Created ${outs.size} PDF files.", outs.map { OutputFile(it, PDF) })
            }
        },
    ) {
        ChoiceChips("Split by", SplitMode.entries, mode, { mode = it }) {
            when (it) { SplitMode.RANGES -> "Page ranges"; SplitMode.EVERY_N -> "Every few pages"; SplitMode.EVERY_PAGE -> "Every page" }
        }
        when (mode) {
            SplitMode.RANGES -> {
                OutlinedTextField(
                    value = ranges, onValueChange = { ranges = it },
                    label = { Text("Ranges") },
                    supportingText = { Text("Each range becomes its own PDF. Example: 1-3, 4-6, 9") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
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
fun CompressScreen(app: AppViewModel, vm: ToolViewModel, onBack: () -> Unit) {
    var level by rememberSaveable { mutableStateOf(CompressionLevel.RECOMMENDED) }
    SinglePdfTool(
        Tool.COMPRESS, vm, onBack,
        actionLabel = "Compress PDF",
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val chosen = level
            app.start(Tool.COMPRESS.title) {
                val out = File(app.fileStore.newJobDir(), "${FileStore.baseName(p.picked.displayName)}_compressed.pdf")
                val r = PdfCompressor.compress(p.picked.file, out, chosen) { d, t -> step(d, t, "Optimising page $d of $t") }
                val summary = if (r.alreadyOptimal) {
                    "This PDF is already well optimised. The file was kept at ${FileStore.formatSize(r.originalBytes)}."
                } else {
                    "Reduced from ${FileStore.formatSize(r.originalBytes)} to ${FileStore.formatSize(r.compressedBytes)}, ${r.savedPercent}% smaller."
                }
                JobResult("PDF compressed", summary, listOf(OutputFile(out, PDF)))
            }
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
fun PageNumbersScreen(app: AppViewModel, vm: ToolViewModel, onBack: () -> Unit) {
    var position by rememberSaveable { mutableStateOf(NumberPosition.BOTTOM_CENTER) }
    var format by rememberSaveable { mutableStateOf(NumberFormat.NUMBER) }
    var size by rememberSaveable { mutableFloatStateOf(11f) }
    var start by rememberSaveable { mutableStateOf("1") }
    val startAt = start.toIntOrNull()
    SinglePdfTool(
        Tool.PAGE_NUMBERS, vm, onBack,
        actionLabel = "Add page numbers",
        actionEnabled = startAt != null,
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val options = PageNumberOptions(position, format, startAt ?: 1, size)
            app.start(Tool.PAGE_NUMBERS.title) {
                val out = File(app.fileStore.newJobDir(), "${FileStore.baseName(p.picked.displayName)}_numbered.pdf")
                PdfEngine.addPageNumbers(p.picked.file, out, options) { d, t -> step(d, t, "Numbering page $d of $t") }
                JobResult("Page numbers added", "Numbered ${p.pageCount} pages.", listOf(OutputFile(out, PDF)))
            }
        },
    ) {
        ChoiceChips("Position", NumberPosition.entries, position, { position = it }) {
            (if (it.top) "Top " else "Bottom ") + it.horizontal.name.lowercase()
        }
        ChoiceChips("Format", NumberFormat.entries, format, { format = it }) {
            when (it) { NumberFormat.NUMBER -> "1"; NumberFormat.PAGE_N -> "Page 1"; NumberFormat.PAGE_N_OF_TOTAL -> "Page 1 of N"; NumberFormat.N_SLASH_TOTAL -> "1 / N" }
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
fun WatermarkScreen(app: AppViewModel, vm: ToolViewModel, onBack: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("CONFIDENTIAL") }
    var position by rememberSaveable { mutableStateOf(WatermarkPosition.DIAGONAL) }
    var color by rememberSaveable { mutableStateOf(WatermarkColor.GRAY) }
    var opacity by rememberSaveable { mutableFloatStateOf(0.3f) }
    var size by rememberSaveable { mutableFloatStateOf(60f) }
    val textError = runCatching { PdfEngine.checkStandardFontText(text) }.exceptionOrNull()?.message
    SinglePdfTool(
        Tool.WATERMARK, vm, onBack,
        actionLabel = "Add watermark",
        actionEnabled = text.isNotBlank() && textError == null,
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val options = WatermarkOptions(text, size, opacity, position, color)
            app.start(Tool.WATERMARK.title) {
                val out = File(app.fileStore.newJobDir(), "${FileStore.baseName(p.picked.displayName)}_watermarked.pdf")
                PdfEngine.addWatermark(p.picked.file, out, options) { d, t -> step(d, t, "Stamping page $d of $t") }
                JobResult("Watermark added", "Added \"$text\" to ${p.pageCount} pages.", listOf(OutputFile(out, PDF)))
            }
        },
    ) {
        OutlinedTextField(
            value = text, onValueChange = { text = it.take(80) },
            label = { Text("Watermark text") },
            isError = textError != null,
            supportingText = textError?.let { { Text(it) } },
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
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String, isError: Boolean = false, supporting: String? = null) {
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
                Icon(
                    if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = if (visible) "Hide password" else "Show password",
                )
            }
        },
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    )
}

@Composable
fun ProtectScreen(app: AppViewModel, vm: ToolViewModel, onBack: () -> Unit) {
    var password by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf("") }
    var allowPrint by rememberSaveable { mutableStateOf(true) }
    val mismatch = confirm.isNotEmpty() && confirm != password
    SinglePdfTool(
        Tool.PROTECT, vm, onBack,
        actionLabel = "Protect PDF",
        actionEnabled = password.length >= 4 && password == confirm,
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val pwd = password
            val print = allowPrint
            app.start(Tool.PROTECT.title) {
                report(null, "Encrypting")
                val out = File(app.fileStore.newJobDir(), "${FileStore.baseName(p.picked.displayName)}_protected.pdf")
                PdfEngine.protect(p.picked.file, out, pwd, print)
                JobResult("PDF protected", "The PDF now needs the password to open. Keep the password safe: it cannot be recovered.", listOf(OutputFile(out, PDF)))
            }
        },
    ) {
        PasswordField(password, { password = it }, "Password", supporting = "At least 4 characters")
        PasswordField(confirm, { confirm = it }, "Confirm password", isError = mismatch, supporting = if (mismatch) "Passwords do not match" else null)
        Row(
            Modifier.fillMaxWidth().padding(top = 16.dp).toggleable(value = allowPrint, role = Role.Switch, onValueChange = { allowPrint = it }),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Allow printing", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(checked = allowPrint, onCheckedChange = null)
        }
        InfoNote("Uses AES-256 encryption, the strongest PDF standard.")
    }
}

@Composable
fun UnlockScreen(app: AppViewModel, vm: ToolViewModel, onBack: () -> Unit) {
    var password by rememberSaveable { mutableStateOf("") }
    val locked = vm.pdf?.locked == true
    SinglePdfTool(
        Tool.UNLOCK, vm, onBack,
        actionLabel = "Unlock PDF",
        actionEnabled = !locked || password.isNotEmpty(),
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val pwd = password
            app.start(Tool.UNLOCK.title) {
                report(null, "Removing password")
                val out = File(app.fileStore.newJobDir(), "${FileStore.baseName(p.picked.displayName)}_unlocked.pdf")
                PdfEngine.unlock(p.picked.file, out, pwd)
                JobResult("PDF unlocked", "The password and restrictions were removed.", listOf(OutputFile(out, PDF)))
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
