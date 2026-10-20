package com.naeemhashmi.pdfeditor.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.core.image.ImageFilter
import com.naeemhashmi.pdfeditor.core.pdf.ImageInput
import com.naeemhashmi.pdfeditor.core.pdf.ImagesToPdfOptions
import com.naeemhashmi.pdfeditor.core.pdf.PageSize
import com.naeemhashmi.pdfeditor.core.pdf.PdfEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * How big scans behave: 30 full-size phone photos (2250 × 3000) into one PDF, with and without a
 * clean-up filter. Writes time per page, file size and peak memory to build/large-batch.txt.
 */
@RunWith(RobolectricTestRunner::class)
class LargeBatchTest {

    @Test fun thirtyFullSizePhotosBecomeOnePdf() = runBlocking {
        val dir = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "batch").apply { mkdirs() }
        val photos = (0 until 30).map { i ->
            File(dir, "p$i.jpg").also { f ->
                val bmp = Bitmap.createBitmap(2250, 3000, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                c.drawColor(Color.rgb(205, 196, 180))
                val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 30, 30); textSize = 44f }
                for (row in 0 until 55) c.drawText("Page ${i + 1}, line ${row + 1}: course code, roll number and the notes for this week", 140f, 200f + row * 50f, ink)
                f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                bmp.recycle()
            }
        }
        val report = StringBuilder("30 photos of 2250 x 3000 px, ${photos.sumOf { it.length() } / 1024 / 1024} MB of JPEG\n")
        for (filter in listOf(ImageFilter.ORIGINAL, ImageFilter.WHITEN, ImageFilter.BLACK_WHITE)) {
            val out = File(dir, "out_${filter.name}.pdf")
            var peak = 0L
            val rt = Runtime.getRuntime()
            System.gc()
            val start = System.nanoTime()
            PdfEngine.imagesToPdf(photos.map { ImageInput(it, filter = filter) }, out, ImagesToPdfOptions(pageSize = PageSize.FIT), progress = { _, _ ->
                peak = maxOf(peak, rt.totalMemory() - rt.freeMemory())
            })
            val ms = (System.nanoTime() - start) / 1_000_000
            assertEquals(30, PdfEngine.inspect(out).pageCount)
            report.append("${filter.name}: ${ms / 30} ms per page, PDF ${out.length() / 1024 / 1024} MB (${out.length() / 30 / 1024} KB per page), peak heap ${peak / 1024 / 1024} MB\n")
        }
        File(System.getProperty("user.dir"), "build/large-batch.txt").writeText(report.toString())
    }
}
