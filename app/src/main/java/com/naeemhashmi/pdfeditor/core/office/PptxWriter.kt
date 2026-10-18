package com.naeemhashmi.pdfeditor.core.office

import java.io.File

/** A text box on a slide; position and size in PDF points from the page's top-left corner. */
data class SlideText(
    val text: String, val x: Float, val y: Float, val width: Float, val height: Float,
    val fontSizePt: Float, val bold: Boolean, val rtl: Boolean,
    /** White background so the box hides the scanned words underneath. */
    val whiteFill: Boolean,
)

/** One slide: a page image, the page size in PDF points, and optional editable text boxes. */
data class SlideContent(val background: File, val widthPt: Float, val heightPt: Float, val texts: List<SlideText> = emptyList())

/**
 * Writes a PowerPoint deck (.pptx) with one slide per PDF page: the page image (centred and
 * scaled to fit) plus any editable text boxes. Slide size follows the first page. Written by
 * hand as Office Open XML; no Office library needed.
 */
object PptxWriter {

    private const val EMU_PER_POINT = 12_700L
    private const val P = "http://schemas.openxmlformats.org/presentationml/2006/main"
    private const val A = "http://schemas.openxmlformats.org/drawingml/2006/main"
    private const val R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

    fun write(slides: List<SlideContent>, output: File) {
        require(slides.isNotEmpty()) { "Nothing to put on slides" }
        val first = slides.first()
        val cx = (first.widthPt * EMU_PER_POINT).toLong().coerceIn(914_400L, 51_206_400L)
        val cy = (first.heightPt * EMU_PER_POINT).toLong().coerceIn(914_400L, 51_206_400L)

        OoxmlPackage(output).use { pkg ->
            pkg.xml("[Content_Types].xml", contentTypes(slides.size))
            pkg.xml(
                "_rels/.rels",
                rels("<Relationship Id=\"rId1\" Type=\"$REL/officeDocument\" Target=\"ppt/presentation.xml\"/>"),
            )
            pkg.xml("ppt/presentation.xml", presentation(slides.size, cx, cy))
            pkg.xml(
                "ppt/_rels/presentation.xml.rels",
                rels(
                    "<Relationship Id=\"rId1\" Type=\"$REL/slideMaster\" Target=\"slideMasters/slideMaster1.xml\"/>" +
                        "<Relationship Id=\"rId2\" Type=\"$REL/theme\" Target=\"theme/theme1.xml\"/>" +
                        slides.indices.joinToString("") { i ->
                            "<Relationship Id=\"rId${i + 3}\" Type=\"$REL/slide\" Target=\"slides/slide${i + 1}.xml\"/>"
                        },
                ),
            )
            pkg.xml("ppt/slideMasters/slideMaster1.xml", SLIDE_MASTER)
            pkg.xml(
                "ppt/slideMasters/_rels/slideMaster1.xml.rels",
                rels(
                    "<Relationship Id=\"rId1\" Type=\"$REL/slideLayout\" Target=\"../slideLayouts/slideLayout1.xml\"/>" +
                        "<Relationship Id=\"rId2\" Type=\"$REL/theme\" Target=\"../theme/theme1.xml\"/>",
                ),
            )
            pkg.xml("ppt/slideLayouts/slideLayout1.xml", SLIDE_LAYOUT)
            pkg.xml(
                "ppt/slideLayouts/_rels/slideLayout1.xml.rels",
                rels("<Relationship Id=\"rId1\" Type=\"$REL/slideMaster\" Target=\"../slideMasters/slideMaster1.xml\"/>"),
            )
            pkg.xml("ppt/theme/theme1.xml", THEME)

            slides.forEachIndexed { i, slide ->
                val n = i + 1
                pkg.binary("ppt/media/image$n.jpeg", slide.background)
                pkg.xml("ppt/slides/slide$n.xml", slideXml(n, slide, cx, cy))
                pkg.xml(
                    "ppt/slides/_rels/slide$n.xml.rels",
                    rels(
                        "<Relationship Id=\"rId1\" Type=\"$REL/slideLayout\" Target=\"../slideLayouts/slideLayout1.xml\"/>" +
                            "<Relationship Id=\"rId2\" Type=\"$REL/image\" Target=\"../media/image$n.jpeg\"/>",
                    ),
                )
            }
        }
    }

    private fun slideXml(n: Int, slide: SlideContent, cx: Long, cy: Long): String {
        // Fit the page inside the slide, preserving its aspect ratio.
        val scale = minOf(cx / slide.widthPt.toDouble(), cy / slide.heightPt.toDouble())
        val w = (slide.widthPt * scale).toLong()
        val h = (slide.heightPt * scale).toLong()
        val x = (cx - w) / 2
        val y = (cy - h) / 2
        return "<p:sld xmlns:a=\"$A\" xmlns:r=\"$R\" xmlns:p=\"$P\"><p:cSld><p:spTree>" +
            "<p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>" +
            "<p:grpSpPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\" cy=\"0\"/><a:chOff x=\"0\" y=\"0\"/><a:chExt cx=\"0\" cy=\"0\"/></a:xfrm></p:grpSpPr>" +
            "<p:pic><p:nvPicPr><p:cNvPr id=\"2\" name=\"Page $n\" descr=\"Page $n of the original PDF\"/>" +
            "<p:cNvPicPr><a:picLocks noChangeAspect=\"1\"/></p:cNvPicPr><p:nvPr/></p:nvPicPr>" +
            "<p:blipFill><a:blip r:embed=\"rId2\"/><a:stretch><a:fillRect/></a:stretch></p:blipFill>" +
            "<p:spPr><a:xfrm><a:off x=\"$x\" y=\"$y\"/><a:ext cx=\"$w\" cy=\"$h\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></p:spPr>" +
            "</p:pic>" +
            slide.texts.mapIndexed { i, t -> textBox(i + 3, t, scale, x, y) }.joinToString("") +
            "</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>"
    }

    private fun textBox(id: Int, t: SlideText, scale: Double, offX: Long, offY: Long): String {
        val x = offX + (t.x * scale).toLong()
        val y = offY + (t.y * scale).toLong()
        val w = (t.width * scale).toLong().coerceAtLeast(12_700)
        val h = (t.height * scale).toLong().coerceAtLeast(12_700)
        // Font size scales with the slide too (scale is EMU per point; 12,700 EMU = 1 pt).
        val size = (t.fontSizePt * scale / EMU_PER_POINT * 100).toInt().coerceIn(100, 400_000)
        val fill = if (t.whiteFill) "<a:solidFill><a:srgbClr val=\"FFFFFF\"/></a:solidFill>" else "<a:noFill/>"
        val pPr = if (t.rtl) "<a:pPr algn=\"r\" rtl=\"1\"/>" else ""
        val lang = if (t.rtl) "ur-PK" else "en-US"
        return "<p:sp><p:nvSpPr><p:cNvPr id=\"$id\" name=\"Text $id\"/><p:cNvSpPr txBox=\"1\"/><p:nvPr/></p:nvSpPr>" +
            "<p:spPr><a:xfrm><a:off x=\"$x\" y=\"$y\"/><a:ext cx=\"$w\" cy=\"$h\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom>$fill</p:spPr>" +
            "<p:txBody><a:bodyPr wrap=\"none\" lIns=\"0\" tIns=\"0\" rIns=\"0\" bIns=\"0\" anchor=\"ctr\"><a:normAutofit/></a:bodyPr><a:lstStyle/>" +
            "<a:p>$pPr<a:r><a:rPr lang=\"$lang\" sz=\"$size\"${if (t.bold) " b=\"1\"" else ""} dirty=\"0\"/><a:t>${t.text.xmlEscape()}</a:t></a:r></a:p>" +
            "</p:txBody></p:sp>"
    }

    private fun presentation(count: Int, cx: Long, cy: Long): String =
        "<p:presentation xmlns:a=\"$A\" xmlns:r=\"$R\" xmlns:p=\"$P\" saveSubsetFonts=\"1\">" +
            "<p:sldMasterIdLst><p:sldMasterId id=\"2147483648\" r:id=\"rId1\"/></p:sldMasterIdLst>" +
            "<p:sldIdLst>" + (0 until count).joinToString("") { "<p:sldId id=\"${256 + it}\" r:id=\"rId${it + 3}\"/>" } + "</p:sldIdLst>" +
            "<p:sldSz cx=\"$cx\" cy=\"$cy\"/><p:notesSz cx=\"6858000\" cy=\"9144000\"/>" +
            "<p:defaultTextStyle><a:defPPr><a:defRPr lang=\"en-US\"/></a:defPPr></p:defaultTextStyle>" +
            "</p:presentation>"

    private fun contentTypes(count: Int): String =
        "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
            "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
            "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
            "<Default Extension=\"jpeg\" ContentType=\"image/jpeg\"/>" +
            "<Override PartName=\"/ppt/presentation.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml\"/>" +
            "<Override PartName=\"/ppt/slideMasters/slideMaster1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml\"/>" +
            "<Override PartName=\"/ppt/slideLayouts/slideLayout1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml\"/>" +
            "<Override PartName=\"/ppt/theme/theme1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.theme+xml\"/>" +
            (1..count).joinToString("") {
                "<Override PartName=\"/ppt/slides/slide$it.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slide+xml\"/>"
            } +
            "</Types>"

    private fun rels(body: String) =
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">$body</Relationships>"

    private const val EMPTY_TREE =
        "<p:spTree><p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>" +
            "<p:grpSpPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\" cy=\"0\"/><a:chOff x=\"0\" y=\"0\"/><a:chExt cx=\"0\" cy=\"0\"/></a:xfrm></p:grpSpPr></p:spTree>"

    private const val SLIDE_MASTER =
        "<p:sldMaster xmlns:a=\"$A\" xmlns:r=\"$R\" xmlns:p=\"$P\">" +
            "<p:cSld><p:bg><p:bgRef idx=\"1001\"><a:schemeClr val=\"bg1\"/></p:bgRef></p:bg>$EMPTY_TREE</p:cSld>" +
            "<p:clrMap bg1=\"lt1\" tx1=\"dk1\" bg2=\"lt2\" tx2=\"dk2\" accent1=\"accent1\" accent2=\"accent2\" accent3=\"accent3\" " +
            "accent4=\"accent4\" accent5=\"accent5\" accent6=\"accent6\" hlink=\"hlink\" folHlink=\"folHlink\"/>" +
            "<p:sldLayoutIdLst><p:sldLayoutId id=\"2147483649\" r:id=\"rId1\"/></p:sldLayoutIdLst>" +
            "<p:txStyles><p:titleStyle><a:lvl1pPr><a:defRPr sz=\"4400\"/></a:lvl1pPr></p:titleStyle>" +
            "<p:bodyStyle><a:lvl1pPr><a:defRPr sz=\"2800\"/></a:lvl1pPr></p:bodyStyle>" +
            "<p:otherStyle><a:lvl1pPr><a:defRPr sz=\"1800\"/></a:lvl1pPr></p:otherStyle></p:txStyles>" +
            "</p:sldMaster>"

    private const val SLIDE_LAYOUT =
        "<p:sldLayout xmlns:a=\"$A\" xmlns:r=\"$R\" xmlns:p=\"$P\" type=\"blank\" preserve=\"1\">" +
            "<p:cSld name=\"Blank\">$EMPTY_TREE</p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sldLayout>"

    private const val SOLID = "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>"
    private const val LINE = "<a:ln w=\"9525\">$SOLID</a:ln>"

    private const val THEME =
        "<a:theme xmlns:a=\"$A\" name=\"Office Theme\"><a:themeElements>" +
            "<a:clrScheme name=\"Office\">" +
            "<a:dk1><a:sysClr val=\"windowText\" lastClr=\"000000\"/></a:dk1><a:lt1><a:sysClr val=\"window\" lastClr=\"FFFFFF\"/></a:lt1>" +
            "<a:dk2><a:srgbClr val=\"44546A\"/></a:dk2><a:lt2><a:srgbClr val=\"E7E6E6\"/></a:lt2>" +
            "<a:accent1><a:srgbClr val=\"4472C4\"/></a:accent1><a:accent2><a:srgbClr val=\"ED7D31\"/></a:accent2>" +
            "<a:accent3><a:srgbClr val=\"A5A5A5\"/></a:accent3><a:accent4><a:srgbClr val=\"FFC000\"/></a:accent4>" +
            "<a:accent5><a:srgbClr val=\"5B9BD5\"/></a:accent5><a:accent6><a:srgbClr val=\"70AD47\"/></a:accent6>" +
            "<a:hlink><a:srgbClr val=\"0563C1\"/></a:hlink><a:folHlink><a:srgbClr val=\"954F72\"/></a:folHlink></a:clrScheme>" +
            "<a:fontScheme name=\"Office\"><a:majorFont><a:latin typeface=\"Calibri Light\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:majorFont>" +
            "<a:minorFont><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:minorFont></a:fontScheme>" +
            "<a:fmtScheme name=\"Office\">" +
            "<a:fillStyleLst>$SOLID$SOLID$SOLID</a:fillStyleLst>" +
            "<a:lnStyleLst>$LINE$LINE$LINE</a:lnStyleLst>" +
            "<a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst>" +
            "<a:bgFillStyleLst>$SOLID$SOLID$SOLID</a:bgFillStyleLst>" +
            "</a:fmtScheme></a:themeElements></a:theme>"
}
