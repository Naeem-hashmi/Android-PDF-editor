package com.naeemhashmi.pdfeditor.core.document

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import org.xml.sax.SAXException
import com.naeemhashmi.pdfeditor.core.office.officeMainPart
import com.naeemhashmi.pdfeditor.core.office.resolvePath
import com.naeemhashmi.pdfeditor.core.office.relatedPart
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import org.w3c.dom.Document
import org.w3c.dom.Element

private const val WORD_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
private const val DRAWING_NS = "http://schemas.openxmlformats.org/drawingml/2006/main"
private const val SHEET_NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
private const val REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

internal data class OfficeField(val id: String, val label: String, val text: String, val editable: Boolean)
private data class OfficeTarget(val path: String, val namespace: String, val tag: String, val index: Int)

/** Retains the original package and modifies only the XML parts with changed text. */
internal class OfficeEditSession private constructor(
    private val source: File,
    private val mainPart: String,
    val fields: List<OfficeField>,
    private val documents: Map<String, Document>,
    private val targets: Map<String, OfficeTarget>,
) {
    fun saveCopy(changes: Map<String, String>, output: File, checkCancelled: () -> Unit = {}) {
        require(source.canonicalFile != output.canonicalFile) { "Choose a new file for the edited copy." }
        val originals = fields.associateBy { it.id }
        val changed = changes.filter { (id, text) ->
            val field = requireNotNull(originals[id]) { "Unknown text field." }
            require(field.editable) { "This field cannot be edited." }
            require(text.length <= 64_000 && text.codePoints().allMatch {
                it == 9 || it == 10 || it == 13 || it in 0x20..0xD7FF || it in 0xE000..0xFFFD || it in 0x10000..0x10FFFF
            }) {
                "This text is too long or contains unsupported control characters."
            }
            field.text != text
        }
        val modified = mutableMapOf<String, Document>()
        for ((id, text) in changed) {
            checkCancelled()
            val target = targets.getValue(id)
            val document = modified.getOrPut(target.path) { documents.getValue(target.path).cloneNode(true) as Document }
            val element = document.elements(target.namespace, target.tag)[target.index]
            if (target.tag == "c") replaceCell(element, text) else replaceParagraph(element, target.namespace, text)
        }
        if (changed.keys.any { targets.getValue(it).tag == "c" }) {
            // Recalculate dependent formulas when the copy is opened in a spreadsheet app.
            // Remove saved results so Pagewell cannot display a value from before the edit.
            targets.values.filter { it.tag == "c" }.map { it.path }.distinct().forEach { path ->
                val document = modified.getOrPut(path) { documents.getValue(path).cloneNode(true) as Document }
                val namespace = document.documentElement.namespaceURI ?: SHEET_NS
                document.elements(namespace, "c").filter { it.elements(namespace, "f").isNotEmpty() }.forEach { cell ->
                    cell.elements(namespace, "v").forEach { it.parentNode.removeChild(it) }
                }
            }
            val workbook = modified.getOrPut(mainPart) { documents.getValue(mainPart).cloneNode(true) as Document }
            val namespace = workbook.documentElement.namespaceURI ?: SHEET_NS
            val properties = workbook.elements(namespace, "calcPr").firstOrNull()
                ?: workbook.createElementNS(namespace, "calcPr").also { workbook.documentElement.appendChild(it) }
            properties.setAttribute("fullCalcOnLoad", "1")
            properties.setAttribute("forceFullCalc", "1")
            properties.setAttribute("calcMode", "auto")
        }
        try {
            ZipFile(source).use { zip ->
                ZipOutputStream(output.outputStream().buffered()).use { result ->
                    var total = 0L
                    for (entry in zip.entries()) {
                        checkCancelled()
                        result.putNextEntry(ZipEntry(entry.name).apply { time = entry.time })
                        val replacement = modified[entry.name]
                        if (replacement != null) {
                            TransformerFactory.newInstance().newTransformer().transform(DOMSource(replacement), StreamResult(result))
                        } else if (!entry.isDirectory) {
                            zip.getInputStream(entry).use { input ->
                                val buffer = ByteArray(64 * 1024)
                                while (true) {
                                    checkCancelled()
                                    val size = input.read(buffer)
                                    if (size < 0) break
                                    total += size
                                    if (total > 256L * 1024 * 1024) throw DocumentLimitException()
                                    result.write(buffer, 0, size)
                                }
                            }
                        }
                        result.closeEntry()
                    }
                }
            }
        } catch (failure: Throwable) {
            output.delete()
            throw failure
        }
    }

    companion object {
        fun open(source: File, format: DocumentFormat, checkCancelled: () -> Unit = {}): OfficeEditSession =
            ZipFile(source).use { zip ->
                val names = zip.entries().asSequence().map { it.name }.toList()
                require(names.size <= 10_000 && names.distinct().size == names.size) { "This Office package is unsupported." }
                require(names.none { it.startsWith("_xmlsignatures/") }) { "Digitally signed Office files can be read. Editing would invalidate their document signature." }
                val mainPart = zip.officeMainPart(when (format) {
                    DocumentFormat.WORD -> "word/document.xml"
                    DocumentFormat.POWERPOINT -> "ppt/presentation.xml"
                    DocumentFormat.EXCEL -> "xl/workbook.xml"
                    else -> error("Choose an Office document.")
                })
                var remaining = 32 * 1024 * 1024
                val documents = mutableMapOf<String, Document>()
                fun xml(path: String): Document {
                    return documents.getOrPut(path) {
                        checkCancelled()
                        val entry = requireNotNull(zip.getEntry(path)) { "This Office file is missing a required part." }
                        val limit = minOf(remaining, 12 * 1024 * 1024)
                        val bytes = zip.getInputStream(entry).use { readDocumentBytes(it, limit, checkCancelled) }
                        remaining -= bytes.size
                        val parser = Xml.newPullParser()
                        parser.setInput(bytes.inputStream(), null)
                        var depth = 0
                        var nodes = 0
                        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                            checkCancelled()
                            when (parser.nextToken()) {
                                XmlPullParser.DOCDECL -> error("Office XML with a DTD cannot be edited.")
                                XmlPullParser.START_TAG -> if (++depth > 128 || ++nodes > 200_000) throw DocumentLimitException()
                                XmlPullParser.END_TAG -> depth--
                            }
                        }
                        val factory = DocumentBuilderFactory.newInstance().apply {
                            isNamespaceAware = true
                            isExpandEntityReferences = false
                        }
                        factory.newDocumentBuilder().apply {
                            setEntityResolver { _, _ -> throw SAXException("External XML entities are unsupported.") }
                        }.parse(bytes.inputStream())
                    }
                }
                fun relationships(path: String): Map<String, String> {
                    val dir = path.substringBeforeLast('/', "")
                    return xml((if (dir.isEmpty()) "" else "$dir/") + "_rels/${path.substringAfterLast('/')}.rels").elements("*", "Relationship")
                        .filterNot { it.getAttribute("TargetMode").equals("External", true) }
                        .associate { it.getAttribute("Id") to resolvePath(dir, it.getAttribute("Target")) }
                }
                val fields = mutableListOf<OfficeField>()
                val targets = mutableMapOf<String, OfficeTarget>()
                var characters = 0
                fun add(path: String, namespace: String, tag: String, label: String, textOf: (Element) -> String) {
                    xml(path).elements(namespace, tag).forEachIndexed { index, node ->
                        checkCancelled()
                        val text = textOf(node)
                        characters += text.length
                        if (fields.size >= 20_000 || characters > TEXT_LIMIT) throw DocumentLimitException()
                        val hasFields = node.elements(namespace, if (tag == "c") "f" else "fld").isNotEmpty() ||
                            node.elements(namespace, "fldChar").isNotEmpty() || node.elements(namespace, "fldSimple").isNotEmpty()
                        val id = "$path#$index"
                        val address = if (tag == "c") node.getAttribute("r").ifBlank { "${index + 1}" } else "${index + 1}"
                        require(id !in targets) { "Repeated Office sections cannot be edited." }
                        fields += OfficeField(id, "$label $address", text, !hasFields && text.length <= 64_000)
                        targets[id] = OfficeTarget(path, namespace, tag, index)
                    }
                }
                when (format) {
                    DocumentFormat.WORD -> {
                        val namespace = xml(mainPart).elements("*", "p").firstOrNull()?.namespaceURI ?: WORD_NS
                        add(mainPart, namespace, "p", "Paragraph") { paragraphText(it, namespace) }
                    }
                    DocumentFormat.POWERPOINT -> {
                        val path = mainPart
                        val links = relationships(path)
                        xml(path).elements("*", "sldId").forEachIndexed { index, slide ->
                            val part = requireNotNull(links[slide.relationshipId()])
                            val namespace = xml(part).elements("*", "p").firstOrNull()?.namespaceURI ?: DRAWING_NS
                            add(part, namespace, "p", "Slide ${index + 1}, paragraph") { paragraphText(it, namespace) }
                        }
                    }
                    DocumentFormat.EXCEL -> {
                        val path = mainPart
                        val links = relationships(path)
                        val namespace = xml(path).documentElement.namespaceURI ?: SHEET_NS
                        val stringsPath = zip.relatedPart(path, "sharedStrings") ?: "xl/sharedStrings.xml"
                        val strings = if (zip.getEntry(stringsPath) != null) {
                            xml(stringsPath).elements(namespace, "si").map { node ->
                                node.elements(namespace, "t").joinToString("") { it.textContent }
                            }
                        } else emptyList()
                        xml(path).elements(namespace, "sheet").forEach { sheet ->
                            val part = requireNotNull(links[sheet.relationshipId()])
                            add(part, namespace, "c", "${sheet.getAttribute("name")}, cell") { cell ->
                                val value = cell.elements(namespace, "v").firstOrNull()?.textContent.orEmpty()
                                val formula = cell.elements(namespace, "f").firstOrNull()?.textContent
                                if (formula != null) "=$formula" else when (cell.getAttribute("t")) {
                                    "s" -> strings.getOrNull(value.toIntOrNull() ?: -1).orEmpty()
                                    "inlineStr" -> cell.elements(namespace, "t").joinToString("") { it.textContent }
                                    "b" -> if (value == "1") "TRUE" else "FALSE"
                                    else -> value
                                }
                            }
                        }
                    }
                    else -> error("This format is not an Office document.")
                }
                OfficeEditSession(source, mainPart, fields, documents, targets)
            }
    }
}

private fun Element.relationshipId(): String =
    getAttributeNS(REL_NS, "id").ifBlank {
        (0 until attributes.length).map { attributes.item(it) }
            .firstOrNull { it.localName == "id" && it.namespaceURI != null }?.nodeValue.orEmpty()
    }

private fun Element.elements(namespace: String, tag: String): List<Element> {
    val nodes = getElementsByTagNameNS(namespace, tag)
    return (0 until nodes.length).map { nodes.item(it) as Element }
}

private fun Document.elements(namespace: String, tag: String): List<Element> =
    documentElement.elements(namespace, tag)

private fun paragraphText(paragraph: Element, namespace: String): String = buildString {
    fun walk(node: org.w3c.dom.Node) {
        if (node is Element && node !== paragraph && node.namespaceURI == namespace) {
            when (node.localName) {
                "p", "del" -> return
                "t" -> { append(node.textContent); return }
                "tab" -> { append('\t'); return }
                "br", "cr" -> { append('\n'); return }
            }
        }
        for (index in 0 until node.childNodes.length) walk(node.childNodes.item(index))
    }
    walk(paragraph)
}

private fun replaceParagraph(paragraph: Element, namespace: String, value: String) {
    fun owned(node: Element): Boolean {
        var ancestor = node.parentNode
        while (ancestor !== paragraph && ancestor != null) {
            if (ancestor is Element && ancestor.namespaceURI == namespace && ancestor.localName in setOf("p", "del")) return false
            ancestor = ancestor.parentNode
        }
        return ancestor === paragraph
    }
    val texts = paragraph.elements(namespace, "t").filter(::owned)
    val document = paragraph.ownerDocument
    val first = texts.firstOrNull() ?: run {
        val prefix = paragraph.prefix?.let { "$it:" }.orEmpty()
        val run = document.createElementNS(namespace, "${prefix}r")
        val text = document.createElementNS(namespace, "${prefix}t")
        run.appendChild(text)
        paragraph.appendChild(run)
        text
    }
    texts.forEach { it.textContent = "" }
    listOf("br", "cr", "tab").forEach { tag ->
        paragraph.elements(namespace, tag).filter(::owned).forEach { it.parentNode.removeChild(it) }
    }
    val lines = value.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    first.textContent = lines.first()
    first.setAttributeNS("http://www.w3.org/XML/1998/namespace", "xml:space", "preserve")
    val originalRun = first.parentNode
    val parent = if (namespace.contains("wordprocessingml")) originalRun else originalRun.parentNode
    val next = if (namespace.contains("wordprocessingml")) first.nextSibling else originalRun.nextSibling
    val prefix = first.prefix?.let { "$it:" }.orEmpty()
    for (line in lines.drop(1)) {
        parent.insertBefore(document.createElementNS(namespace, "${prefix}br"), next)
        if (namespace.contains("wordprocessingml")) {
            val text = document.createElementNS(namespace, "${prefix}t")
            text.setAttributeNS("http://www.w3.org/XML/1998/namespace", "xml:space", "preserve")
            text.textContent = line
            parent.insertBefore(text, next)
        } else {
            val run = document.createElementNS(namespace, "${prefix}r")
            originalRun.childNodes.let { children ->
                for (index in 0 until children.length) {
                    val child = children.item(index)
                    if (child is Element && child.localName == "rPr") run.appendChild(child.cloneNode(true))
                }
            }
            val text = document.createElementNS(namespace, "${prefix}t")
            text.textContent = line
            run.appendChild(text)
            parent.insertBefore(run, next)
        }
    }
}

private fun replaceCell(cell: Element, value: String) {
    val namespace = cell.namespaceURI ?: SHEET_NS
    val document = cell.ownerDocument
    cell.elements(namespace, "v").forEach { it.parentNode.removeChild(it) }
    cell.elements(namespace, "is").forEach { it.parentNode.removeChild(it) }
    val originalType = cell.getAttribute("t")
    val numeric = originalType in setOf("", "n") && value.toDoubleOrNull()?.isFinite() == true && value.matches(Regex("-?(?:0|[1-9][0-9]*)(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?"))
    val boolean = originalType == "b" && value.uppercase() in setOf("TRUE", "FALSE")
    if (numeric || boolean) {
        cell.setAttribute("t", if (boolean) "b" else "n")
        val number = document.createElementNS(namespace, "v")
        number.textContent = if (boolean) { if (value.equals("TRUE", true)) "1" else "0" } else value
        cell.insertBefore(number, cell.firstChild)
        return
    }
    cell.setAttribute("t", "inlineStr")
    val prefix = cell.prefix?.let { "$it:" }.orEmpty()
    val inline = document.createElementNS(namespace, "${prefix}is")
    val text = document.createElementNS(namespace, "${prefix}t")
    text.setAttributeNS("http://www.w3.org/XML/1998/namespace", "xml:space", "preserve")
    text.textContent = value
    inline.appendChild(text)
    cell.insertBefore(inline, cell.firstChild)
}
