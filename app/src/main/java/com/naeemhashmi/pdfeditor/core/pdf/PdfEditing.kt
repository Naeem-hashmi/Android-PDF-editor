package com.naeemhashmi.pdfeditor.core.pdf

import android.graphics.BitmapFactory
import com.naeemhashmi.pdfeditor.core.tasks.BoxDto
import com.naeemhashmi.pdfeditor.core.tasks.EditItem
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.cos.COSName
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File

/** Applies edits drawn in the editor (text, images, signatures, shapes, ink) onto the pages. */
object PdfEditor {

    private const val KAPPA = 0.5522848f

    suspend fun apply(input: File, output: File, items: List<EditItem>, progress: Progress = { _, _ -> }) {
        require(items.isNotEmpty()) { "Add something to the page first" }
        PdfEngine.load(input).use { doc ->
            val byPage = items.groupBy { it.page }
            var done = 0
            for ((pageIndex, pageItems) in byPage) {
                currentCoroutineContext().ensureActive()
                val page = doc.getPage(pageIndex)
                for (item in pageItems) draw(doc, page, item)
                progress(++done, byPage.size)
            }
            doc.save(output)
        }
    }

    private fun draw(doc: PDDocument, page: PDPage, item: EditItem) {
        val (vw, vh) = PdfEngine.visualSize(page)
        when (item) {
            is EditItem.Text -> {
                val x = item.x * vw
                val top = vh - item.y * vh
                if (PdfEngine.isStandardFontText(item.text)) {
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                        cs.transform(PdfEngine.uprightMatrix(page))
                        setFill(cs, item.color)
                        cs.beginText()
                        cs.setFont(if (item.bold) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA, item.sizePt)
                        item.text.lines().forEachIndexed { i, line ->
                            if (i == 0) cs.newLineAtOffset(x, top - item.sizePt * 0.85f) else cs.newLineAtOffset(0f, -item.sizePt * 1.2f)
                            cs.showText(line)
                        }
                        cs.endText()
                    }
                } else {
                    val stamp = TextStamp.render(item.text, item.sizePt, item.color.toInt(), item.bold)
                    stamp.draw(doc, page, x, top - stamp.heightPt, 1f, 0.0)
                }
            }
            is EditItem.Image -> {
                val bitmap = BitmapFactory.decodeFile(item.path) ?: return
                val image = if (bitmap.hasAlpha()) LosslessFactory.createFromImage(doc, bitmap) else JPEGFactory.createFromImage(doc, bitmap, 0.92f)
                bitmap.recycle()
                val r = rect(item.box, vw, vh)
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.transform(PdfEngine.uprightMatrix(page))
                    cs.drawImage(image, r[0], r[1], r[2], r[3])
                }
            }
            is EditItem.Shape -> PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                cs.transform(PdfEngine.uprightMatrix(page))
                val (x, y, w, h) = rect(item.box, vw, vh).toList()
                cs.setLineWidth(item.strokeWidthPt)
                setStroke(cs, item.strokeColor)
                item.fillColor?.let { setFill(cs, it) }
                when (item.kind) {
                    "line", "arrow" -> {
                        val x1 = item.box.left * vw
                        val y1 = vh - item.box.top * vh
                        val x2 = item.box.right * vw
                        val y2 = vh - item.box.bottom * vh
                        cs.moveTo(x1, y1)
                        cs.lineTo(x2, y2)
                        if (item.kind == "arrow") {
                            val angle = Math.atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                            val len = item.strokeWidthPt * 5 + 6
                            for (d in listOf(-0.45, 0.45)) {
                                cs.moveTo(x2, y2)
                                cs.lineTo((x2 - len * Math.cos(angle + d)).toFloat(), (y2 - len * Math.sin(angle + d)).toFloat())
                            }
                        }
                        cs.stroke()
                    }
                    "ellipse" -> {
                        ellipse(cs, x, y, w, h)
                        if (item.fillColor != null) cs.fillAndStroke() else cs.stroke()
                    }
                    else -> {
                        cs.addRect(x, y, w, h)
                        if (item.fillColor != null) cs.fillAndStroke() else cs.stroke()
                    }
                }
            }
            is EditItem.Ink -> {
                if (item.points.size < 4) return
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.transform(PdfEngine.uprightMatrix(page))
                    if (item.highlighter) {
                        cs.setGraphicsStateParameters(PDExtendedGraphicsState().apply { strokingAlphaConstant = 0.35f })
                    }
                    setStroke(cs, item.color)
                    cs.setLineWidth(item.widthPt)
                    cs.setLineCapStyle(1)
                    cs.setLineJoinStyle(1)
                    cs.moveTo(item.points[0] * vw, vh - item.points[1] * vh)
                    var i = 2
                    while (i + 1 < item.points.size) {
                        cs.lineTo(item.points[i] * vw, vh - item.points[i + 1] * vh)
                        i += 2
                    }
                    cs.stroke()
                }
            }
        }
    }

    /** [x, y, width, height] in upright points (origin bottom-left) for a top-left fraction box. */
    private fun rect(b: BoxDto, vw: Float, vh: Float): FloatArray {
        val left = minOf(b.left, b.right) * vw
        val right = maxOf(b.left, b.right) * vw
        val top = minOf(b.top, b.bottom)
        val bottom = maxOf(b.top, b.bottom)
        return floatArrayOf(left, vh - bottom * vh, right - left, (bottom - top) * vh)
    }

    private fun ellipse(cs: PDPageContentStream, x: Float, y: Float, w: Float, h: Float) {
        val rx = w / 2; val ry = h / 2; val cx = x + rx; val cy = y + ry
        val ox = rx * KAPPA; val oy = ry * KAPPA
        cs.moveTo(cx - rx, cy)
        cs.curveTo(cx - rx, cy + oy, cx - ox, cy + ry, cx, cy + ry)
        cs.curveTo(cx + ox, cy + ry, cx + rx, cy + oy, cx + rx, cy)
        cs.curveTo(cx + rx, cy - oy, cx + ox, cy - ry, cx, cy - ry)
        cs.curveTo(cx - ox, cy - ry, cx - rx, cy - oy, cx - rx, cy)
        cs.closePath()
    }

    private fun rgb(color: Long) = Triple(((color shr 16) and 0xFF) / 255f, ((color shr 8) and 0xFF) / 255f, (color and 0xFF) / 255f)
    private fun setStroke(cs: PDPageContentStream, color: Long) = rgb(color).let { cs.setStrokingColor(it.first, it.second, it.third) }
    private fun setFill(cs: PDPageContentStream, color: Long) = rgb(color).let { cs.setNonStrokingColor(it.first, it.second, it.third) }
}

enum class FieldType { TEXT, CHECKBOX, RADIO, CHOICE }

data class FormField(val name: String, val label: String, val type: FieldType, val value: String, val options: List<String>, val multiline: Boolean)

/** Reads and fills AcroForm fields. The form UI is a plain, accessible list of these fields. */
object PdfForms {

    fun read(file: File): List<FormField> = PdfEngine.load(file).use { doc ->
        val form = doc.documentCatalog.acroForm ?: return emptyList()
        form.fieldTree.mapNotNull { field ->
            val label = field.alternateFieldName?.takeIf { it.isNotBlank() } ?: field.partialName ?: field.fullyQualifiedName
            when (field) {
                is PDTextField -> FormField(field.fullyQualifiedName, label, FieldType.TEXT, field.value.orEmpty(), emptyList(), field.isMultiline)
                is PDCheckBox -> FormField(field.fullyQualifiedName, label, FieldType.CHECKBOX, if (field.isChecked) "true" else "false", emptyList(), false)
                is PDRadioButton -> FormField(field.fullyQualifiedName, label, FieldType.RADIO, field.value.orEmpty(), field.exportValues.orEmpty().ifEmpty { field.onValues.toList() }, false)
                is PDChoice -> FormField(field.fullyQualifiedName, label, FieldType.CHOICE, field.value.firstOrNull().orEmpty(), field.optionsDisplayValues.orEmpty(), false)
                else -> null
            }
        }
    }

    suspend fun fill(input: File, output: File, values: Map<String, String>, flatten: Boolean) {
        PdfEngine.load(input).use { doc ->
            val form = doc.documentCatalog.acroForm ?: throw IllegalArgumentException("This PDF has no fillable form fields")
            var needAppearances = false
            for ((name, value) in values) {
                currentCoroutineContext().ensureActive()
                val field = form.getField(name) ?: continue
                try {
                    when (field) {
                        is PDCheckBox -> if (value == "true") field.check() else field.unCheck()
                        is PDRadioButton -> if (value.isNotEmpty()) field.setValue(value)
                        is PDChoice -> field.setValue(value)
                        is PDTextField -> field.setValue(value)
                        else -> Unit
                    }
                } catch (e: Exception) {
                    // Missing fonts for the appearance (common with Urdu text): store the value and
                    // let the PDF viewer draw it.
                    field.cosObject.setString(COSName.V, value)
                    needAppearances = true
                }
            }
            if (needAppearances) form.needAppearances = true
            if (flatten && !needAppearances) runCatching { form.flatten() }
            doc.save(output)
        }
    }
}
