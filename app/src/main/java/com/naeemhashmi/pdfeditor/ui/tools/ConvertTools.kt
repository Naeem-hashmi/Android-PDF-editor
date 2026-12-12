package com.naeemhashmi.pdfeditor.ui.tools

import androidx.compose.runtime.remember
import androidx.compose.material.icons.outlined.MoreVert

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.convert.ImageFormat
import com.naeemhashmi.pdfeditor.core.ocr.OcrLanguage
import com.naeemhashmi.pdfeditor.core.ocr.OcrMode
import com.naeemhashmi.pdfeditor.core.storage.FileStore
import com.naeemhashmi.pdfeditor.core.tasks.CompareSpec
import com.naeemhashmi.pdfeditor.core.tasks.ExtractTextSpec
import com.naeemhashmi.pdfeditor.core.tasks.OcrPdfSpec
import com.naeemhashmi.pdfeditor.core.tasks.OfficeToPdfSpec
import com.naeemhashmi.pdfeditor.core.tasks.PdfToExcelSpec
import com.naeemhashmi.pdfeditor.core.tasks.PdfToImagesSpec
import com.naeemhashmi.pdfeditor.core.tasks.PdfToPptSpec
import com.naeemhashmi.pdfeditor.core.tasks.TextFormat
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.help
import com.naeemhashmi.pdfeditor.ui.components.ActionBar
import com.naeemhashmi.pdfeditor.ui.components.ChoiceChips
import com.naeemhashmi.pdfeditor.ui.components.DescribedChoice
import com.naeemhashmi.pdfeditor.ui.components.EmptyPicker
import com.naeemhashmi.pdfeditor.ui.components.InfoNote
import com.naeemhashmi.pdfeditor.ui.components.PrimaryButton
import com.naeemhashmi.pdfeditor.ui.components.SecondaryButton
import com.naeemhashmi.pdfeditor.ui.components.SectionTitle
import com.naeemhashmi.pdfeditor.ui.components.ToolScaffold

/** OCR settings shared by every tool that may read scanned pages. */
@Composable
fun OcrOptions(host: ToolHost, mode: OcrMode?, onMode: ((OcrMode) -> Unit)?, language: OcrLanguage, onLanguage: (OcrLanguage) -> Unit) {
    if (mode != null && onMode != null) {
        ChoiceChips("Scanned pages (OCR)", OcrMode.entries, mode, onMode) {
            when (it) { OcrMode.AUTO -> "Detect automatically"; OcrMode.ALWAYS -> "OCR every page"; OcrMode.NEVER -> "Don't use OCR" }
        }
    }
    if (mode != OcrMode.NEVER) {
        ChoiceChips("Document language", OcrLanguage.entries, language, { onLanguage(it); host.app.settings.setOcrLanguage(it) }) { it.label }
    }
}

@Composable
fun ExtractTextScreen(host: ToolHost, vm: ToolViewModel, tool: Tool) {
    val savedLanguage by host.app.settings.ocrLanguage.collectAsState()
    var mode by rememberSaveable { mutableStateOf(OcrMode.AUTO) }
    var language by rememberSaveable { mutableStateOf(savedLanguage) }
    val recognitionContext = androidx.compose.ui.platform.LocalContext.current
    var ai by remember { mutableStateOf(com.naeemhashmi.pdfeditor.core.ai.AiPreferences(recognitionContext).activeConfig()) }
    var recognitionOptions by remember { mutableStateOf(false) }
    var chooseRecognition by remember { mutableStateOf(false) }
    if (chooseRecognition) com.naeemhashmi.pdfeditor.ui.settings.RecognitionMethodMenu(ai,{ ai = it },{ chooseRecognition = false })
    if (recognitionOptions) com.naeemhashmi.pdfeditor.ui.common.ActionDialog("Recognition options",{ recognitionOptions = false }) {
        com.naeemhashmi.pdfeditor.ui.common.MenuAction("Recognition method",{ recognitionOptions = false;chooseRecognition = true })
        androidx.compose.material3.Text("Current: ${com.naeemhashmi.pdfeditor.ui.settings.recognitionLabel(ai)}")
    }
    var exports by rememberSaveable { mutableStateOf(false) }
    var searchable by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(ai) { if (ai != null) searchable = false }
    val word = tool == Tool.PDF_TO_WORD
    var format by rememberSaveable { mutableStateOf(if (word) TextFormat.DOCX else TextFormat.READER) }

    SinglePdfTool(
        tool, vm, host,
        headerActions = { com.naeemhashmi.pdfeditor.ui.common.MenuIconButton(onClick = { recognitionOptions = true }) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.MoreVert,"Recognition options") } },
        actionLabel = if (searchable && ai == null) "Make searchable PDF" else when (format) { TextFormat.READER -> "Start reading"; TextFormat.DOCX -> "Convert to Word"; else -> "Extract text" },
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val base = FileStore.baseName(p.picked.displayName)
            val chosen = Triple(mode, language, format)
            host.start { stage ->
                if (searchable && ai == null) OcrPdfSpec(Tool.OCR_PDF.name, "OCR ${p.picked.displayName}", stage.stage(p.picked.file,p.picked.displayName), savedLanguage.name,OcrMode.AUTO.name,"${base}_searchable.pdf")
                else ExtractTextSpec(
                    tool.name, "${if (chosen.third == TextFormat.READER) "Read" else "Text from"} ${p.picked.displayName}",
                    stage.stage(p.picked.file, p.picked.displayName), chosen.first.name, chosen.second.name, chosen.third.name, base,ai = ai,useDefaultAi = false,
                )
            }
        },
    ) {
        if (!word) {
            androidx.compose.material3.TextButton(onClick = { exports = !exports }) { androidx.compose.material3.Text(if (exports) "Hide export options" else "Export options") }
        }
        if (!word && exports) {
            SectionTitle("Output")
            if (ai == null) DescribedChoice("Searchable PDF (offline)","Adds an offline OCR text layer to the original PDF",searchable) { searchable = true }
            Column {
                DescribedChoice("Read in the app", "Pages appear one by one as they are ready. Fix mistakes, copy, share, then save as text, Word or Markdown.", !searchable && format == TextFormat.READER) { searchable = false; format = TextFormat.READER }
                DescribedChoice("Text file (.txt)", "Plain text, saved straight to Documents.", !searchable && format == TextFormat.TXT) { searchable = false; format = TextFormat.TXT }
                DescribedChoice("Markdown (.md)", "Keeps headings.", !searchable && format == TextFormat.MD) { searchable = false; format = TextFormat.MD }
            }
        }
        androidx.compose.material3.Text(ai?.let { "${it.provider.label} OCR · automatic language" } ?: "Offline OCR · ${savedLanguage.label}", style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
        androidx.compose.material3.Text("AI reads every page image, including pages with digital footers. Offline OCR uses your saved language.",style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun PdfToPowerPointScreen(host: ToolHost, vm: ToolViewModel) {
    val savedLanguage by host.app.settings.ocrLanguage.collectAsState()
    var editable by rememberSaveable { mutableStateOf(true) }
    var language by rememberSaveable { mutableStateOf(savedLanguage) }
    SinglePdfTool(
        Tool.PDF_TO_PPT, vm, host, actionLabel = "Convert to PowerPoint",
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val base = FileStore.baseName(p.picked.displayName)
            val e = editable
            val l = language
            host.start { stage -> PdfToPptSpec(Tool.PDF_TO_PPT.name, "PowerPoint from ${p.picked.displayName}", stage.stage(p.picked.file, p.picked.displayName), e, l.name, "$base.pptx") }
        },
    ) {
        SectionTitle("Slides")
        Column {
            DescribedChoice("Editable text", "Each line of text becomes a text box you can edit. Scanned pages are read with OCR.", editable) { editable = true }
            DescribedChoice("Exact pictures", "Each slide is a picture of the page. Looks identical but text can't be edited.", !editable) { editable = false }
        }
        if (editable) OcrOptions(host, null, null, language) { language = it }
    }
}

@Composable
fun PdfToExcelScreen(host: ToolHost, vm: ToolViewModel) {
    val savedLanguage by host.app.settings.ocrLanguage.collectAsState()
    var mode by rememberSaveable { mutableStateOf(OcrMode.AUTO) }
    var language by rememberSaveable { mutableStateOf(savedLanguage) }
    SinglePdfTool(
        Tool.PDF_TO_EXCEL, vm, host, actionLabel = "Convert to Excel",
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val base = FileStore.baseName(p.picked.displayName)
            val m = mode; val l = language
            host.start { stage -> PdfToExcelSpec(Tool.PDF_TO_EXCEL.name, "Excel from ${p.picked.displayName}", stage.stage(p.picked.file, p.picked.displayName), m.name, l.name, "$base.xlsx") }
        },
    ) {
        OcrOptions(host, mode, { mode = it }, language) { language = it }
        InfoNote("Columns are found from how text lines up on the page. Each page becomes a sheet. Works best on clearly laid-out tables.")
    }
}

@Composable
fun PdfToImagesScreen(host: ToolHost, vm: ToolViewModel) {
    var format by rememberSaveable { mutableStateOf(ImageFormat.JPG) }
    var dpi by rememberSaveable { mutableStateOf(150) }
    SinglePdfTool(
        Tool.PDF_TO_IMAGES, vm, host, actionLabel = "Convert to images",
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val base = FileStore.baseName(p.picked.displayName)
            val f = format; val d = dpi
            host.start { stage -> PdfToImagesSpec(Tool.PDF_TO_IMAGES.name, "Images from ${p.picked.displayName}", stage.stage(p.picked.file, p.picked.displayName), f.name, d, base) }
        },
    ) {
        ChoiceChips("Format", ImageFormat.entries, format, { format = it }) { it.name }
        ChoiceChips("Quality", listOf(72, 150, 300), dpi, { dpi = it }) {
            when (it) { 72 -> "Low (72 DPI)"; 150 -> "Normal (150 DPI)"; else -> "High (300 DPI)" }
        }
    }
}

@Composable
fun OcrPdfScreen(host: ToolHost, vm: ToolViewModel) {
    val savedLanguage by host.app.settings.ocrLanguage.collectAsState()
    var language by rememberSaveable { mutableStateOf(savedLanguage) }
    var all by rememberSaveable { mutableStateOf(false) }
    SinglePdfTool(
        Tool.OCR_PDF, vm, host, actionLabel = "Make searchable",
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val base = FileStore.baseName(p.picked.displayName)
            val l = language; val m = if (all) OcrMode.ALWAYS else OcrMode.AUTO
            host.start { stage -> OcrPdfSpec(Tool.OCR_PDF.name, "OCR ${p.picked.displayName}", stage.stage(p.picked.file, p.picked.displayName), l.name, m.name, "${base}_searchable.pdf") }
        },
    ) {
        OcrOptions(host, null, null, language) { language = it }
        LabeledSwitch("OCR pages that already have text", all, { all = it }, "Off: only scanned pages are processed (recommended)")
        InfoNote("Pages look exactly the same. Invisible text is added over the scanned words, so you can search and copy, and screen readers can read the page aloud.")
    }
}

/** Word / PowerPoint / Excel to PDF. */
@Composable
fun OfficeToPdfScreen(host: ToolHost, vm: ToolViewModel, tool: Tool) {
    val types = when (tool) {
        Tool.WORD_TO_PDF -> arrayOf(OFFICE_TYPES[0], OFFICE_TYPES[3], "text/plain")
        Tool.PPT_TO_PDF -> arrayOf(OFFICE_TYPES[1], OFFICE_TYPES[4])
        else -> arrayOf(OFFICE_TYPES[2], OFFICE_TYPES[5])
    }
    val pick = rememberDocumentPicker(types) { vm.importOffice(it) }
    val file = vm.office
    ToolScaffold(
        title = tool.title, help = tool.help, onBack = host.onBack, message = vm.message, onMessageShown = { vm.message = null }, confirmDiscard = vm.hasWork,
        bottomBar = {
            if (file != null) ActionBar {
                PrimaryButton("Convert to PDF", enabled = !vm.importing, onClick = {
                    host.start { stage ->
                        OfficeToPdfSpec(tool.name, "PDF from ${file.displayName}", stage.stage(file.file, file.displayName), file.displayName, "${FileStore.baseName(file.displayName)}.pdf")
                    }
                })
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
            if (vm.importing) LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = "Opening file" })
            if (file == null) {
                EmptyPicker(tool.icon, tool.title, tool.description) { PrimaryButton("Choose file", pick, icon = Icons.Outlined.FolderOpen) }
            } else {
                FileCard(file.displayName, FileStore.formatSize(file.sizeBytes), onChange = pick)
                InfoNote(
                    "Converted on your phone. Text, headings, lists, tables and pictures are kept; Urdu text is shaped correctly. " +
                        "Charts, SmartArt and some advanced layouts are simplified. Old .doc/.ppt/.xls files must be saved as .docx/.pptx/.xlsx first.",
                )
            }
        }
    }
}

@Composable
fun CompareScreen(host: ToolHost, vm: ToolViewModel) {
    val pickFirst = rememberPdfPicker(multiple = false) { uris -> if (vm.pdfs.isNotEmpty()) vm.removePdf(vm.pdfs[0].id); vm.importPdfs(uris, append = true) }
    val pickSecond = rememberPdfPicker(multiple = false) { uris -> if (vm.pdfs.size > 1) vm.removePdf(vm.pdfs[1].id); vm.importPdfs(uris, append = true) }
    val first = vm.pdfs.getOrNull(0)
    val second = vm.pdfs.getOrNull(1)
    ToolScaffold(
        title = Tool.COMPARE.title, help = Tool.COMPARE.help, onBack = host.onBack, message = vm.message, onMessageShown = { vm.message = null }, confirmDiscard = vm.hasWork,
        bottomBar = {
            ActionBar {
                PrimaryButton("Compare", enabled = first != null && second != null && !vm.importing, onClick = {
                    val a = first!!.picked; val b = second!!.picked
                    host.start { stage ->
                        CompareSpec(Tool.COMPARE.name, "Compare ${a.displayName}", stage.stage(a.file, a.displayName), stage.stage(b.file, b.displayName), a.displayName, b.displayName, "Comparison - ${FileStore.baseName(a.displayName)}.pdf")
                    }
                })
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
            if (vm.importing) LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = "Opening file" })
            SectionTitle("Original")
            if (first != null) FileCard(first.picked.displayName, fileDetails(first), onChange = pickFirst)
            else SecondaryButton("Choose the original PDF", pickFirst, Modifier.fillMaxWidth(), Icons.Outlined.FolderOpen)
            SectionTitle("Changed version")
            if (second != null) FileCard(second.picked.displayName, fileDetails(second), onChange = pickSecond)
            else SecondaryButton("Choose the changed PDF", pickSecond, Modifier.fillMaxWidth(), Icons.Outlined.FolderOpen)
            InfoNote("The report shows each page side by side with changes in red, and lists the words that were removed and added.")
        }
    }
}
