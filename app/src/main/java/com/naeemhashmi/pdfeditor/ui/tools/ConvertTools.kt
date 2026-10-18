package com.naeemhashmi.pdfeditor.ui.tools

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import com.naeemhashmi.pdfeditor.core.convert.ImageFormat
import com.naeemhashmi.pdfeditor.core.convert.PdfConverter
import com.naeemhashmi.pdfeditor.core.files.FileStore
import com.naeemhashmi.pdfeditor.core.files.OutputFile
import com.naeemhashmi.pdfeditor.core.ocr.OcrLanguage
import com.naeemhashmi.pdfeditor.core.ocr.OcrMode
import com.naeemhashmi.pdfeditor.core.office.DocxWriter
import com.naeemhashmi.pdfeditor.core.office.TextWriter
import com.naeemhashmi.pdfeditor.core.text.ExtractedDocument
import com.naeemhashmi.pdfeditor.ui.AppViewModel
import com.naeemhashmi.pdfeditor.ui.JobResult
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.components.ChoiceChips
import com.naeemhashmi.pdfeditor.ui.components.InfoNote
import java.io.File

private const val PREFS = "convert"
private const val KEY_LANGUAGE = "ocr_language"

private fun Context.savedLanguage(): OcrLanguage =
    getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LANGUAGE, null)
        ?.let { runCatching { OcrLanguage.valueOf(it) }.getOrNull() } ?: OcrLanguage.ENGLISH

private fun Context.saveLanguage(language: OcrLanguage) =
    getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY_LANGUAGE, language.name) }

private fun extractionSummary(doc: ExtractedDocument): String = buildString {
    val total = doc.pages.size
    append("Converted $total page${if (total == 1) "" else "s"}.")
    if (doc.ocrPageCount > 0) {
        append(" ${doc.ocrPageCount} scanned page${if (doc.ocrPageCount == 1) " was" else "s were"} read with OCR; please check that text for mistakes.")
    }
    if (doc.emptyPageCount > 0) append(" ${doc.emptyPageCount} page${if (doc.emptyPageCount == 1) " had" else "s had"} no readable text.")
}

/** PDF to Word and PDF to Text: shared OCR settings. */
@Composable
fun ExtractTextScreen(app: AppViewModel, vm: ToolViewModel, tool: Tool, onBack: () -> Unit) {
    val context = LocalContext.current
    var mode by rememberSaveable { mutableStateOf(OcrMode.AUTO) }
    var language by rememberSaveable { mutableStateOf(context.savedLanguage()) }
    var markdown by rememberSaveable { mutableStateOf(false) }
    val converter = remember { PdfConverter(context.applicationContext) }
    val word = tool == Tool.PDF_TO_WORD

    SinglePdfTool(
        tool, vm, onBack,
        actionLabel = if (word) "Convert to Word" else "Convert to text",
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val chosenMode = mode
            val chosenLanguage = language
            val asMarkdown = markdown
            context.saveLanguage(chosenLanguage)
            app.start(tool.title) {
                val doc = converter.extract(p.picked.file, chosenMode, chosenLanguage) { d, t, m -> step(d, t, m) }
                report(1f, "Writing file")
                val base = FileStore.baseName(p.picked.displayName)
                val dir = app.fileStore.newJobDir()
                val output = when {
                    word -> File(dir, "$base.docx").also { DocxWriter.write(doc, it) }
                        .let { OutputFile(it, "application/vnd.openxmlformats-officedocument.wordprocessingml.document") }
                    asMarkdown -> File(dir, "$base.md").also { TextWriter.write(doc, it, markdown = true) }.let { OutputFile(it, "text/markdown") }
                    else -> File(dir, "$base.txt").also { TextWriter.write(doc, it) }.let { OutputFile(it, "text/plain") }
                }
                JobResult(if (word) "Word document ready" else "Text ready", extractionSummary(doc), listOf(output))
            }
        },
    ) {
        if (!word) {
            ChoiceChips("Format", listOf(false, true), markdown, { markdown = it }) { if (it) "Markdown (.md)" else "Plain text (.txt)" }
        }
        ChoiceChips("Scanned pages (OCR)", OcrMode.entries, mode, { mode = it }) {
            when (it) { OcrMode.AUTO -> "Detect automatically"; OcrMode.ALWAYS -> "OCR every page"; OcrMode.NEVER -> "Don't use OCR" }
        }
        if (mode != OcrMode.NEVER) {
            ChoiceChips("Document language", OcrLanguage.entries, language, { language = it }) { it.label }
        }
        InfoNote(
            "Pages with real text are copied exactly. Scanned pages are read with on-device OCR " +
                "(Google ML Kit for English, Tesseract for Urdu). OCR can make mistakes on blurry scans or handwriting.",
        )
    }
}

@Composable
fun PdfToPowerPointScreen(app: AppViewModel, vm: ToolViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val converter = remember { PdfConverter(context.applicationContext) }
    SinglePdfTool(
        Tool.PDF_TO_PPT, vm, onBack,
        actionLabel = "Convert to PowerPoint",
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            app.start(Tool.PDF_TO_PPT.title) {
                val out = File(app.fileStore.newJobDir(), "${FileStore.baseName(p.picked.displayName)}.pptx")
                converter.toPowerPoint(p.picked.file, out, app.fileStore.newWorkDir()) { d, t, m -> step(d, t, m) }
                JobResult(
                    "PowerPoint ready",
                    "Created ${p.pageCount} slides.",
                    listOf(OutputFile(out, "application/vnd.openxmlformats-officedocument.presentationml.presentation")),
                )
            }
        },
    ) {
        InfoNote(
            "Each page becomes one slide that looks exactly like the PDF. In this version slides are pictures; " +
                "editable text boxes are coming in a later update.",
        )
    }
}

@Composable
fun PdfToImagesScreen(app: AppViewModel, vm: ToolViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val converter = remember { PdfConverter(context.applicationContext) }
    var format by rememberSaveable { mutableStateOf(ImageFormat.JPG) }
    var dpi by rememberSaveable { mutableStateOf(150) }
    SinglePdfTool(
        Tool.PDF_TO_IMAGES, vm, onBack,
        actionLabel = "Convert to images",
        onAction = {
            val p = vm.pdf ?: return@SinglePdfTool
            val chosenFormat = format
            val chosenDpi = dpi
            app.start(Tool.PDF_TO_IMAGES.title) {
                val files = converter.toImages(p.picked.file, app.fileStore.newJobDir(), FileStore.baseName(p.picked.displayName), chosenFormat, chosenDpi) { d, t, m -> step(d, t, m) }
                JobResult("Images ready", "Saved ${files.size} page image${if (files.size == 1) "" else "s"}.", files.map { OutputFile(it, chosenFormat.mimeType) })
            }
        },
    ) {
        ChoiceChips("Format", ImageFormat.entries, format, { format = it }) { it.name }
        ChoiceChips("Quality", listOf(72, 150, 300), dpi, { dpi = it }) {
            when (it) { 72 -> "Low (72 DPI)"; 150 -> "Normal (150 DPI)"; else -> "High (300 DPI)" }
        }
    }
}
