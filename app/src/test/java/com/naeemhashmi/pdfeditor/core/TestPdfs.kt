package com.naeemhashmi.pdfeditor.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File

/** Builds small PDFs for tests: page N says "Page N" (optionally with a prefix). */
object TestPdfs {

    fun textPdf(file: File, pages: Int, prefix: String = "Page"): File {
        PDDocument().use { doc ->
            repeat(pages) { i ->
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 24f)
                    cs.newLineAtOffset(72f, 700f)
                    cs.showText("$prefix ${i + 1}")
                    cs.endText()
                }
            }
            doc.save(file)
        }
        return file
    }

    /** A document with a big title, a bold subheading and two body paragraphs. */
    fun structuredPdf(file: File): File {
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs ->
                fun line(font: PDType1Font, size: Float, y: Float, text: String) {
                    cs.beginText(); cs.setFont(font, size); cs.newLineAtOffset(72f, y); cs.showText(text); cs.endText()
                }
                line(PDType1Font.HELVETICA_BOLD, 28f, 760f, "Annual Report")
                line(PDType1Font.HELVETICA, 11f, 720f, "This is the first paragraph of the body text and it is")
                line(PDType1Font.HELVETICA, 11f, 706f, "long enough to wrap onto a second line of the page.")
                line(PDType1Font.HELVETICA, 11f, 650f, "A second paragraph starts after a clear gap in spacing.")
                line(PDType1Font.HELVETICA, 11f, 636f, "It also has two lines so the grouping can be checked.")
            }
            doc.save(file)
        }
        return file
    }

    /** A one-page PDF holding a large, noisy photo-like image (compresses well as JPEG). */
    fun imagePdf(file: File, size: Int = 2400): File {
        val bitmap = noisyBitmap(size, size)
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            val image = LosslessFactory.createFromImage(doc, bitmap)
            PDPageContentStream(doc, page).use { it.drawImage(image, 0f, 0f, page.mediaBox.width, page.mediaBox.height) }
            doc.save(file)
        }
        bitmap.recycle()
        return file
    }

    fun noisyBitmap(w: Int, h: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint()
        val random = java.util.Random(42)
        repeat(4000) {
            paint.color = Color.rgb(random.nextInt(256), random.nextInt(256), random.nextInt(256))
            val x = random.nextInt(w).toFloat()
            val y = random.nextInt(h).toFloat()
            canvas.drawCircle(x, y, 8f + random.nextInt(40), paint)
        }
        return bitmap
    }

    fun pageTexts(file: File, password: String = ""): List<String> =
        PDDocument.load(file, password).use { doc ->
            (1..doc.numberOfPages).map { n ->
                PDFTextStripper().apply { startPage = n; endPage = n }.getText(doc).trim()
            }
        }
}
