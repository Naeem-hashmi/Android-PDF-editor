package com.naeemhashmi.pdfeditor.core.office

import com.naeemhashmi.pdfeditor.core.text.ExtractedDocument
import com.naeemhashmi.pdfeditor.core.text.TextBlock
import com.naeemhashmi.pdfeditor.core.text.isRightToLeft
import java.io.File

/**
 * Writes extracted text as an editable Word document (.docx) without any Office library:
 * headings map to Word heading styles, Urdu paragraphs are marked right-to-left, and each
 * PDF page starts on a new Word page.
 */
object DocxWriter {

    private const val W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"

    fun write(document: ExtractedDocument, output: File, pageBreaks: Boolean = true) {
        val body = StringBuilder()
        document.pages.forEachIndexed { i, page ->
            if (i > 0 && pageBreaks) body.append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
            for (block in page.blocks) body.append(paragraph(block))
        }
        if (body.isEmpty()) body.append("<w:p/>")

        OoxmlPackage(output).use { pkg ->
            pkg.xml("[Content_Types].xml", CONTENT_TYPES)
            pkg.xml("_rels/.rels", ROOT_RELS)
            pkg.xml("word/_rels/document.xml.rels", DOCUMENT_RELS)
            pkg.xml("word/styles.xml", STYLES)
            pkg.xml(
                "word/document.xml",
                "<w:document xmlns:w=\"$W\"><w:body>$body" +
                    "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>" +
                    "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/>" +
                    "</w:sectPr></w:body></w:document>",
            )
        }
    }

    private fun paragraph(block: TextBlock): String {
        val rtl = block.text.isRightToLeft()
        val style = when (block) {
            is TextBlock.Heading -> "<w:pStyle w:val=\"Heading${block.level.coerceIn(1, 2)}\"/>"
            is TextBlock.Paragraph -> ""
        }
        val pPr = style + if (rtl) "<w:bidi/>" else ""
        val bold = block is TextBlock.Paragraph && block.bold
        val rPr = buildString {
            if (bold) append("<w:b/><w:bCs/>")
            if (rtl) append("<w:rtl/><w:lang w:bidi=\"ur-PK\"/>")
        }
        return "<w:p>" + (if (pPr.isNotEmpty()) "<w:pPr>$pPr</w:pPr>" else "") +
            "<w:r>" + (if (rPr.isNotEmpty()) "<w:rPr>$rPr</w:rPr>" else "") +
            "<w:t xml:space=\"preserve\">${block.text.xmlEscape()}</w:t></w:r></w:p>"
    }

    private const val CONTENT_TYPES =
        "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
            "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
            "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
            "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
            "<Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/>" +
            "</Types>"

    private const val ROOT_RELS =
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>" +
            "</Relationships>"

    private const val DOCUMENT_RELS =
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>" +
            "</Relationships>"

    private const val STYLES =
        "<w:styles xmlns:w=\"$W\">" +
            "<w:docDefaults><w:rPrDefault><w:rPr>" +
            "<w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:eastAsia=\"Calibri\" w:cs=\"Noto Nastaliq Urdu\"/>" +
            "<w:sz w:val=\"22\"/><w:szCs w:val=\"24\"/><w:lang w:val=\"en-US\" w:bidi=\"ur-PK\"/>" +
            "</w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after=\"160\" w:line=\"276\" w:lineRule=\"auto\"/></w:pPr></w:pPrDefault></w:docDefaults>" +
            "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/><w:qFormat/></w:style>" +
            "<w:style w:type=\"paragraph\" w:styleId=\"Heading1\"><w:name w:val=\"heading 1\"/><w:basedOn w:val=\"Normal\"/><w:next w:val=\"Normal\"/><w:qFormat/>" +
            "<w:pPr><w:keepNext/><w:spacing w:before=\"360\" w:after=\"120\"/><w:outlineLvl w:val=\"0\"/></w:pPr>" +
            "<w:rPr><w:b/><w:bCs/><w:sz w:val=\"36\"/><w:szCs w:val=\"36\"/></w:rPr></w:style>" +
            "<w:style w:type=\"paragraph\" w:styleId=\"Heading2\"><w:name w:val=\"heading 2\"/><w:basedOn w:val=\"Normal\"/><w:next w:val=\"Normal\"/><w:qFormat/>" +
            "<w:pPr><w:keepNext/><w:spacing w:before=\"240\" w:after=\"80\"/><w:outlineLvl w:val=\"1\"/></w:pPr>" +
            "<w:rPr><w:b/><w:bCs/><w:sz w:val=\"28\"/><w:szCs w:val=\"28\"/></w:rPr></w:style>" +
            "</w:styles>"
}
