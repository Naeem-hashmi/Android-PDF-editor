package com.naeemhashmi.pdfeditor.core.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.naeemhashmi.pdfeditor.core.render.PdfPageRenderer
import com.naeemhashmi.pdfeditor.core.tasks.BoxDto
import com.naeemhashmi.pdfeditor.core.text.PdfTextExtractor
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDMetadata
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Crop, redact, repair, PDF/A, metadata and compare. */
object PdfPageTools {

    // ---------------- Crop ----------------

    /** Margins are fractions of the page as displayed. Empty [pages] means every page. */
    suspend fun crop(input: File, output: File, left: Float, top: Float, right: Float, bottom: Float, pages: List<Int>, progress: Progress = { _, _ -> }) {
        require(left + right < 0.95f && top + bottom < 0.95f) { "The margins leave nothing of the page" }
        PdfEngine.load(input).use { doc ->
            val targets = pages.ifEmpty { (0 until doc.numberOfPages).toList() }
            targets.forEachIndexed { n, index ->
                currentCoroutineContext().ensureActive()
                val page = doc.getPage(index)
                val (vw, vh) = PdfEngine.visualSize(page)
                val m = PdfEngine.uprightMatrix(page)
                val corners = listOf(left * vw to bottom * vh, (1 - right) * vw to (1 - top) * vh)
                    .map { (x, y) -> m.transformPoint(x, y) }
                val box = PDRectangle(
                    minOf(corners[0].x, corners[1].x), minOf(corners[0].y, corners[1].y),
                    kotlin.math.abs(corners[0].x - corners[1].x), kotlin.math.abs(corners[0].y - corners[1].y),
                )
                page.cropBox = box
                progress(n + 1, targets.size)
            }
            doc.save(output)
        }
    }

    /** Finds the non-white content on a page, as margins [left, top, right, bottom] in fractions. */
    suspend fun detectMargins(renderer: PdfPageRenderer, pageIndex: Int): FloatArray {
        val bitmap = renderer.renderFit(pageIndex, 600)
        try {
            val w = bitmap.width
            val h = bitmap.height
            val px = IntArray(w * h)
            bitmap.getPixels(px, 0, w, 0, 0, w, h)
            var minX = w; var minY = h; var maxX = -1; var maxY = -1
            for (y in 0 until h) for (x in 0 until w) {
                val c = px[y * w + x]
                if (Color.red(c) < 235 || Color.green(c) < 235 || Color.blue(c) < 235) {
                    if (x < minX) minX = x; if (x > maxX) maxX = x
                    if (y < minY) minY = y; if (y > maxY) maxY = y
                }
            }
            if (maxX < 0) return floatArrayOf(0f, 0f, 0f, 0f)
            val pad = 0.01f
            return floatArrayOf(
                (minX.toFloat() / w - pad).coerceAtLeast(0f), (minY.toFloat() / h - pad).coerceAtLeast(0f),
                (1f - (maxX + 1).toFloat() / w - pad).coerceAtLeast(0f), (1f - (maxY + 1).toFloat() / h - pad).coerceAtLeast(0f),
            )
        } finally {
            bitmap.recycle()
        }
    }

    // ---------------- Redact ----------------

    /**
     * True redaction: every page with boxes is rendered to an image, the boxes are painted black,
     * and the page is replaced by that image. Nothing under a box survives (no hidden text).
     */
    suspend fun redact(input: File, output: File, boxes: List<BoxDto>, progress: Progress = { _, _ -> }) {
        require(boxes.isNotEmpty()) { "Mark at least one area to redact" }
        val byPage = boxes.groupBy { it.page }
        PdfPageRenderer(input).use { renderer ->
            PdfEngine.load(input).use { doc ->
                var n = 0
                for ((index, pageBoxes) in byPage.toSortedMap()) {
                    currentCoroutineContext().ensureActive()
                    val old = doc.getPage(index)
                    val (vw, vh) = PdfEngine.visualSize(old)
                    val bitmap = renderer.renderDpi(index, 200, forPrint = true)
                    val canvas = Canvas(bitmap)
                    val paint = Paint().apply { color = Color.BLACK }
                    for (b in pageBoxes) {
                        canvas.drawRect(
                            minOf(b.left, b.right) * bitmap.width, minOf(b.top, b.bottom) * bitmap.height,
                            maxOf(b.left, b.right) * bitmap.width, maxOf(b.top, b.bottom) * bitmap.height, paint,
                        )
                    }
                    val image = JPEGFactory.createFromImage(doc, bitmap, 0.9f)
                    bitmap.recycle()
                    val replacement = PDPage(PDRectangle(vw, vh))
                    PDPageContentStream(doc, replacement).use { it.drawImage(image, 0f, 0f, vw, vh) }
                    doc.pages.insertBefore(replacement, old)
                    doc.pages.remove(old)
                    progress(++n, byPage.size)
                }
                // Text in document properties could also leak; clear it.
                doc.documentInformation = PDDocumentInformation()
                doc.documentCatalog.metadata = null
                doc.save(output)
            }
        }
    }

    /** Finds every occurrence of [query] (case-insensitive) as boxes for redaction. */
    fun findText(input: File, query: String): List<BoxDto> {
        if (query.isBlank()) return emptyList()
        val results = mutableListOf<BoxDto>()
        PdfEngine.load(input).use { doc ->
            for (i in 0 until doc.numberOfPages) {
                val page = doc.getPage(i)
                val (vw, vh) = PdfEngine.visualSize(page)
                val positions = mutableListOf<TextPosition>()
                val text = StringBuilder()
                object : PDFTextStripper() {
                    override fun writeString(s: String, textPositions: MutableList<TextPosition>) {
                        for (p in textPositions) { text.append(p.unicode); repeat(p.unicode.length) { positions += p } }
                    }
                    override fun writeWordSeparator() { text.append(' '); positions += positions.lastOrNull() ?: return }
                    override fun writeLineSeparator() { text.append('\n'); positions += positions.lastOrNull() ?: return }
                }.apply { startPage = i + 1; endPage = i + 1 }.writeText(doc, StringWriter())
                val haystack = text.toString().lowercase()
                val needle = query.lowercase()
                var from = haystack.indexOf(needle)
                while (from >= 0 && from + needle.length <= positions.size) {
                    val hit = positions.subList(from, from + needle.length)
                    val l = hit.minOf { it.xDirAdj }
                    val r = hit.maxOf { it.xDirAdj + it.widthDirAdj }
                    val b = hit.maxOf { it.yDirAdj }
                    val t = hit.minOf { it.yDirAdj - it.heightDir }
                    results += BoxDto(i, (l - 1) / vw, (t - 2) / vh, (r + 1) / vw, (b + 2) / vh)
                    from = haystack.indexOf(needle, from + needle.length)
                }
            }
        }
        return results
    }

    // ---------------- Repair ----------------

    /** PdfBox's lenient parser rebuilds broken cross-reference tables; saving writes a clean file. */
    suspend fun repair(input: File, output: File): Int {
        currentCoroutineContext().ensureActive()
        val doc = try {
            PdfEngine.load(input)
        } catch (e: PdfPasswordException) {
            throw e
        } catch (e: Exception) {
            throw IllegalArgumentException("This file is too damaged to recover (${e.message ?: "unreadable structure"})")
        }
        return doc.use {
            if (it.numberOfPages == 0) throw IllegalArgumentException("No pages could be recovered from this file")
            it.save(output)
            it.numberOfPages
        }
    }

    // ---------------- Metadata ----------------

    suspend fun setMetadata(input: File, output: File, title: String, author: String, subject: String, keywords: String, removeAll: Boolean) {
        currentCoroutineContext().ensureActive()
        PdfEngine.load(input).use { doc ->
            if (removeAll) {
                doc.documentInformation = PDDocumentInformation()
                doc.documentCatalog.metadata = null
            } else {
                doc.documentInformation.apply {
                    this.title = title.ifBlank { null }
                    this.author = author.ifBlank { null }
                    this.subject = subject.ifBlank { null }
                    this.keywords = keywords.ifBlank { null }
                    modificationDate = Calendar.getInstance()
                }
            }
            doc.save(output)
        }
    }

    fun readMetadata(file: File): Map<String, String> = PdfEngine.load(file).use { doc ->
        val info = doc.documentInformation
        mapOf(
            "title" to info.title.orEmpty(), "author" to info.author.orEmpty(),
            "subject" to info.subject.orEmpty(), "keywords" to info.keywords.orEmpty(),
            "creator" to info.creator.orEmpty(), "producer" to info.producer.orEmpty(),
        )
    }

    // ---------------- PDF/A ----------------

    /**
     * PDF/A-2b for archiving. Strict mode rebuilds every page as an image (no fonts or
     * transparency to go wrong), which reliably meets the standard but loses selectable text.
     * Otherwise the original content is kept and archive metadata is added (best effort).
     */
    suspend fun toPdfA(input: File, output: File, iccProfile: ByteArray, strict: Boolean, progress: Progress = { _, _ -> }) {
        val title = runCatching { PdfEngine.load(input).use { it.documentInformation.title } }.getOrNull() ?: input.nameWithoutExtension
        val doc: PDDocument = if (strict) {
            val out = PDDocument()
            PdfPageRenderer(input).use { renderer ->
                for (i in 0 until renderer.pageCount) {
                    currentCoroutineContext().ensureActive()
                    val (w, h) = renderer.pageSize(i)
                    val bitmap = renderer.renderDpi(i, 200, forPrint = true)
                    val image = JPEGFactory.createFromImage(out, bitmap, 0.9f)
                    bitmap.recycle()
                    val page = PDPage(PDRectangle(w.toFloat(), h.toFloat()))
                    out.addPage(page)
                    PDPageContentStream(out, page).use { it.drawImage(image, 0f, 0f, w.toFloat(), h.toFloat()) }
                    progress(i + 1, renderer.pageCount)
                }
            }
            out
        } else {
            PdfEngine.load(input).also { it.isAllSecurityToBeRemoved = true }
        }
        doc.use {
            val now = Calendar.getInstance()
            it.documentInformation = PDDocumentInformation().apply {
                this.title = title
                producer = "Pagewell"
                creationDate = now
                modificationDate = now
            }
            val metadata = PDMetadata(it)
            metadata.importXMPMetadata(xmp(title, now.time).toByteArray(Charsets.UTF_8))
            it.documentCatalog.metadata = metadata

            val iccStream = PDStream(it, iccProfile.inputStream(), COSName.FLATE_DECODE)
            iccStream.cosObject.setInt(COSName.N, 3)
            val intent = COSDictionary().apply {
                setItem(COSName.TYPE, COSName.getPDFName("OutputIntent"))
                setItem(COSName.S, COSName.getPDFName("GTS_PDFA1"))
                setString(COSName.getPDFName("OutputConditionIdentifier"), "sRGB IEC61966-2.1")
                setString(COSName.INFO, "sRGB IEC61966-2.1")
                setItem(COSName.getPDFName("DestOutputProfile"), iccStream)
            }
            it.documentCatalog.cosObject.setItem(COSName.getPDFName("OutputIntents"), COSArray().apply { add(intent) })
            if (it.document.trailer.getCOSArray(COSName.ID) == null) {
                val id = COSString(java.util.UUID.randomUUID().toString().toByteArray())
                it.document.trailer.setItem(COSName.ID, COSArray().apply { add(id); add(id) })
            }
            it.save(output)
        }
    }

    private fun xmp(title: String, date: Date): String {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).apply { timeZone = TimeZone.getDefault() }.format(date)
        val safe = title.replace("&", "&amp;").replace("<", "&lt;")
        return """<?xpacket begin="${"\uFEFF"}" id="W5M0MpCehiHzreSzNTczkc9d"?>
<x:xmpmeta xmlns:x="adobe:ns:meta/"><rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
<rdf:Description rdf:about="" xmlns:pdfaid="http://www.aiim.org/pdfa/ns/id/"><pdfaid:part>2</pdfaid:part><pdfaid:conformance>B</pdfaid:conformance></rdf:Description>
<rdf:Description rdf:about="" xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title><rdf:Alt><rdf:li xml:lang="x-default">$safe</rdf:li></rdf:Alt></dc:title></rdf:Description>
<rdf:Description rdf:about="" xmlns:pdf="http://ns.adobe.com/pdf/1.3/"><pdf:Producer>Pagewell</pdf:Producer></rdf:Description>
<rdf:Description rdf:about="" xmlns:xmp="http://ns.adobe.com/xap/1.0/"><xmp:CreateDate>$iso</xmp:CreateDate><xmp:ModifyDate>$iso</xmp:ModifyDate></rdf:Description>
</rdf:RDF></x:xmpmeta>
<?xpacket end="w"?>"""
    }

    // ---------------- Compare ----------------

    /**
     * Builds a comparison report: each page pair side by side with changed pixels highlighted in
     * red, followed by the words that were removed (red) and added (green).
     */
    suspend fun compare(first: File, second: File, firstName: String, secondName: String, output: File, progress: Progress = { _, _ -> }): Int {
        val report = PdfDocument()
        var changedPages = 0
        PdfPageRenderer(first).use { a ->
            PdfPageRenderer(second).use { b ->
                PdfEngine.load(first).use { docA ->
                    PdfEngine.load(second).use { docB ->
                        val extractA = PdfTextExtractor(docA)
                        val extractB = PdfTextExtractor(docB)
                        val total = maxOf(a.pageCount, b.pageCount)
                        for (i in 0 until total) {
                            currentCoroutineContext().ensureActive()
                            val bmpA = if (i < a.pageCount) a.renderFit(i, 700) else null
                            val bmpB = if (i < b.pageCount) b.renderFit(i, 700) else null
                            val wordsA = if (i < a.pageCount) words(extractA, i) else emptyList()
                            val wordsB = if (i < b.pageCount) words(extractB, i) else emptyList()
                            val diff = WordDiff.diff(wordsA, wordsB)
                            val (diffMask, pixelChanges) = pixelDiff(bmpA, bmpB)
                            if (pixelChanges > 0 || diff.any { it.first != 0 }) changedPages++
                            drawReportPage(report, i, total, firstName, secondName, bmpA, bmpB, diffMask, diff)
                            bmpA?.recycle(); bmpB?.recycle(); diffMask?.recycle()
                            progress(i + 1, total)
                        }
                    }
                }
            }
        }
        output.outputStream().use { report.writeTo(it) }
        report.close()
        return changedPages
    }

    private fun words(extractor: PdfTextExtractor, page: Int): List<String> =
        extractor.extractPage(page).joinToString(" ") { it.text }.split(Regex("\\s+")).filter { it.isNotBlank() }

    /** Red overlay where the two renders differ noticeably; returns the overlay and changed-pixel count. */
    private fun pixelDiff(a: Bitmap?, b: Bitmap?): Pair<Bitmap?, Int> {
        if (a == null || b == null) return null to 1
        val w = minOf(a.width, b.width)
        val h = minOf(a.height, b.height)
        val sa = Bitmap.createScaledBitmap(a, w, h, true)
        val sb = Bitmap.createScaledBitmap(b, w, h, true)
        val pa = IntArray(w * h).also { sa.getPixels(it, 0, w, 0, 0, w, h) }
        val pb = IntArray(w * h).also { sb.getPixels(it, 0, w, 0, 0, w, h) }
        if (sa !== a) sa.recycle()
        if (sb !== b) sb.recycle()
        var changed = 0
        val mask = IntArray(w * h)
        for (i in pa.indices) {
            val d = kotlin.math.abs(Color.red(pa[i]) - Color.red(pb[i])) + kotlin.math.abs(Color.green(pa[i]) - Color.green(pb[i])) +
                kotlin.math.abs(Color.blue(pa[i]) - Color.blue(pb[i]))
            if (d > 90) { mask[i] = Color.argb(150, 230, 0, 0); changed++ }
        }
        return Bitmap.createBitmap(mask, w, h, Bitmap.Config.ARGB_8888) to changed
    }

    private fun drawReportPage(
        report: PdfDocument, index: Int, total: Int, firstName: String, secondName: String,
        a: Bitmap?, b: Bitmap?, mask: Bitmap?, diff: List<Pair<Int, String>>,
    ) {
        val pageW = 842; val pageH = 595 // A4 landscape
        val page = report.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, index + 1).create())
        val c = page.canvas
        val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12f; isFakeBoldText = true }
        val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; color = Color.DKGRAY }
        c.drawText("Page ${index + 1} of $total", 24f, 24f, title)
        val colW = 260f
        val imgTop = 48f
        val imgH = 330f
        fun drawImage(bmp: Bitmap?, x: Float, label: String, overlay: Bitmap?) {
            c.drawText(label.take(48), x, imgTop - 6, small)
            if (bmp == null) { c.drawText("(no page)", x + 8, imgTop + 20, small); return }
            val scale = minOf(colW / bmp.width, imgH / bmp.height)
            val dst = android.graphics.RectF(x, imgTop, x + bmp.width * scale, imgTop + bmp.height * scale)
            c.drawBitmap(bmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            overlay?.let { c.drawBitmap(it, null, dst, null) }
            c.drawRect(dst, Paint().apply { style = Paint.Style.STROKE; color = Color.LTGRAY })
        }
        drawImage(a, 24f, firstName, null)
        drawImage(b, 24f + colW + 16f, "$secondName (changes in red)", mask)

        val listX = 24f + colW * 2 + 40f
        val listW = pageW - listX - 24f
        val removed = diff.filter { it.first < 0 }.joinToString(" ") { it.second }
        val added = diff.filter { it.first > 0 }.joinToString(" ") { it.second }
        val text = buildString {
            if (removed.isEmpty() && added.isEmpty()) append("No text changes on this page.")
            if (removed.isNotEmpty()) append("Removed:\n").append(removed.take(900)).append("\n\n")
            if (added.isNotEmpty()) append("Added:\n").append(added.take(900))
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f }, listW.toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
        c.save()
        c.translate(listX, imgTop)
        c.clipRect(0f, 0f, listW, pageH - imgTop - 24f)
        layout.draw(c)
        c.restore()
        report.finishPage(page)
    }
}

/** Word-level diff (longest common subsequence). -1 removed, 0 same, +1 added. */
object WordDiff {
    fun diff(a: List<String>, b: List<String>): List<Pair<Int, String>> {
        // Bound the work on very long pages.
        val x = a.take(1500)
        val y = b.take(1500)
        val lcs = Array(x.size + 1) { IntArray(y.size + 1) }
        for (i in x.indices.reversed()) for (j in y.indices.reversed()) {
            lcs[i][j] = if (x[i] == y[j]) lcs[i + 1][j + 1] + 1 else maxOf(lcs[i + 1][j], lcs[i][j + 1])
        }
        val out = mutableListOf<Pair<Int, String>>()
        var i = 0; var j = 0
        while (i < x.size && j < y.size) {
            when {
                x[i] == y[j] -> { out += 0 to x[i]; i++; j++ }
                lcs[i + 1][j] >= lcs[i][j + 1] -> { out += -1 to x[i]; i++ }
                else -> { out += 1 to y[j]; j++ }
            }
        }
        while (i < x.size) out += -1 to x[i++]
        while (j < y.size) out += 1 to y[j++]
        return out
    }
}
