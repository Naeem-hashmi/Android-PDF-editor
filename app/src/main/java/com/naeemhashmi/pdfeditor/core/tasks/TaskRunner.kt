package com.naeemhashmi.pdfeditor.core.tasks

import android.content.Context
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.core.convert.ImageFormat
import com.naeemhashmi.pdfeditor.core.convert.PdfConverter
import com.naeemhashmi.pdfeditor.core.image.ImageFilter
import com.naeemhashmi.pdfeditor.core.image.ImageFilters
import com.naeemhashmi.pdfeditor.core.ocr.OcrEngine
import com.naeemhashmi.pdfeditor.core.ocr.OcrLanguage
import com.naeemhashmi.pdfeditor.core.ocr.OcrMode
import com.naeemhashmi.pdfeditor.core.office.DocxWriter
import com.naeemhashmi.pdfeditor.core.office.OfficeToPdf
import com.naeemhashmi.pdfeditor.core.office.TextWriter
import com.naeemhashmi.pdfeditor.core.pdf.CompressionLevel
import com.naeemhashmi.pdfeditor.core.pdf.ImageDecoder
import com.naeemhashmi.pdfeditor.core.pdf.ImageInput
import com.naeemhashmi.pdfeditor.core.pdf.ImagesToPdfOptions
import com.naeemhashmi.pdfeditor.core.pdf.NumberFormat
import com.naeemhashmi.pdfeditor.core.pdf.NumberPosition
import com.naeemhashmi.pdfeditor.core.pdf.PageNumberOptions
import com.naeemhashmi.pdfeditor.core.pdf.PageOrientation
import com.naeemhashmi.pdfeditor.core.pdf.PageSize
import com.naeemhashmi.pdfeditor.core.pdf.PageSpec
import com.naeemhashmi.pdfeditor.core.pdf.PdfCompressor
import com.naeemhashmi.pdfeditor.core.pdf.PdfEditor
import com.naeemhashmi.pdfeditor.core.pdf.PdfEngine
import com.naeemhashmi.pdfeditor.core.pdf.PdfForms
import com.naeemhashmi.pdfeditor.core.pdf.PdfPageTools
import com.naeemhashmi.pdfeditor.core.pdf.TextLayer
import com.naeemhashmi.pdfeditor.core.pdf.WatermarkColor
import com.naeemhashmi.pdfeditor.core.pdf.WatermarkOptions
import com.naeemhashmi.pdfeditor.core.pdf.WatermarkPosition
import com.naeemhashmi.pdfeditor.core.reader.ReaderStore
import com.naeemhashmi.pdfeditor.core.storage.FileStore
import com.naeemhashmi.pdfeditor.core.storage.OutputStore
import com.naeemhashmi.pdfeditor.core.storage.SavedFile
import java.io.File

data class RunResult(val summary: String, val outputs: List<SavedFile>)

/** Output folder names inside Documents/<App name>/. */
object Folders {
    const val ORGANIZED = "Organized"
    const val MERGED = "Merged"
    const val SPLIT = "Split"
    const val COMPRESSED = "Compressed"
    const val IMAGES = "Images to PDF"
    const val SCANS = "Scans"
    const val CONVERTED = "Converted"
    const val TEXT = "Text"
    const val EDITED = "Edited"
    const val SIGNED = "Signed"
    const val SECURITY = "Protected"
    const val FORMS = "Forms"
    const val REDACTED = "Redacted"
    const val REPORTS = "Reports"
}

/** Runs one [TaskSpec] with the matching engine and publishes the results. */
class TaskRunner(private val context: Context, private val outputs: OutputStore) {

    private val pdf = "application/pdf"
    private val accurateOcr get() = (context.applicationContext as PdfEditorApp).settings.accurateOcr.value

    suspend fun run(id: String, spec: TaskSpec, dir: File, report: (Float?, String) -> Unit): RunResult {
        val work = File(dir, "work").apply { mkdirs() }
        fun step(done: Int, total: Int, message: String) = report(if (total > 0) done.toFloat() / total else null, message)
        fun pages(n: Int) = "$n page${if (n == 1) "" else "s"}"
        suspend fun publish(file: File, folder: String, name: String = file.name, mime: String = pdf) =
            outputs.publish(file, folder, name, mime)

        return when (spec) {
            is AssembleSpec -> {
                val sources = spec.sources.map(::File)
                val specs = spec.pages.map { it.toPageSpec() }
                if (spec.separateFiles) {
                    val saved = specs.mapIndexed { i, page ->
                        step(i, specs.size, "Saving page ${i + 1} of ${specs.size}")
                        val out = File(work, "${spec.outName.substringBeforeLast('.')}_page_${spec.pages[i].page + 1}.pdf")
                        PdfEngine.assemble(sources, listOf(page), out)
                        publish(out, spec.folder)
                    }
                    RunResult("Saved ${saved.size} PDFs.", saved)
                } else {
                    val out = File(work, spec.outName)
                    PdfEngine.assemble(sources, specs, out) { d, t -> step(d, t, "Page $d of $t") }
                    RunResult("The new PDF has ${pages(specs.size)}.", listOf(publish(out, spec.folder)))
                }
            }
            is MergeSpec -> {
                report(null, "Merging ${spec.inputs.size} files")
                val out = File(work, spec.outName)
                PdfEngine.merge(spec.inputs.map(::File), out)
                val count = PdfEngine.inspect(out).pageCount
                RunResult("${spec.inputs.size} files combined into one PDF with ${pages(count)}.", listOf(publish(out, Folders.MERGED)))
            }
            is SplitSpec -> {
                val outs = spec.groups.map { g ->
                    val first = g.first() + 1
                    val last = g.last() + 1
                    File(work, if (first == last) "${spec.baseName}_page_$first.pdf" else "${spec.baseName}_pages_$first-$last.pdf")
                }
                PdfEngine.split(File(spec.input), spec.groups, outs) { d, t -> step(d, t, "Saved file $d of $t") }
                RunResult("Created ${outs.size} PDF files.", outs.map { publish(it, Folders.SPLIT) })
            }
            is CompressSpec -> {
                val out = File(work, spec.outName)
                val r = PdfCompressor.compress(File(spec.input), out, CompressionLevel.valueOf(spec.level)) { d, t -> step(d, t, "Optimising page $d of $t") }
                val summary = if (r.alreadyOptimal) {
                    "This PDF is already well optimised; it was kept at ${FileStore.formatSize(r.originalBytes)}."
                } else {
                    "Reduced from ${FileStore.formatSize(r.originalBytes)} to ${FileStore.formatSize(r.compressedBytes)}, ${r.savedPercent}% smaller."
                }
                RunResult(summary, listOf(publish(out, Folders.COMPRESSED)))
            }
            is ImagesToPdfSpec -> imagesToPdf(spec, work, ::step) { file, folder, name, mime -> publish(file, folder, name, mime) }
            is PageNumbersSpec -> {
                val out = File(work, spec.outName)
                val options = PageNumberOptions(NumberPosition.valueOf(spec.position), NumberFormat.valueOf(spec.format), spec.startAt, spec.fontSize)
                PdfEngine.addPageNumbers(File(spec.input), out, options) { d, t -> step(d, t, "Numbering page $d of $t") }
                RunResult("Page numbers added.", listOf(publish(out, Folders.EDITED)))
            }
            is WatermarkSpec -> {
                val out = File(work, spec.outName)
                val options = WatermarkOptions(spec.text, spec.fontSize, spec.opacity, WatermarkPosition.valueOf(spec.position), WatermarkColor.valueOf(spec.color))
                PdfEngine.addWatermark(File(spec.input), out, options) { d, t -> step(d, t, "Stamping page $d of $t") }
                RunResult("Watermark \"${spec.text}\" added.", listOf(publish(out, Folders.EDITED)))
            }
            is ProtectSpec -> {
                val password = TaskSecrets.get(id) ?: throw IllegalStateException("The password is no longer in memory. Start Protect PDF again.")
                report(null, "Encrypting")
                val out = File(work, spec.outName)
                PdfEngine.protect(File(spec.input), out, password, spec.allowPrint)
                RunResult("Protected with AES-256. Keep the password safe: it cannot be recovered.", listOf(publish(out, Folders.SECURITY)))
            }
            is UnlockSpec -> {
                report(null, "Removing password")
                val out = File(work, spec.outName)
                PdfEngine.unlock(File(spec.input), out, TaskSecrets.get(id).orEmpty())
                RunResult("The password and restrictions were removed.", listOf(publish(out, Folders.SECURITY)))
            }
            is ExtractTextSpec -> extractText(spec, dir, work, ::step) { file, name, mime -> publish(file, Folders.TEXT, name, mime) }
            is PdfToPptSpec -> {
                val out = File(work, spec.outName)
                PdfConverter(context, accurateOcr).toPowerPoint(File(spec.input), out, work, spec.editable, OcrLanguage.valueOf(spec.language)) { d, t, m -> step(d, t, m) }
                RunResult(
                    if (spec.editable) "Slides created with editable text boxes." else "Slides created; each looks exactly like the PDF page.",
                    listOf(publish(out, Folders.CONVERTED, mime = "application/vnd.openxmlformats-officedocument.presentationml.presentation")),
                )
            }
            is PdfToImagesSpec -> {
                val format = ImageFormat.valueOf(spec.format)
                val files = PdfConverter(context).toImages(File(spec.input), work, spec.baseName, format, spec.dpi) { d, t, m -> step(d, t, m) }
                RunResult("Saved ${files.size} page images.", files.map { publish(it, Folders.CONVERTED, mime = format.mimeType) })
            }
            is PdfToExcelSpec -> {
                val out = File(work, spec.outName)
                val rows = PdfConverter(context, accurateOcr).toExcel(File(spec.input), out, OcrMode.valueOf(spec.ocrMode), OcrLanguage.valueOf(spec.language)) { d, t, m -> step(d, t, m) }
                RunResult(
                    "Found $rows rows. Check merged cells and number formats in Excel.",
                    listOf(publish(out, Folders.CONVERTED, mime = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")),
                )
            }
            is OcrPdfSpec -> {
                val out = File(work, spec.outName)
                val n = PdfConverter(context, accurateOcr).toSearchablePdf(File(spec.input), out, OcrMode.valueOf(spec.ocrMode), OcrLanguage.valueOf(spec.language)) { d, t, m -> step(d, t, m) }
                RunResult(
                    if (n == 0) "Every page already had text, so nothing needed OCR." else "Made ${pages(n)} searchable. You can now search, copy and listen to the text.",
                    listOf(publish(out, Folders.CONVERTED)),
                )
            }
            is OfficeToPdfSpec -> {
                report(null, "Laying out ${spec.sourceName}")
                val out = File(work, spec.outName)
                OfficeToPdf.convert(File(spec.input), spec.sourceName, out) { d, t -> step(d, t, "Converting part $d of $t") }
                RunResult("Converted ${spec.sourceName} to PDF (${pages(PdfEngine.inspect(out).pageCount)}).", listOf(publish(out, Folders.CONVERTED)))
            }
            is EditPdfSpec -> {
                val out = File(work, spec.outName)
                PdfEditor.apply(File(spec.input), out, spec.items) { d, t -> step(d, t, "Applying changes to page $d of $t") }
                RunResult("Your changes were saved.", listOf(publish(out, spec.folder)))
            }
            is FillFormSpec -> {
                report(null, "Filling the form")
                val out = File(work, spec.outName)
                PdfForms.fill(File(spec.input), out, spec.values, spec.flatten)
                RunResult(if (spec.flatten) "Form filled and flattened." else "Form filled; fields stay editable.", listOf(publish(out, Folders.FORMS)))
            }
            is CropSpec -> {
                val out = File(work, spec.outName)
                PdfPageTools.crop(File(spec.input), out, spec.left, spec.top, spec.right, spec.bottom, spec.pages) { d, t -> step(d, t, "Cropping page $d of $t") }
                RunResult("Cropped ${if (spec.pages.isEmpty()) "every page" else pages(spec.pages.size)}.", listOf(publish(out, Folders.EDITED)))
            }
            is RedactSpec -> {
                val out = File(work, spec.outName)
                PdfPageTools.redact(File(spec.input), out, spec.boxes) { d, t -> step(d, t, "Redacting page $d of $t") }
                val n = spec.boxes.map { it.page }.distinct().size
                RunResult("Redacted ${spec.boxes.size} areas on ${pages(n)}. Redacted pages are now images, so the hidden content is gone for good.", listOf(publish(out, Folders.REDACTED)))
            }
            is RepairSpec -> {
                report(null, "Rebuilding the file structure")
                val out = File(work, spec.outName)
                val n = PdfPageTools.repair(File(spec.input), out)
                RunResult("Recovered ${pages(n)}.", listOf(publish(out, Folders.CONVERTED)))
            }
            is CompareSpec -> {
                val out = File(work, spec.outName)
                val changed = PdfPageTools.compare(File(spec.first), File(spec.second), spec.firstName, spec.secondName, out) { d, t -> step(d, t, "Comparing page $d of $t") }
                RunResult(if (changed == 0) "No differences found." else "Differences on ${pages(changed)}. Open the report to see them.", listOf(publish(out, Folders.REPORTS)))
            }
            is PdfASpec -> {
                val out = File(work, spec.outName)
                val icc = context.assets.open("srgb.icc").use { it.readBytes() }
                PdfPageTools.toPdfA(File(spec.input), out, icc, spec.strict) { d, t -> step(d, t, "Archiving page $d of $t") }
                RunResult(
                    if (spec.strict) "Saved as PDF/A-2b with every page as an image." else "Saved with PDF/A-2b archive information (best effort; validate if it is required).",
                    listOf(publish(out, Folders.CONVERTED)),
                )
            }
            is MetadataSpec -> {
                val out = File(work, spec.outName)
                PdfPageTools.setMetadata(File(spec.input), out, spec.docTitle, spec.author, spec.subject, spec.keywords, spec.removeAll)
                RunResult(if (spec.removeAll) "All document properties were removed." else "Document properties updated.", listOf(publish(out, Folders.EDITED)))
            }
        }
    }

    private suspend fun imagesToPdf(
        spec: ImagesToPdfSpec,
        work: File,
        step: (Int, Int, String) -> Unit,
        publish: suspend (File, String, String, String) -> SavedFile,
    ): RunResult {
        val inputs = spec.images.map { ImageInput(File(it.path), it.rotation, ImageFilter.valueOf(it.filter), it.corners) }
        if (spec.saveAsImages) {
            val saved = inputs.mapIndexed { i, input ->
                step(i, inputs.size, "Processing image ${i + 1} of ${inputs.size}")
                val decoded = ImageDecoder.decode(input.file, 3000, input.rotation, input.corners)
                val filtered = ImageFilters.apply(decoded, input.filter)
                // Black & white text stays sharp as PNG; photos are JPEG.
                val png = input.filter == ImageFilter.BLACK_WHITE
                val out = File(work, "${spec.outName.substringBeforeLast('.')}_${i + 1}.${if (png) "png" else "jpg"}")
                out.outputStream().buffered().use {
                    filtered.compress(if (png) android.graphics.Bitmap.CompressFormat.PNG else android.graphics.Bitmap.CompressFormat.JPEG, 90, it)
                }
                if (filtered !== decoded) filtered.recycle()
                decoded.recycle()
                publish(out, spec.folder, out.name, if (png) "image/png" else "image/jpeg")
            }
            return RunResult("Saved ${saved.size} cleaned images.", saved)
        }
        val options = ImagesToPdfOptions(PageSize.valueOf(spec.pageSize), PageOrientation.valueOf(spec.orientation), spec.marginPt)
        val out = File(work, spec.outName)
        val language = spec.ocrLanguage?.let { OcrLanguage.valueOf(it) }
        val engine = language?.let { OcrEngine.create(context, it) }
        try {
            var layer: TextLayer? = null
            PdfEngine.imagesToPdf(inputs, out, options, { d, t -> step(d, t, "Adding page $d of $t") }) { doc, page, bitmap ->
                if (engine != null) {
                    val textLayer = layer ?: TextLayer(context, doc).also { layer = it }
                    val clean = ImageFilters.prepareForOcr(bitmap, OcrEngine.cleansPaper(language!!))
                    try { textLayer.add(page, engine.recognize(clean)) } finally { if (clean !== bitmap) clean.recycle() }
                }
            }
        } finally {
            engine?.close()
        }
        val searchable = if (engine != null) " Text is searchable." else ""
        return RunResult("Created a PDF with ${inputs.size} page${if (inputs.size == 1) "" else "s"}.$searchable", listOf(publish(out, spec.folder, out.name, pdf)))
    }

    private suspend fun extractText(
        spec: ExtractTextSpec,
        dir: File,
        work: File,
        step: (Int, Int, String) -> Unit,
        publish: suspend (File, String, String) -> SavedFile,
    ): RunResult {
        val format = TextFormat.valueOf(spec.format)
        val reader = ReaderStore(dir)
        val doc = if (spec.ai != null && spec.ocrMode != "NEVER") com.naeemhashmi.pdfeditor.core.ai.CloudOcrRunner(context).extract(
            File(spec.input), dir, spec.ai, OcrMode.valueOf(spec.ocrMode), step,
        ) else PdfConverter(context, accurateOcr).extract(
            File(spec.input), OcrMode.valueOf(spec.ocrMode), OcrLanguage.valueOf(spec.language),
            progress = { d, t, m -> step(d, t, m) },
            cachedPage = { reader.page(it) },
            onPage = { page, total -> if (reader.page(page.index) == null) reader.save(page, total) else reader.setTotal(total) },
        )
        val resultDocument = reader.document()
        val notes = buildString {
            append("Converted ${doc.pages.size} page${if (doc.pages.size == 1) "" else "s"}.")
            if (spec.ai != null) append(" AI transcription: check the saved text against the original pages.")
            else if (doc.ocrPageCount > 0) append(" ${doc.ocrPageCount} scanned page${if (doc.ocrPageCount == 1) " was" else "s were"} read with OCR; check highlighted words.")
            if (doc.emptyPageCount > 0) append(" ${doc.emptyPageCount} page${if (doc.emptyPageCount == 1) " had" else "s had"} no readable text.")
        }
        if (format == TextFormat.READER) return RunResult(notes, emptyList())
        val out = File(work, "${spec.baseName}.${format.extension}")
        when (format) {
            TextFormat.DOCX -> DocxWriter.write(resultDocument, out)
            TextFormat.MD -> TextWriter.write(resultDocument, out, markdown = true)
            else -> TextWriter.write(resultDocument, out)
        }
        return RunResult(notes, listOf(publish(out, out.name, format.mimeType)))
    }
}

private fun PageDto.toPageSpec(): PageSpec = when {
    image != null -> PageSpec.Image(File(image), rotation, ImageFilter.valueOf(filter), corners)
    source < 0 -> PageSpec.Blank(blankW, blankH)
    else -> PageSpec.Source(source, page, rotation, ImageFilter.valueOf(filter))
}
