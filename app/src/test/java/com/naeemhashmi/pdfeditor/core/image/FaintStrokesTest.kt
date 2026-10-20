package com.naeemhashmi.pdfeditor.core.image

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Random

@RunWith(RobolectricTestRunner::class)
class FaintStrokesTest {

    @Test fun fastMaxFilterMatchesNaive() {
        val rnd = Random(1)
        for ((w, h, r) in listOf(Triple(37, 23, 1), Triple(50, 61, 4), Triple(9, 40, 9))) {
            val src = FloatArray(w * h) { rnd.nextFloat() }
            val fast = PaperMap.maxFilter(src, w, h, r, round = false)
            for (y in 0 until h) for (x in 0 until w) {
                var m = 0f
                for (dy in -r..r) for (dx in -r..r) m = maxOf(m, src[(y + dy).coerceIn(0, h - 1) * w + (x + dx).coerceIn(0, w - 1)])
                assertEquals(m, fast[y * w + x], 0f)
            }
        }
    }

    /**
     * Paper with noise, faint pencil dashes (letter-sized pieces, as handwriting is never a long
     * straight line) and a light-blue ruled line of about the same lightness.
     */
    private fun page(): Bitmap {
        val w = 600; val h = 400
        val rnd = Random(2)
        val px = IntArray(w * h) { i ->
            val y = i / w; val x = i % w
            val (r, g, b) = when {
                y in 150..152 && (x / 15) % 2 == 0 -> Triple(204, 201, 194)  // faint pencil: the paper at 85%
                y in 250..252 -> Triple(200, 215, 232)  // light-blue ruled line, as light as the pencil
                else -> Triple(240, 236, 228)
            }
            val n = (rnd.nextGaussian() * 3).toInt()
            Color.rgb((r + n).coerceIn(0, 255), (g + n).coerceIn(0, 255), (b + n).coerceIn(0, 255))
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Mean darkness of row [y] between x = 90 and 510, only on the pencil dashes when [dashes]. */
    private fun rowDarkness(b: Bitmap, y: Int, dashes: Boolean = false): Float {
        var s = 0f; var k = 0
        for (x in 90 until 510) if (!dashes || (x / 15) % 2 == 0) { s += 1f - ImageFilters.luma(b.getPixel(x, y)) / 255f; k++ }
        return s / k
    }

    @Test fun faintPencilSurvivesEveryTextFilter() {
        val src = page()
        for (f in listOf(ImageFilter.WHITEN, ImageFilter.GRAYSCALE, ImageFilter.BOLD_TEXT, ImageFilter.BLACK_WHITE)) {
            val out = ImageFilters.apply(src, f)
            assertTrue("$f keeps the faint pencil line", rowDarkness(out, 151, dashes = true) > 0.3f)
            assertTrue("$f keeps the paper clean", rowDarkness(out, 50) < 0.02f)
        }
    }

    @Test fun ruledLinesAreNotTurnedBlack() {
        val out = ImageFilters.apply(page(), ImageFilter.BLACK_WHITE)
        assertTrue("ruled line stays light in black & white", rowDarkness(out, 251) < 0.3f)
    }
}
