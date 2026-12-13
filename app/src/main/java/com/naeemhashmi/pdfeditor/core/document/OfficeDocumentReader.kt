package com.naeemhashmi.pdfeditor.core.document

import com.naeemhashmi.pdfeditor.core.office.officeMainPart
import com.naeemhashmi.pdfeditor.core.office.XNode
import com.naeemhashmi.pdfeditor.core.office.resolvePath
import java.io.File
import java.util.zip.ZipFile

/** Reads meaningful Office content in document, slide or sheet order. */
internal fun readOfficeDocument(file: File, format: DocumentFormat, checkCancelled: () -> Unit = {}): List<DocumentBlock> =
    ZipFile(file).use { zip ->
        val source = OfficeParts(zip, checkCancelled)
        DocumentBlocks().apply {
            when (format) {
                DocumentFormat.WORD -> word(source, zip.officeMainPart("word/document.xml"))
                DocumentFormat.POWERPOINT -> presentation(source, checkCancelled, zip.officeMainPart("ppt/presentation.xml"))
                DocumentFormat.EXCEL -> workbook(source, checkCancelled, zip.officeMainPart("xl/workbook.xml"))
                else -> error("This format is not an Office document.")
            }
        }.result()
    }

private class OfficeParts(private val zip: ZipFile, private val checkCancelled: () -> Unit) {
    private var remaining = 32 * 1024 * 1024

    fun xml(path: String): XNode? {
        checkCancelled()
        val entry = zip.getEntry(path) ?: return null
        val limit = minOf(12 * 1024 * 1024, remaining)
        if (entry.size > limit) throw DocumentLimitException()
        val bytes = zip.getInputStream(entry).use { readDocumentBytes(it, limit, checkCancelled) }
        remaining -= bytes.size
        var nodes = 0
        return bytes.inputStream().use { input ->
            XNode.parse(input) { depth ->
                checkCancelled()
                if (depth > 128 || ++nodes > 200_000) throw DocumentLimitException()
            }
        }
    }

    fun relatedPart(path: String, type: String): String? {
        val dir = path.substringBeforeLast('/', "")
        return xml((if (dir.isEmpty()) "" else "$dir/") + "_rels/${path.substringAfterLast('/')}.rels")
            ?.find("Relationship")?.firstOrNull { it.attr("Type")?.endsWith("/$type") == true && !it.attr("TargetMode").equals("External", true) }
            ?.attr("Target")?.let { resolvePath(dir,it) }
    }

    fun required(path: String): XNode = requireNotNull(xml(path)) { "This file does not contain the expected Office document data." }

    fun relationships(path: String): Map<String, String> {
        val dir = path.substringBeforeLast('/', "")
        return xml((if (dir.isEmpty()) "" else "$dir/") + "_rels/${path.substringAfterLast('/')}.rels")
            ?.find("Relationship").orEmpty()
            .filterNot { it.attr("TargetMode").equals("External", ignoreCase = true) }
            .mapNotNull { node ->
                val id = node.attr("Id") ?: return@mapNotNull null
                val target = node.attr("Target") ?: return@mapNotNull null
                id to resolvePath(dir, target)
            }.toMap()
    }
}

private fun DocumentBlocks.word(source: OfficeParts, mainPart: String) {
    val body = requireNotNull(source.required(mainPart).find("body").firstOrNull()) {
        "This Word document has no readable body."
    }
    val headingStyles = source.xml(source.relatedPart(mainPart, "styles") ?: "word/styles.xml")?.find("style").orEmpty()
        .filter { style ->
            style.path("pPr", "outlineLvl")?.attr("val")?.toIntOrNull()?.let { it in 0..8 } == true ||
                style.child("name")?.attr("val").orEmpty().matches(Regex("heading ?[1-9]", RegexOption.IGNORE_CASE))
        }.mapNotNull { it.attr("styleId") }.toSet()

    fun paragraph(node: XNode, prefix: String = "") {
        val properties = node.child("pPr")
        val style = properties?.child("pStyle")?.attr("val").orEmpty()
        val heading = style in headingStyles || style.matches(Regex("Heading[1-9]", RegexOption.IGNORE_CASE)) ||
            properties?.child("outlineLvl")?.attr("val")?.toIntOrNull()?.let { it in 0..8 } == true
        val text = wordText(node)
        if (text.isNotBlank()) {
            val marker = if (properties?.child("numPr") != null) "• " else ""
            add(prefix + marker + text, if (heading) DocumentRole.HEADING else DocumentRole.BODY)
        }
        node.find("docPr").forEach { image ->
            val description = image.attr("descr")?.takeIf(String::isNotBlank)
                ?: image.attr("title")?.takeIf(String::isNotBlank)
            add(description?.let { "Image: $it" } ?: "Image without a description")
        }
    }
    var tableIndex = 0
    body.children.forEach { child ->
        when (child.local) {
            "p" -> paragraph(child)
            "tbl" -> {
                val rows = child.all("tr")
                data class Cell(val row: Int,val column: Int,var text: String,var width: Int,var span: Int = 1,val header: Boolean = false)
                val cells = mutableListOf<Cell>()
                var above = emptyMap<Int,Cell>()
                var columns = child.child("tblGrid")?.all("gridCol")?.size ?: 0
                val rtl = child.path("tblPr","bidiVisual")?.let { it.attr("val") !in setOf("0","false","off") } == true
                rows.forEachIndexed { row, tableRow ->
                    var column = tableRow.path("trPr","gridBefore")?.attr("val")?.toIntOrNull()?.coerceIn(0,255) ?: 0
                    val next = mutableMapOf<Int,Cell>()
                    var horizontal: Cell? = null
                    val header = tableRow.path("trPr","tblHeader")?.let { it.attr("val") !in setOf("0","false","off") } == true
                    tableRow.all("tc").forEach { node ->
                        val width = node.path("tcPr","gridSpan")?.attr("val")?.toIntOrNull()?.coerceIn(1,256) ?: 1
                        val text = node.find("p").map(::wordText).filter(String::isNotBlank).joinToString("\n")
                        val merge = node.path("tcPr","vMerge")
                        val previous = above[column]
                        val hMerge = node.path("tcPr","hMerge")
                        if (hMerge != null && hMerge.attr("val") != "restart" && horizontal != null) {
                            horizontal!!.width += width
                            if (text.isNotBlank()) horizontal!!.text = listOf(horizontal!!.text,text).filter(String::isNotBlank).joinToString("\n")
                        } else if (merge != null && merge.attr("val") != "restart" && previous != null && previous.width == width) {
                            previous.span = row-previous.row+1
                            if (text.isNotBlank()) previous.text = listOf(previous.text,text).filter(String::isNotBlank).joinToString("\n")
                            repeat(width) { next[column+it] = previous }
                        } else {
                            val value = Cell(row,column,text,width,header = header)
                            cells += value
                            horizontal = value.takeIf { hMerge?.attr("val") == "restart" }
                            if (merge != null) repeat(width) { next[column+it] = value }
                        }
                        column += width
                        if (column > 512) throw DocumentLimitException()
                    }
                    columns = maxOf(columns,column);above = next
                }
                cells.forEach { cell -> add(cell.text,cell = DocumentCell(tableIndex,cell.row,cell.column,rows.size,columns,cell.span,cell.width,cell.header,rtl)) }
                tableIndex++
            }
            "sdt" -> child.find("p").forEach { paragraph(it) }
        }
    }
}

private fun wordText(node: XNode): String = buildString {
    fun appendNode(part: XNode) {
        when (part.local) {
            "t" -> append(part.text)
            "tab" -> append('\t')
            "br", "cr" -> append('\n')
            "del" -> Unit
            "docPr" -> Unit
            else -> part.children.forEach(::appendNode)
        }
    }
    appendNode(node)
}.trim()

private fun DocumentBlocks.presentation(source: OfficeParts, checkCancelled: () -> Unit, part: String) {
    val relationships = source.relationships(part)
    val slides = source.required(part).find("sldId")
    slides.forEachIndexed { index, slideId ->
        checkCancelled()
        val path = relationships[slideId.relId()] ?: error("A slide is missing from this presentation.")
        val slide = source.required(path)
        val tree = slide.find("spTree").firstOrNull()
        val titleShape = tree?.find("sp")?.firstOrNull { shape ->
            shape.find("ph").any { it.attr("type") in setOf("title", "ctrTitle") }
        }
        val title = titleShape?.find("p")?.map(::drawingText)?.filter(String::isNotBlank)?.joinToString(" ").orEmpty()
        add(if (title.isBlank()) "Slide ${index + 1} of ${slides.size}" else "Slide ${index + 1} of ${slides.size}: $title", DocumentRole.HEADING)

        fun shape(node: XNode) {
            if (node === titleShape) return
            when (node.local) {
                "sp" -> node.child("txBody")?.all("p")?.forEach { add(drawingText(it)) }
                "pic" -> node.find("cNvPr").firstOrNull()?.attr("descr")?.takeIf(String::isNotBlank)
                    ?.let { add("Image: $it") }
                "graphicFrame" -> node.find("tr").forEachIndexed { row, line ->
                    line.all("tc").forEachIndexed { column, cell ->
                        val text = cell.find("p").map(::drawingText).filter(String::isNotBlank).joinToString(" ")
                        if (text.isNotBlank()) add("Row ${row + 1}, column ${column + 1}: $text")
                    }
                }
                "grpSp" -> node.children.forEach(::shape)
            }
        }
        tree?.children?.forEach(::shape)
    }
}

private fun drawingText(paragraph: XNode): String = paragraph.children.joinToString("") { child ->
    if (child.local == "br") "\n" else child.find("t").joinToString("") { it.text.toString() }
}.trim()

private fun DocumentBlocks.workbook(source: OfficeParts, checkCancelled: () -> Unit, part: String) {
    val relationships = source.relationships(part)
    val sheets = source.required(part).find("sheet")
    val shared = source.xml(source.relatedPart(part, "sharedStrings") ?: "xl/sharedStrings.xml")?.find("si").orEmpty().map { it.spreadsheetText() }
    sheets.forEach { sheet ->
        checkCancelled()
        val path = relationships[sheet.relId()] ?: error("A sheet is missing from this workbook.")
        add("Sheet: ${sheet.attr("name") ?: "Unnamed"}", DocumentRole.HEADING)
        source.required(path).find("row").forEachIndexed { rowIndex, row ->
            checkCancelled()
            row.all("c").forEachIndexed { cellIndex, cell ->
                val raw = cell.child("v")?.text?.toString().orEmpty()
                val address = cell.attr("r")?.let { "Cell $it" }
                    ?: "Row ${row.attr("r") ?: rowIndex + 1}, column ${cellIndex + 1}"
                val value = when (cell.attr("t")) {
                    "s" -> raw.toIntOrNull()?.let(shared::getOrNull).orEmpty()
                    "inlineStr" -> cell.child("is")?.spreadsheetText().orEmpty()
                    "b" -> if (raw == "1") "True" else if (raw == "0") "False" else raw
                    else -> raw
                }
                val formula = cell.child("f")?.text?.toString()
                if (value.isNotBlank()) add("$address: $value")
                else if (!formula.isNullOrBlank()) add("$address: Formula $formula. No saved result.")
            }
        }
    }
}

private fun XNode.spreadsheetText(): String = children.joinToString("") {
    when (it.local) {
        "t" -> it.text.toString()
        "r" -> it.child("t")?.text?.toString().orEmpty()
        else -> ""
    }
}
