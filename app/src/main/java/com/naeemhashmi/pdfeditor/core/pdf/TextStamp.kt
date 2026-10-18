package com.naeemhashmi.pdfeditor.core.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import com.naeemhashmi.pdfeditor.core.text.isRightToLeft
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.util.Matrix
import java.util.Locale
import kotlin.math.ceil

/**
 * Text drawn by Android's own text engine into a transparent image, then placed on PDF pages.
 * Used for Urdu and other scripts that PdfBox cannot shape: Android joins Nastaliq letters
 * correctly and picks the system Urdu font.
 */
class TextStamp private constructor(private val bitmap: Bitmap, val widthPt: Float, val heightPt: Float) {

    /** Draws with the bottom-left corner at ([x], [y]) in upright page coordinates. */
    fun draw(doc: PDDocument, page: PDPage, x: Float, y: Float, opacity: Float, angle: Double) =
        drawCentered(doc, page, x + widthPt / 2, y + heightPt / 2, widthPt, heightPt, opacity, angle)

    fun drawCentered(doc: PDDocument, page: PDPage, cx: Float, cy: Float, w: Float, h: Float, opacity: Float, angle: Double) {
        val image = LosslessFactory.createFromImage(doc, bitmap)
        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            cs.transform(PdfEngine.uprightMatrix(page))
            if (opacity < 1f) {
                cs.setGraphicsStateParameters(PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = opacity })
            }
            val m = Matrix.getRotateInstance(angle, cx, cy)
            m.translate(-w / 2, -h / 2)
            m.scale(w, h)
            cs.drawImage(image, m)
        }
    }

    companion object {
        private const val PX_PER_PT = 4f

        fun render(text: String, sizePt: Float, color: Int, bold: Boolean): TextStamp {
            val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
                textSize = sizePt * PX_PER_PT
                this.color = color
                typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
                // Urdu locale selects the Nastaliq system font.
                if (text.isRightToLeft()) textLocale = Locale.forLanguageTag("ur-PK")
            }
            val width = ceil(Layout.getDesiredWidth(text, paint)).toInt().coerceAtLeast(1)
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(true)
                .build()
            val bitmap = createBitmap(width, layout.height.coerceAtLeast(1))
            layout.draw(Canvas(bitmap))
            return TextStamp(bitmap, width / PX_PER_PT, layout.height / PX_PER_PT)
        }

        fun urduDigits(n: Int): String = n.toString().map { if (it.isDigit()) '۰' + (it - '0') else it }.joinToString("")
    }
}
