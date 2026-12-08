package com.naeemhashmi.pdfeditor.core.office

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.LocaleSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.util.Xml
import com.naeemhashmi.pdfeditor.core.text.isRightToLeft
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipFile

/** Tiny XML tree, enough for walking Office documents. */
internal class XNode(val name: String, val attrs: Map<String, String>) {
    val children = mutableListOf<XNode>()
    val text = StringBuilder()

    /** Local name without the namespace prefix. */
    val local: String get() = name.substringAfter(':')

    /** The relationship id (`r:id`), which some elements carry beside a plain numeric `id`. */
    fun relId(): String? = attrs.entries.firstOrNull { it.key.endsWith(":id") }?.value

    fun attr(localName: String): String? = attrs[localName] ?: attrs.entries.firstOrNull { it.key.substringAfter(':') == localName }?.value
    fun child(localName: String): XNode? = children.firstOrNull { it.local == localName }
    fun all(localName: String): List<XNode> = children.filter { it.local == localName }
    fun path(vararg names: String): XNode? = names.fold(this as XNode?) { n, name -> n?.child(name) }

    /** Depth-first search for descendants. */
    fun find(localName: String): List<XNode> {
        val out = mutableListOf<XNode>()
        fun walk(n: XNode) { for (c in n.children) { if (c.local == localName) out += c; walk(c) } }
        walk(this)
        return out
    }

    companion object {
        fun parse(input: InputStream, onStartTag: (Int) -> Unit = {}): XNode {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(input, null)
            val root = XNode("#root", emptyMap())
            val stack = ArrayDeque<XNode>().apply { addLast(root) }
            while (true) {
                when (parser.next()) {
                    XmlPullParser.START_TAG -> {
                        onStartTag(stack.size)
                        val attrs = (0 until parser.attributeCount).associate { parser.getAttributeName(it) to parser.getAttributeValue(it) }
                        val node = XNode(parser.name, attrs)
                        stack.last().children += node
                        stack.addLast(node)
                    }
                    XmlPullParser.END_TAG -> stack.removeLast()
                    XmlPullParser.TEXT -> stack.last().text.append(parser.text)
                    XmlPullParser.END_DOCUMENT -> return root
                }
            }
        }
    }
}

/**
 * Word, PowerPoint and Excel to PDF, entirely on the device. Documents are parsed from their
 * Office Open XML and laid out with Android's text engine (so Urdu and other scripts shape
 * correctly). Simple to moderately complex documents convert well; advanced features such as
 * charts, SmartArt, text wrapping around images and formulas are approximated or skipped.
 */
object OfficeToPdf {

    suspend fun convert(input: File, sourceName: String, output: File, progress: (Int, Int) -> Unit = { _, _ -> }) {
        val sink = PdfPageSink()
        try {
            render(input, sourceName, sink, progress)
            sink.writeTo(output)
        } finally {
            sink.close()
        }
    }

    /** Lays the document out page by page into [sink] (a PDF on the phone, bitmaps in tests). */
    suspend fun render(input: File, sourceName: String, sink: PageSink, progress: (Int, Int) -> Unit = { _, _ -> }) {
        when (sourceName.substringAfterLast('.', "").lowercase()) {
            "docx" -> DocxRenderer(input).render(sink, progress)
            "pptx" -> PptxRenderer(input).render(sink, progress)
            "xlsx" -> XlsxRenderer(input).render(sink, progress)
            "txt", "md", "csv" -> PlainTextRenderer.render(input, sink)
            "doc", "ppt", "xls" -> throw IllegalArgumentException(
                "Old Office files (.doc, .ppt, .xls) are not supported yet. Save the file as .docx, .pptx or .xlsx and try again.",
            )
            else -> throw IllegalArgumentException("Choose a Word (.docx), PowerPoint (.pptx), Excel (.xlsx) or text file")
        }
    }
}

/** Where laid-out pages go. Units are PDF points. */
interface PageSink {
    fun begin(width: Int, height: Int): Canvas
    fun end()
    val pageCount: Int
}

/** Writes real PDF pages with Android's PdfDocument (text stays selectable). */
class PdfPageSink : PageSink, AutoCloseable {
    private val doc = PdfDocument()
    private var page: PdfDocument.Page? = null
    override var pageCount = 0
        private set

    override fun begin(width: Int, height: Int): Canvas =
        doc.startPage(PdfDocument.PageInfo.Builder(width, height, ++pageCount).create()).also { page = it }.canvas

    override fun end() { page?.let { doc.finishPage(it) }; page = null }

    fun writeTo(file: File) {
        if (pageCount == 0) throw IllegalArgumentException("The document has no content to convert")
        file.outputStream().use { doc.writeTo(it) }
    }

    override fun close() = doc.close()
}

/** Renders pages to bitmaps (tests and previews). */
class BitmapPageSink(private val scale: Float = 1f) : PageSink {
    val pages = mutableListOf<Bitmap>()
    override val pageCount: Int get() = pages.size

    override fun begin(width: Int, height: Int): Canvas {
        val bitmap = Bitmap.createBitmap((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        pages += bitmap
        return Canvas(bitmap).apply { scale(scale, scale) }
    }

    override fun end() = Unit
}

/** Places blocks top to bottom on pages, starting new pages as needed. */
internal class FlowWriter(private val sink: PageSink, private val pageW: Int, private val pageH: Int, private val margin: Float,private val right: Float = margin,private val top: Float = margin,private val bottom: Float = margin) {
    private var current: Canvas? = null
    var y = top
        private set
    val contentWidth: Float get() = pageW - margin - right
    val canvas: Canvas get() = current ?: newPage()

    fun newPage(): Canvas {
        if (current != null) sink.end()
        return sink.begin(pageW, pageH).also { current = it; y = top }
    }

    fun ensure(height: Float) {
        if (current == null) newPage()
        if (y + height > pageH - bottom && y > top) newPage()
    }

    fun space(points: Float) { y += points }

    /** Draws a text layout, splitting it across pages line by line. */
    fun text(layout: StaticLayout, x: Float = margin) {
        if (current == null) newPage()
        var line = 0
        while (line < layout.lineCount) {
            val available = pageH - bottom - y
            var last = line
            while (last < layout.lineCount && layout.getLineBottom(last) - layout.getLineTop(line) <= available) last++
            if (last == line) {
                if (y > top) { newPage(); continue }
                last = line + 1 // a single line taller than a page: draw it anyway
            }
            val top = layout.getLineTop(line).toFloat()
            val bottom = layout.getLineBottom(last - 1).toFloat()
            canvas.save()
            canvas.translate(x, y - top)
            canvas.clipRect(0f, top, layout.width.toFloat(), bottom)
            layout.draw(canvas)
            canvas.restore()
            y += bottom - top
            line = last
            if (line < layout.lineCount) newPage()
        }
    }

    fun image(bitmap: Bitmap, width: Float, height: Float) {
        val scale = minOf(1f, contentWidth / width, (pageH - top - bottom) / height)
        val w = width * scale
        val h = height * scale
        ensure(h)
        canvas.drawBitmap(bitmap, null, RectF(margin, y, margin + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
        y += h
    }

    fun finish() {
        if (current == null) newPage()
        sink.end()
        current = null
    }
}

internal fun layoutOf(text: CharSequence, paint: TextPaint, width: Int, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL, spacing: Float = 1.15f): StaticLayout =
    StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
        .setAlignment(align)
        .setLineSpacing(0f, spacing)
        .setIncludePad(true)
        .build()

private fun SpannableStringBuilder.appendStyled(text: String, bold: Boolean, italic: Boolean, underline: Boolean, sizePt: Float?, color: Int?) {
    if (text.isEmpty()) return
    val start = length
    append(text)
    val end = length
    val style = when { bold && italic -> Typeface.BOLD_ITALIC; bold -> Typeface.BOLD; italic -> Typeface.ITALIC; else -> null }
    style?.let { setSpan(StyleSpan(it), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    if (underline) setSpan(UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    sizePt?.let { setSpan(AbsoluteSizeSpan(it.toInt().coerceAtLeast(1)), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    color?.let { setSpan(ForegroundColorSpan(it), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    // Urdu runs use the Urdu (Nastaliq) system font.
    if (text.isRightToLeft()) setSpan(LocaleSpan(Locale.forLanguageTag("ur-PK")), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
}

private fun parseColor(hex: String?): Int? = hex?.takeIf { it.length == 6 && it != "auto" }?.let { runCatching { Color.parseColor("#$it") }.getOrNull() }

internal fun ZipFile.xml(path: String): XNode? = getEntry(path)?.let { entry ->
    val bytes = getInputStream(entry).use { com.naeemhashmi.pdfeditor.core.document.readDocumentBytes(it, 12 * 1024 * 1024) {} }
    var nodes = 0
    bytes.inputStream().use { input -> XNode.parse(input) { depth ->
        if (depth > 128 || ++nodes > 200_000) throw com.naeemhashmi.pdfeditor.core.document.DocumentLimitException()
    } }
}

internal fun ZipFile.officeMainPart(fallback: String): String =
    xml("_rels/.rels")?.find("Relationship")?.firstOrNull {
        it.attr("Type")?.endsWith("/officeDocument") == true && !it.attr("TargetMode").equals("External", true)
    }?.attr("Target")?.let { resolvePath("", it) } ?: fallback

internal fun ZipFile.relatedPart(partPath: String, type: String): String? {
    val dir = partPath.substringBeforeLast('/', "")
    val path = (if (dir.isEmpty()) "" else "$dir/") + "_rels/" + partPath.substringAfterLast('/') + ".rels"
    return xml(path)?.find("Relationship")?.firstOrNull {
        it.attr("Type")?.endsWith("/$type") == true && !it.attr("TargetMode").equals("External", true)
    }?.attr("Target")?.let { resolvePath(dir, it) }
}

private fun ZipFile.rels(partPath: String): Map<String, String> {
    val dir = partPath.substringBeforeLast('/', "")
    val relsPath = (if (dir.isEmpty()) "" else "$dir/") + "_rels/" + partPath.substringAfterLast('/') + ".rels"
    val root = xml(relsPath) ?: return emptyMap()
    return root.find("Relationship").filterNot { it.attr("TargetMode").equals("External", true) }.associate { r ->
        val target = r.attr("Target").orEmpty()
        r.attr("Id").orEmpty() to resolvePath(dir, target)
    }
}

internal fun resolvePath(dir: String, target: String): String {
    val decoded = java.net.URLDecoder.decode(target.replace("+", "%2B").replace(Regex("%(?![0-9A-Fa-f]{2})"), "%25"), "UTF-8").replace('\\', '/')
    if (decoded.startsWith("/")) return decoded.drop(1)
    val parts = (if (dir.isEmpty()) emptyList() else dir.split('/')).toMutableList()
    for (p in decoded.split('/')) when (p) { ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex); ".", "" -> Unit; else -> parts += p }
    return parts.joinToString("/")
}

private fun ZipFile.bitmap(path: String, maxSide: Int = 1600): Bitmap? = getEntry(path)?.let { e ->
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    getInputStream(e).use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    getInputStream(e).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
}

// ============================ Word ============================

private class DocxRenderer(private val file: File) {

    suspend fun render(sink: PageSink, progress: (Int, Int) -> Unit) {
        ZipFile(file).use { zip ->
            val mainPart = zip.officeMainPart("word/document.xml")
            val document = zip.xml(mainPart) ?: throw IllegalArgumentException("This is not a valid Word document")
            val rels = zip.rels(mainPart)
            val styles = zip.xml(zip.relatedPart(mainPart, "styles") ?: "word/styles.xml")
            val defaultSize = styles?.find("rPrDefault")?.firstOrNull()?.find("sz")?.firstOrNull()?.attr("val")?.toFloatOrNull()?.div(2) ?: 11f
            val headingSizes = mutableMapOf<String, Float>()
            styles?.find("style")?.forEach { s ->
                val id = s.attr("styleId") ?: return@forEach
                s.path("rPr", "sz")?.attr("val")?.toFloatOrNull()?.let { headingSizes[id] = it / 2 }
            }
            val body = document.find("body").firstOrNull() ?: throw IllegalArgumentException("The document is empty")
            val blocks = body.children.filter { it.local == "p" || it.local == "tbl" }
            fun sectionAt(start: Int): XNode? = blocks.drop(start).firstNotNullOfOrNull { it.path("pPr","sectPr") } ?: body.child("sectPr")
            fun writer(section: XNode?): FlowWriter {
                val width = section?.path("pgSz")?.attr("w")?.toFloatOrNull()?.div(20) ?: 595f
                val height = section?.path("pgSz")?.attr("h")?.toFloatOrNull()?.div(20) ?: 842f
                fun margin(side: String): Float = section?.path("pgMar")?.attr(side)?.toFloatOrNull()?.div(20) ?: 72f
                val left = margin("left") + (section?.path("pgMar")?.attr("gutter")?.toFloatOrNull()?.div(20) ?: 0f)
                require(width in 72f..2880f && height in 72f..2880f && listOf(left,margin("right"),margin("top"),margin("bottom")).all { it >= 0f } &&
                    left + margin("right") < width - 12 && margin("top") + margin("bottom") < height - 12) { "This Word section has invalid page size or margins." }
                return FlowWriter(sink,width.toInt(),height.toInt(),left,margin("right"),margin("top"),margin("bottom"))
            }
            var flow = writer(sectionAt(0))
            blocks.forEachIndexed { i, block ->
                currentCoroutineContext().ensureActive()
                when (block.local) {
                    "p" -> paragraph(zip, rels, block, flow, defaultSize, headingSizes, flow.contentWidth)
                    "tbl" -> table(zip, rels, block, flow, defaultSize, headingSizes)
                }
                val section = block.path("pPr","sectPr")
                if (section != null && i < blocks.lastIndex && section.child("type")?.attr("val") != "continuous") {
                    flow.finish(); flow = writer(sectionAt(i + 1))
                }
                if (i % 20 == 0) progress(i, blocks.size)
            }
            flow.finish()
        }
    }

    private fun paragraphText(p: XNode, defaultSize: Float, headingSizes: Map<String, Float>): Triple<SpannableStringBuilder, Float, String?> {
        val styleId = p.path("pPr", "pStyle")?.attr("val")
        val headingLevel = styleId?.let { Regex("(?i)heading\\s*(\\d)").find(it)?.groupValues?.get(1)?.toIntOrNull() }
        val isTitle = styleId?.contains("Title", ignoreCase = true) == true
        val baseSize = headingSizes[styleId] ?: when {
            isTitle -> 26f
            headingLevel == 1 -> 20f
            headingLevel == 2 -> 16f
            headingLevel != null -> 13f
            else -> defaultSize
        }
        val headingBold = isTitle || headingLevel != null
        val sb = SpannableStringBuilder()
        if (p.path("pPr", "numPr") != null) sb.append("•  ")
        for (node in p.find("r")) {
            val rPr = node.child("rPr")
            val bold = headingBold || rPr?.child("b")?.let { it.attr("val") != "0" && it.attr("val") != "false" } == true
            val italic = rPr?.child("i")?.let { it.attr("val") != "0" } == true
            val underline = rPr?.child("u")?.let { it.attr("val") != "none" } == true
            val size = rPr?.child("sz")?.attr("val")?.toFloatOrNull()?.div(2) ?: baseSize
            val color = parseColor(rPr?.child("color")?.attr("val"))
            for (c in node.children) when (c.local) {
                "t" -> sb.appendStyled(c.text.toString(), bold, italic, underline, size, color)
                "tab" -> sb.append("    ")
                "br", "cr" -> if (c.attr("type") != "page") sb.append('\n')
            }
        }
        return Triple(sb, baseSize, p.path("pPr", "jc")?.attr("val"))
    }

    private fun paragraph(zip: ZipFile, rels: Map<String, String>, p: XNode, flow: FlowWriter, defaultSize: Float, headingSizes: Map<String, Float>, width: Float) {
        if (p.find("br").any { it.attr("type") == "page" } || p.path("pPr", "pageBreakBefore") != null) flow.newPage()
        val (text, size, jc) = paragraphText(p, defaultSize, headingSizes)
        if (text.isNotBlank()) {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; color = Color.BLACK }
            val rtl = p.path("pPr", "bidi") != null || text.toString().isRightToLeft()
            val align = when (jc) {
                "center" -> Layout.Alignment.ALIGN_CENTER
                "right", "end" -> if (rtl) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE
                else -> Layout.Alignment.ALIGN_NORMAL
            }
            val spacing = p.path("pPr","spacing")
            flow.ensure(0f)
            flow.space((spacing?.attr("before")?.toFloatOrNull() ?: 0f) / 20f)
            val line = spacing?.attr("line")?.toFloatOrNull()
            val multiplier = if (spacing?.attr("lineRule") in setOf(null,"auto")) line?.div(240f) ?: 1.15f else 1.15f
            flow.text(layoutOf(text,paint,width.toInt(),align,multiplier.coerceIn(0.5f,4f)))
        } else if (p.find("drawing").isEmpty()) {
            flow.space(size * 0.8f)
        }
        // Inline pictures.
        for (drawing in p.find("drawing")) {
            val embed = drawing.find("blip").firstOrNull()?.attr("embed") ?: continue
            val extent = drawing.find("extent").firstOrNull()
            val w = extent?.attr("cx")?.toFloatOrNull()?.div(12700) ?: 200f
            val h = extent?.attr("cy")?.toFloatOrNull()?.div(12700) ?: 150f
            val bitmap = rels[embed]?.let { zip.bitmap(it) } ?: continue
            flow.image(bitmap, w, h)
            bitmap.recycle()
        }
        flow.space(p.path("pPr","spacing")?.attr("after")?.toFloatOrNull()?.div(20f) ?: size * 0.5f)
    }

    private fun table(zip: ZipFile, rels: Map<String, String>, tbl: XNode, flow: FlowWriter, defaultSize: Float, headingSizes: Map<String, Float>) {
        val rows = tbl.all("tr")
        val columns = rows.maxOfOrNull { it.all("tc").size } ?: return
        val grid = tbl.path("tblGrid")?.all("gridCol")?.mapNotNull { it.attr("w")?.toFloatOrNull() }
        val total = grid?.sum()?.takeIf { it > 0 && grid.size == columns }
        val widths = List(columns) { i -> if (total != null) flow.contentWidth * grid[i] / total else flow.contentWidth / columns }
        val border = Paint().apply { style = Paint.Style.STROKE; color = Color.GRAY; strokeWidth = 0.5f }
        val pad = 4f
        for (row in rows) {
            val cells = row.all("tc")
            val layouts = cells.mapIndexed { i, cell ->
                val text = SpannableStringBuilder()
                var size = defaultSize
                cell.all("p").forEachIndexed { n, p ->
                    val (t, s, _) = paragraphText(p, defaultSize, headingSizes)
                    if (n > 0) text.append('\n')
                    text.append(t)
                    size = s
                }
                layoutOf(text, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size }, (widths.getOrElse(i) { widths.last() } - 2 * pad).toInt())
            }
            val height = (layouts.maxOfOrNull { it.height } ?: 0) + 2 * pad
            flow.ensure(height)
            var x = flow.contentWidth.let { (flow.canvas.width - it) / 2 }
            layouts.forEachIndexed { i, layout ->
                val w = widths.getOrElse(i) { widths.last() }
                flow.canvas.drawRect(x, flow.y, x + w, flow.y + height, border)
                flow.canvas.save()
                flow.canvas.translate(x + pad, flow.y + pad)
                layout.draw(flow.canvas)
                flow.canvas.restore()
                x += w
            }
            flow.space(height)
        }
        flow.space(defaultSize * 0.6f)
    }
}

// ============================ PowerPoint ============================

private class PptxRenderer(private val file: File) {

    private class Frame(val x: Float, val y: Float, val w: Float, val h: Float)

    suspend fun render(sink: PageSink, progress: (Int, Int) -> Unit) {
        ZipFile(file).use { zip ->
            val mainPart = zip.officeMainPart("ppt/presentation.xml")
            val presentation = zip.xml(mainPart) ?: throw IllegalArgumentException("This is not a valid PowerPoint file")
            val presRels = zip.rels(mainPart)
            val size = presentation.find("sldSz").firstOrNull()
            val slideW = (size?.attr("cx")?.toFloatOrNull() ?: 9_144_000f) / 12700
            val slideH = (size?.attr("cy")?.toFloatOrNull() ?: 6_858_000f) / 12700
            val slidePaths = presentation.find("sldId").map { requireNotNull(presRels[it.relId()]) { "A slide relationship is missing from this presentation." } }
            if (slidePaths.isEmpty()) throw IllegalArgumentException("This presentation has no slides")
            val theme = presRels.values.firstOrNull { it.contains("theme") }?.let { zip.xml(it) }
            val schemeColors = theme?.find("clrScheme")?.firstOrNull()?.children?.associate { c ->
                c.local to (c.child("srgbClr")?.attr("val") ?: c.child("sysClr")?.attr("lastClr"))
            }.orEmpty()

            slidePaths.forEachIndexed { i, path ->
                currentCoroutineContext().ensureActive()
                val canvas = sink.begin(slideW.toInt(), slideH.toInt())
                canvas.drawColor(Color.WHITE)
                val slide = requireNotNull(zip.xml(path)) { "A required slide is missing from this presentation." }
                val slideRels = zip.rels(path)
                val layoutPath = slideRels.values.firstOrNull { it.contains("slideLayout") }
                val layout = layoutPath?.let { zip.xml(it) }
                val layoutRels = layoutPath?.let { zip.rels(it) }.orEmpty()
                val masterPath = layoutRels.values.firstOrNull { it.contains("slideMaster") }
                val master = masterPath?.let { zip.xml(it) }
                val masterRels = masterPath?.let { zip.rels(it) }.orEmpty()

                // Background: slide, then layout, then master.
                listOfNotNull(slide, layout, master).firstNotNullOfOrNull { it.find("bg").firstOrNull()?.find("srgbClr")?.firstOrNull()?.attr("val") }
                    ?.let { parseColor(it) }?.let { canvas.drawColor(it) }

                val ctx = Ctx(zip, schemeColors, layout, master)
                master?.let { drawTree(canvas, it.find("spTree").firstOrNull(), masterRels, ctx, decorativeOnly = true, parent = null) }
                layout?.let { drawTree(canvas, it.find("spTree").firstOrNull(), layoutRels, ctx, decorativeOnly = true, parent = null) }
                slide?.let { drawTree(canvas, it.find("spTree").firstOrNull(), slideRels, ctx, decorativeOnly = false, parent = null) }
                sink.end()
                progress(i + 1, slidePaths.size)
            }
        }
    }

    private class Ctx(val zip: ZipFile, val scheme: Map<String, String?>, val layout: XNode?, val master: XNode?)

    /** Maps group child coordinates to slide coordinates. */
    private class GroupTransform(val off: Frame, val chOff: Frame) {
        fun map(f: Frame): Frame {
            val sx = if (chOff.w > 0) off.w / chOff.w else 1f
            val sy = if (chOff.h > 0) off.h / chOff.h else 1f
            return Frame(off.x + (f.x - chOff.x) * sx, off.y + (f.y - chOff.y) * sy, f.w * sx, f.h * sy)
        }
    }

    private fun frameOf(xfrm: XNode?): Frame? {
        val off = xfrm?.child("off") ?: return null
        val ext = xfrm.child("ext") ?: return null
        return Frame(
            (off.attr("x")?.toFloatOrNull() ?: 0f) / 12700, (off.attr("y")?.toFloatOrNull() ?: 0f) / 12700,
            (ext.attr("cx")?.toFloatOrNull() ?: 0f) / 12700, (ext.attr("cy")?.toFloatOrNull() ?: 0f) / 12700,
        )
    }

    private fun color(node: XNode?, ctx: Ctx): Int? {
        node ?: return null
        node.child("srgbClr")?.attr("val")?.let { return parseColor(it) }
        node.child("schemeClr")?.attr("val")?.let { key ->
            val mapped = when (key) { "tx1" -> "dk1"; "bg1" -> "lt1"; "tx2" -> "dk2"; "bg2" -> "lt2"; else -> key }
            return parseColor(ctx.scheme[mapped])
        }
        return null
    }

    private fun placeholderFrame(ph: XNode, ctx: Ctx): Frame? {
        val type = ph.attr("type")
        val idx = ph.attr("idx")
        for (source in listOfNotNull(ctx.layout, ctx.master)) {
            val match = source.find("sp").firstOrNull { sp ->
                val other = sp.find("ph").firstOrNull() ?: return@firstOrNull false
                (idx != null && other.attr("idx") == idx) || (type != null && other.attr("type") == type)
            }
            frameOf(match?.find("xfrm")?.firstOrNull())?.let { return it }
        }
        return null
    }

    private fun drawTree(canvas: Canvas, tree: XNode?, rels: Map<String, String>, ctx: Ctx, decorativeOnly: Boolean, parent: GroupTransform?) {
        tree ?: return
        for (node in tree.children) {
            when (node.local) {
                "sp" -> {
                    val ph = node.find("ph").firstOrNull()
                    if (decorativeOnly && ph != null) continue
                    val raw = frameOf(node.child("spPr")?.child("xfrm")) ?: ph?.let { placeholderFrame(it, ctx) } ?: continue
                    val frame = parent?.map(raw) ?: raw
                    val spPr = node.child("spPr")
                    color(spPr?.child("solidFill"), ctx)?.let { fill ->
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = fill }
                        val rect = RectF(frame.x, frame.y, frame.x + frame.w, frame.y + frame.h)
                        if (spPr?.child("prstGeom")?.attr("prst") == "ellipse") canvas.drawOval(rect, paint) else canvas.drawRect(rect, paint)
                    }
                    color(spPr?.child("ln")?.child("solidFill"), ctx)?.let { stroke ->
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = stroke; style = Paint.Style.STROKE; strokeWidth = 1f }
                        canvas.drawRect(frame.x, frame.y, frame.x + frame.w, frame.y + frame.h, paint)
                    }
                    node.child("txBody")?.let { drawText(canvas, it, frame, ph, ctx) }
                }
                "pic" -> {
                    if (decorativeOnly && node.find("ph").isNotEmpty()) continue
                    val raw = frameOf(node.child("spPr")?.child("xfrm")) ?: continue
                    val frame = parent?.map(raw) ?: raw
                    val embed = node.find("blip").firstOrNull()?.attr("embed") ?: continue
                    val bitmap = rels[embed]?.let { ctx.zip.bitmap(it) } ?: continue
                    canvas.drawBitmap(bitmap, null, RectF(frame.x, frame.y, frame.x + frame.w, frame.y + frame.h), Paint(Paint.FILTER_BITMAP_FLAG))
                    bitmap.recycle()
                }
                "grpSp" -> {
                    val xfrm = node.child("grpSpPr")?.child("xfrm")
                    val off = frameOf(xfrm)
                    val chOff = xfrm?.let { x ->
                        val o = x.child("chOff"); val e = x.child("chExt")
                        Frame(
                            (o?.attr("x")?.toFloatOrNull() ?: 0f) / 12700, (o?.attr("y")?.toFloatOrNull() ?: 0f) / 12700,
                            (e?.attr("cx")?.toFloatOrNull() ?: 0f) / 12700, (e?.attr("cy")?.toFloatOrNull() ?: 0f) / 12700,
                        )
                    }
                    val transform = if (off != null && chOff != null) GroupTransform(parent?.map(off) ?: off, chOff) else parent
                    drawTree(canvas, node, rels, ctx, decorativeOnly, transform)
                }
                "graphicFrame" -> {
                    if (decorativeOnly) continue
                    val raw = frameOf(node.child("xfrm")) ?: continue
                    val frame = parent?.map(raw) ?: raw
                    node.find("tbl").firstOrNull()?.let { drawTable(canvas, it, frame, ctx) }
                }
            }
        }
    }

    private fun drawText(canvas: Canvas, body: XNode, frame: Frame, ph: XNode?, ctx: Ctx) {
        val isTitle = ph?.attr("type")?.let { it == "title" || it == "ctrTitle" } == true
        val defaultSize = if (isTitle) 32f else 18f
        val sb = SpannableStringBuilder()
        var align = Layout.Alignment.ALIGN_NORMAL
        body.all("p").forEachIndexed { i, p ->
            if (i > 0) sb.append('\n')
            val pPr = p.child("pPr")
            when (pPr?.attr("algn")) {
                "ctr" -> align = Layout.Alignment.ALIGN_CENTER
                "r" -> align = Layout.Alignment.ALIGN_OPPOSITE
            }
            val bullet = pPr?.child("buChar")?.attr("char")
            if (bullet != null && p.find("t").isNotEmpty()) sb.append("$bullet  ")
            for (c in p.children) when (c.local) {
                "r", "fld" -> {
                    val rPr = c.child("rPr")
                    sb.appendStyled(
                        c.child("t")?.text?.toString().orEmpty(),
                        bold = rPr?.attr("b") == "1" || isTitle, italic = rPr?.attr("i") == "1",
                        underline = rPr?.attr("u")?.let { it != "none" } == true,
                        sizePt = rPr?.attr("sz")?.toFloatOrNull()?.div(100) ?: defaultSize,
                        color = color(rPr?.child("solidFill"), ctx),
                    )
                }
                "br" -> sb.append('\n')
            }
        }
        if (sb.isBlank()) return
        val inset = 7f
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = defaultSize; this.color = Color.BLACK }
        val layout = layoutOf(sb, paint, (frame.w - 2 * inset).toInt(), align, 1.0f)
        val anchor = body.child("bodyPr")?.attr("anchor")
        val top = when (anchor) {
            "ctr" -> frame.y + (frame.h - layout.height) / 2
            "b" -> frame.y + frame.h - layout.height - inset
            else -> frame.y + inset
        }
        canvas.save()
        canvas.translate(frame.x + inset, top)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawTable(canvas: Canvas, tbl: XNode, frame: Frame, ctx: Ctx) {
        val widths = tbl.path("tblGrid")?.all("gridCol")?.map { (it.attr("w")?.toFloatOrNull() ?: 0f) / 12700 }.orEmpty()
        var y = frame.y
        val border = Paint().apply { style = Paint.Style.STROKE; color = Color.GRAY; strokeWidth = 0.75f }
        for (row in tbl.all("tr")) {
            val h = (row.attr("h")?.toFloatOrNull() ?: 0f) / 12700
            var x = frame.x
            var rowHeight = h
            val layouts = row.all("tc").mapIndexed { i, cell ->
                val text = cell.find("t").joinToString(" ") { it.text.toString() }
                val w = widths.getOrElse(i) { frame.w / row.all("tc").size }
                val layout = layoutOf(text, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12f }, (w - 8).toInt())
                rowHeight = maxOf(rowHeight, layout.height + 8f)
                Triple(cell, w, layout)
            }
            for ((cell, w, layout) in layouts) {
                color(cell.child("tcPr")?.child("solidFill"), ctx)?.let { canvas.drawRect(x, y, x + w, y + rowHeight, Paint().apply { color = it }) }
                canvas.drawRect(x, y, x + w, y + rowHeight, border)
                canvas.save(); canvas.translate(x + 4, y + 4); layout.draw(canvas); canvas.restore()
                x += w
            }
            y += rowHeight
        }
    }
}

// ============================ Excel ============================

private class XlsxRenderer(private val file: File) {

    suspend fun render(sink: PageSink, progress: (Int, Int) -> Unit) {
        ZipFile(file).use { zip ->
            val mainPart = zip.officeMainPart("xl/workbook.xml")
            val workbook = zip.xml(mainPart) ?: throw IllegalArgumentException("This is not a valid Excel file")
            val rels = zip.rels(mainPart)
            val shared = zip.xml(zip.relatedPart(mainPart, "sharedStrings") ?: "xl/sharedStrings.xml")?.all("sst")?.firstOrNull()?.all("si")?.map { si ->
                si.find("t").joinToString("") { it.text.toString() }
            }.orEmpty()
            val sheets = workbook.find("sheet").mapNotNull { s -> rels[s.relId()]?.let { (s.attr("name") ?: "Sheet") to it } }
            if (sheets.isEmpty()) throw IllegalArgumentException("This workbook has no sheets")

            var pageNumber = 0
            sheets.forEachIndexed { si, (name, path) ->
                currentCoroutineContext().ensureActive()
                val sheet = zip.xml(path) ?: return@forEachIndexed
                val rows = sheet.find("row").map { row ->
                    val cells = mutableMapOf<Int, String>()
                    for (c in row.all("c")) {
                        val col = columnIndex(c.attr("r").orEmpty())
                        val v = c.child("v")?.text?.toString()
                        cells[col] = when (c.attr("t")) {
                            "s" -> v?.toIntOrNull()?.let { shared.getOrNull(it) }.orEmpty()
                            "inlineStr" -> c.find("t").joinToString("") { it.text.toString() }
                            "b" -> if (v == "1") "TRUE" else "FALSE"
                            else -> v?.let { formatNumber(it) }.orEmpty()
                        }
                    }
                    cells
                }.filter { it.values.any { v -> v.isNotBlank() } }
                if (rows.isEmpty()) return@forEachIndexed
                val columns = (rows.maxOf { it.keys.maxOrNull() ?: 0 } + 1).coerceAtMost(60)
                val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f }
                val widths = List(columns) { col ->
                    (rows.take(300).maxOfOrNull { paint.measureText(it[col].orEmpty()) } ?: 0f).coerceIn(28f, 180f) + 8f
                }
                val tableWidth = widths.sum()
                val landscape = tableWidth > 595 - 72
                val pageW = if (landscape) 842 else 595
                val pageH = if (landscape) 595 else 842
                val margin = 30f
                val scale = minOf(1f, (pageW - 2 * margin) / tableWidth)
                val rowH = 14f
                val rowsPerPage = ((pageH - 2 * margin - 20) / (rowH * scale)).toInt().coerceAtLeast(5)
                val grid = Paint().apply { style = Paint.Style.STROKE; color = Color.LTGRAY; strokeWidth = 0.4f }
                val header = TextPaint(paint).apply { isFakeBoldText = true }
                var start = 0
                while (start < rows.size) {
                    pageNumber++
                    val c = sink.begin(pageW, pageH)
                    c.drawText(name, margin, margin, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; isFakeBoldText = true })
                    c.save()
                    c.translate(margin, margin + 12)
                    c.scale(scale, scale)
                    val chunk = rows.subList(start, minOf(rows.size, start + rowsPerPage))
                    // Repeat the first row as a header on continuation pages.
                    val drawn = if (start > 0) listOf(rows.first()) + chunk else chunk
                    drawn.forEachIndexed { r, row ->
                        var x = 0f
                        val y = r * rowH
                        for (col in 0 until columns) {
                            val w = widths[col]
                            c.drawRect(x, y, x + w, y + rowH, grid)
                            val text = row[col].orEmpty()
                            if (text.isNotEmpty()) {
                                val p = if (r == 0) header else paint
                                val shown = TextUtils.ellipsize(text, p, w - 6, TextUtils.TruncateAt.END).toString()
                                c.drawText(shown, x + 3, y + rowH - 4, p)
                            }
                            x += w
                        }
                    }
                    c.restore()
                    sink.end()
                    start += rowsPerPage
                }
                progress(si + 1, sheets.size)
            }
            if (pageNumber == 0) throw IllegalArgumentException("The workbook has no data")
        }
    }

    private fun columnIndex(ref: String): Int {
        var n = 0
        for (ch in ref) { if (!ch.isLetter()) break; n = n * 26 + (ch.uppercaseChar() - 'A' + 1) }
        return (n - 1).coerceAtLeast(0)
    }

    private fun formatNumber(v: String): String {
        val d = v.toDoubleOrNull() ?: return v
        return if (d == Math.floor(d) && kotlin.math.abs(d) < 1e15) d.toLong().toString() else "%.4f".format(Locale.US, d).trimEnd('0').trimEnd('.')
    }
}

// ============================ Plain text ============================

private object PlainTextRenderer {
    fun render(input: File, sink: PageSink) {
        val flow = FlowWriter(sink, 595, 842, 56f)
        val text = input.readText(Charsets.UTF_8)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f }
        val sb = SpannableStringBuilder()
        sb.appendStyled(text, bold = false, italic = false, underline = false, sizePt = null, color = null)
        flow.text(layoutOf(sb, paint, flow.contentWidth.toInt()))
        flow.finish()
    }
}
