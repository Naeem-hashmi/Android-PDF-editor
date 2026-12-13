package com.naeemhashmi.pdfeditor.core.document

import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.HtmlRenderer
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.URI

internal enum class DocumentFormat(val label: String, val mime: String, vararg val extensions: String) {
    TEXT("Text", "text/plain", "txt", "log"),
    MARKDOWN("Markdown", "text/markdown", "md", "markdown"),
    HTML("HTML", "text/html", "html", "htm"),
    JSON("JSON", "application/json", "json", "jsonc"),
    CSS("CSS", "text/css", "css"),
    JAVASCRIPT("JavaScript", "text/javascript", "js", "mjs", "cjs"),
    WORD("Word", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx"),
    POWERPOINT("PowerPoint", "application/vnd.openxmlformats-officedocument.presentationml.presentation", "pptx"),
    EXCEL("Excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx");

    val isOffice get() = this == WORD || this == POWERPOINT || this == EXCEL

    companion object {
        fun detect(name: String, mime: String?): DocumentFormat? {
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext in setOf("doc", "ppt", "xls")) return null
            return entries.firstOrNull { ext in it.extensions }
                ?: when (val type = mime?.substringBefore(';')?.trim()?.lowercase()) {
                    "application/javascript" -> JAVASCRIPT
                    else -> entries.firstOrNull { it.mime == type }
                }
        }
    }
}

internal enum class DocumentRole { HEADING, BODY, LINK }

internal data class DocumentCell(val table: Int, val row: Int, val column: Int, val rows: Int, val columns: Int,val rowSpan: Int = 1,val columnSpan: Int = 1,val header: Boolean = false,val rtl: Boolean = false)

internal data class DocumentBlock(
    val text: String,
    val role: DocumentRole = DocumentRole.BODY,
    val link: String? = null,
    val cell: DocumentCell? = null,
)

internal class DocumentLimitException : IllegalArgumentException("This document is too large for the built-in reader.")

internal class DocumentBlocks {
    private val blocks = mutableListOf<DocumentBlock>()
    private var characters = 0

    fun add(text: String, role: DocumentRole = DocumentRole.BODY, link: String? = null, cell: DocumentCell? = null) {
        if (text.isBlank() && cell == null) return
        characters += text.length
        if (characters > TEXT_LIMIT || blocks.size >= 50_000) throw DocumentLimitException()
        if (text.isEmpty() && cell != null) { blocks += DocumentBlock(text,role,link,cell);return }
        // Bound text layout per item. Prefer a word boundary for very long paragraphs.
        var start = 0
        while (start < text.length) {
            val limit = (start + 4096).coerceAtMost(text.length)
            val end = if (limit == text.length) limit else {
                val space = text.lastIndexOf(' ', limit)
                when {
                    space > start + 2048 -> space + 1
                    Character.isHighSurrogate(text[limit - 1]) -> limit - 1
                    else -> limit
                }
            }
            blocks += DocumentBlock(text.substring(start, end), if (start == 0) role else DocumentRole.BODY, link, cell)
            start = end
        }
    }

    fun result(): List<DocumentBlock> = blocks
}

internal const val TEXT_LIMIT = 8 * 1024 * 1024

internal fun readDocumentBytes(input: InputStream, limit: Int, checkCancelled: () -> Unit): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(32 * 1024)
    while (true) {
        checkCancelled()
        val size = input.read(buffer)
        if (size < 0) return output.toByteArray()
        if (size > limit - output.size()) throw DocumentLimitException()
        output.write(buffer, 0, size)
    }
}

private fun decodeText(bytes: ByteArray): String = when {
    bytes.size >= 2 && bytes[0] == 0xff.toByte() && bytes[1] == 0xfe.toByte() ->
        String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
    bytes.size >= 2 && bytes[0] == 0xfe.toByte() && bytes[1] == 0xff.toByte() ->
        String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
    else -> bytes.decodeToString().removePrefix("\uFEFF")
}

internal fun readTextDocument(
    input: InputStream,
    format: DocumentFormat,
    checkCancelled: () -> Unit = {},
): List<DocumentBlock> {
    return parseDocumentSource(readDocumentSource(input, format, checkCancelled), format, checkCancelled)
}

internal fun readDocumentSource(input: InputStream, format: DocumentFormat, checkCancelled: () -> Unit): String {
    val bytes = readDocumentBytes(input, TEXT_LIMIT, checkCancelled)
    if (format == DocumentFormat.HTML && bytes.isNotEmpty() &&
        !(bytes.size >= 2 && (bytes[0] == 0xff.toByte() || bytes[0] == 0xfe.toByte()))
    ) {
        val charset = Jsoup.parse(bytes.inputStream(), null, "").charset()
        return String(bytes, charset).removePrefix("\uFEFF")
    }
    return decodeText(bytes)
}

internal fun parseDocumentSource(
    source: String,
    format: DocumentFormat,
    checkCancelled: () -> Unit = {},
): List<DocumentBlock> {
    if (source.length > TEXT_LIMIT) throw DocumentLimitException()
    return when (format) {
        DocumentFormat.TEXT, DocumentFormat.JSON, DocumentFormat.CSS, DocumentFormat.JAVASCRIPT -> DocumentBlocks().apply {
            val paragraph = StringBuilder()
            fun flush() {
                add(paragraph.toString())
                paragraph.clear()
            }
            source.lineSequence().forEach { line ->
                checkCancelled()
                if (line.isBlank()) flush()
                else {
                    if (paragraph.isNotEmpty()) paragraph.append('\n')
                    paragraph.append(line)
                    if (paragraph.length >= 4096) flush()
                }
            }
            flush()
        }.result()
        DocumentFormat.HTML -> htmlBlocks(Jsoup.parse(source).body(), checkCancelled)
        DocumentFormat.MARKDOWN -> {
            val extensions = listOf(TablesExtension.create())
            val parser = Parser.builder().extensions(extensions).build()
            val renderer = HtmlRenderer.builder().extensions(extensions).escapeHtml(true).build()
            htmlBlocks(Jsoup.parse(renderer.render(parser.parse(source))).body(), checkCancelled)
        }
        else -> error("This format is not a text document.")
    }
}

private fun htmlBlocks(body: Element, checkCancelled: () -> Unit): List<DocumentBlock> {
    body.select("script,style,noscript,template,iframe,object,svg,[hidden],[aria-hidden=true]").remove()
    val output = DocumentBlocks()
    val pending = StringBuilder()
    val tables = body.select("table").toList()
    val coordinates = java.util.IdentityHashMap<Element,DocumentCell>()
    tables.forEachIndexed { tableIndex,table ->
        checkCancelled()
        val rows = table.select("tr").filter { row -> row.parents().firstOrNull { it.normalName() == "table" } === table }
        val occupiedUntil = IntArray(512)
        val cells = mutableListOf<Pair<Element,DocumentCell>>()
        var columns = 0
        val rtl = (listOf(table)+table.parents()).firstOrNull { it.hasAttr("dir") }?.attr("dir").equals("rtl",true)
        rows.forEachIndexed { rowIndex,row ->
            var column = 0
            row.children().filter { it.normalName() in setOf("td","th") }.forEach { cell ->
                val width = cell.attr("colspan").toIntOrNull()?.coerceIn(1,128) ?: 1
                val height = cell.attr("rowspan").toIntOrNull()?.coerceIn(1,(rows.size-rowIndex).coerceAtLeast(1)) ?: 1
                while (column < 512 && (column until (column+width).coerceAtMost(512)).any { occupiedUntil[it] > rowIndex }) column++
                if (column+width > 512) throw DocumentLimitException()
                repeat(width) { occupiedUntil[column+it] = rowIndex+height }
                cells += cell to DocumentCell(tableIndex,rowIndex,column,rows.size,0,height,width,cell.normalName() == "th",rtl)
                column += width;columns = maxOf(columns,column)
            }
        }
        cells.forEach { (element,cell) -> coordinates[element] = cell.copy(columns = columns) }
    }
    fun flush(role: DocumentRole = DocumentRole.BODY) {
        output.add(pending.toString().trim(), role)
        pending.clear()
    }

    fun walk(element: Element, depth: Int) {
        checkCancelled()
        if (depth > 128) throw DocumentLimitException()
        when (element.normalName()) {
            "h1", "h2", "h3", "h4", "h5", "h6" -> {
                flush()
                output.add(element.text(), DocumentRole.HEADING)
            }
            "a" -> {
                val linkText = element.text().ifBlank { element.attr("aria-label") }
                val address = webLink(element.attr("href"))
                if (address == null || linkText.isBlank()) pending.append(linkText)
                else {
                    flush()
                    output.add(linkText, DocumentRole.LINK, address)
                }
            }
            "img" -> if (element.attr("alt").isNotBlank()) {
                pending.append(' ').append(element.attr("alt")).append(' ')
            }
            "br" -> pending.append('\n')
            "pre" -> {
                flush()
                output.add(element.wholeText())
            }
            "tr" -> {
                flush()
                element.children().forEach { cell ->
                    if (cell.normalName() in setOf("th", "td")) output.add(cell.text(),cell = coordinates[cell])
                }
            }
            else -> {
                val boundary = element.isBlock
                if (boundary) flush()
                if (element.normalName() == "li") pending.append("• ")
                element.childNodes().forEach { child ->
                    when (child) {
                        is TextNode -> pending.append(child.text())
                        is Element -> walk(child, depth + 1)
                    }
                }
                if (boundary) flush()
            }
        }
    }

    walk(body, 0)
    flush()
    return output.result()
}

private fun webLink(value: String): String? {
    val uri = runCatching { URI(value) }.getOrNull() ?: return null
    return value.takeIf { uri.scheme?.lowercase() in setOf("https", "http") && uri.host != null && uri.userInfo == null }
}

/** The UTF-8 BOM takes precedence over legacy HTML charset declarations without rewriting source. */
internal fun writeDocumentSource(output: OutputStream, source: String, format: DocumentFormat) {
    output.bufferedWriter(Charsets.UTF_8).use { writer ->
        if (format == DocumentFormat.HTML) writer.write("\uFEFF")
        writer.write(source)
    }
}
