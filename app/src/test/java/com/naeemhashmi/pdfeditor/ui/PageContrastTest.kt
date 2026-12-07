package com.naeemhashmi.pdfeditor.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import com.naeemhashmi.pdfeditor.ui.common.pageInversionMatrix
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PageContrastTest {
    @Test fun rasterInversionMakesWhiteBlackAndBlackWhiteWithoutChangingSource() {
        val source = Bitmap.createBitmap(2, 1, Bitmap.Config.ARGB_8888)
        source.setPixel(0, 0, Color.WHITE)
        source.setPixel(1, 0, Color.BLACK)
        val target = Bitmap.createBitmap(2, 1, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(pageInversionMatrix())) }
        Canvas(target).drawBitmap(source, 0f, 0f, paint)
        assertEquals(Color.BLACK, target.getPixel(0, 0))
        assertEquals(Color.WHITE, target.getPixel(1, 0))
        assertEquals(Color.WHITE, source.getPixel(0, 0))
        source.recycle()
        target.recycle()
    }
}
