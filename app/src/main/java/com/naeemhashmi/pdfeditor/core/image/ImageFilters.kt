package com.naeemhashmi.pdfeditor.core.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class ImageFilter(val label: String, val description: String) {
    ORIGINAL("Original", "No changes"),
    ENHANCE("Auto enhance", "Brighter, sharper contrast, colors kept"),
    WHITEN("Clean paper", "Removes shadows, wrinkles and grey paper, keeps color ink"),
    GRAYSCALE("Grayscale", "Clean paper in shades of grey"),
    BLACK_WHITE("Black & white", "Pure black text on white, smallest files"),
}

/**
 * Document-photo filters, all computed on the device. "Clean paper" estimates the paper's
 * brightness at every point (a heavily blurred image with the ink removed) and divides it out,
 * which flattens shadows, folds and wrinkles to plain white.
 */
object ImageFilters {

    fun apply(source: Bitmap, filter: ImageFilter): Bitmap = when (filter) {
        ImageFilter.ORIGINAL -> source
        ImageFilter.ENHANCE -> enhance(source)
        ImageFilter.WHITEN -> whiten(source, gray = false)
        ImageFilter.GRAYSCALE -> whiten(source, gray = true)
        ImageFilter.BLACK_WHITE -> blackAndWhite(source)
    }

    /** OCR input: a straightened greyscale page, with the paper cleaned up when [cleanPaper]. */
    fun prepareForOcr(source: Bitmap, cleanPaper: Boolean = true): Bitmap {
        val clean = if (cleanPaper) whiten(source, gray = true) else grayscale(source)
        val angle = Deskew.estimateAngle(clean)
        if (abs(angle) < 0.3f) return clean
        val straight = Deskew.rotate(clean, -angle)
        if (straight !== clean) clean.recycle()
        return straight
    }

    private fun pixels(bitmap: Bitmap): IntArray {
        val px = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(px, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return px
    }

    private fun toBitmap(px: IntArray, w: Int, h: Int): Bitmap =
        createBitmap(w, h).apply { setPixels(px, 0, w, 0, 0, w, h) }

    private fun luma(c: Int): Int = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000

    private fun grayscale(source: Bitmap): Bitmap {
        val px = pixels(source)
        for (i in px.indices) { val y = luma(px[i]); px[i] = Color.rgb(y, y, y) }
        return toBitmap(px, source.width, source.height)
    }

    private fun enhance(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val px = pixels(source)
        val hist = IntArray(256)
        for (c in px) hist[luma(c)]++
        val lo = percentile(hist, px.size, 0.01)
        val hi = percentile(hist, px.size, 0.99).coerceAtLeast(lo + 32)
        val lut = IntArray(256) { ((it - lo) * 255f / (hi - lo)).roundToInt().coerceIn(0, 255) }
        for (i in px.indices) {
            val c = px[i]
            var r = lut[Color.red(c)]
            var g = lut[Color.green(c)]
            var b = lut[Color.blue(c)]
            // Gentle saturation boost.
            val y = (r * 299 + g * 587 + b * 114) / 1000
            r = (y + (r - y) * 1.15f).roundToInt().coerceIn(0, 255)
            g = (y + (g - y) * 1.15f).roundToInt().coerceIn(0, 255)
            b = (y + (b - y) * 1.15f).roundToInt().coerceIn(0, 255)
            px[i] = Color.rgb(r, g, b)
        }
        return toBitmap(px, w, h)
    }

    /** The paper brightness under every pixel, per channel. */
    private fun paperBackground(source: Bitmap): IntArray {
        val w = source.width
        val h = source.height
        val sw = (w / 24).coerceIn(16, 160)
        val sh = (h * sw / w).coerceAtLeast(16)
        val small = source.scale(sw, sh)
        var sp = pixels(small)
        if (small !== source) small.recycle()
        // Max filter removes dark ink, leaving paper; box blur smooths it.
        repeat(3) { sp = maxFilter(sp, sw, sh, 2) }
        repeat(2) { sp = boxBlur(sp, sw, sh, 2) }
        val bgSmall = toBitmap(sp, sw, sh)
        val bg = bgSmall.scale(w, h)
        bgSmall.recycle()
        val out = pixels(bg)
        bg.recycle()
        return out
    }

    private fun whiten(source: Bitmap, gray: Boolean): Bitmap {
        val w = source.width
        val h = source.height
        val px = pixels(source)
        val bg = paperBackground(source)
        // Paper maps to 255; anything within ~10% of paper becomes pure white.
        val curve = IntArray(256) { v -> if (v >= 232) 255 else ((v - 24) * 255f / 208f).roundToInt().coerceIn(0, 255) }
        for (i in px.indices) {
            val c = px[i]
            val b = bg[i]
            val r = curve[(Color.red(c) * 255 / Color.red(b).coerceAtLeast(48)).coerceAtMost(255)]
            val g = curve[(Color.green(c) * 255 / Color.green(b).coerceAtLeast(48)).coerceAtMost(255)]
            val bl = curve[(Color.blue(c) * 255 / Color.blue(b).coerceAtLeast(48)).coerceAtMost(255)]
            px[i] = if (gray) {
                val y = (r * 299 + g * 587 + bl * 114) / 1000
                Color.rgb(y, y, y)
            } else Color.rgb(r, g, bl)
        }
        return toBitmap(px, w, h)
    }

    private fun blackAndWhite(source: Bitmap): Bitmap {
        val clean = whiten(source, gray = true)
        val px = pixels(clean)
        val hist = IntArray(256)
        for (c in px) hist[Color.red(c)]++
        // Otsu threshold, nudged towards white so thin strokes survive.
        val threshold = (otsu(hist, px.size) + 12).coerceIn(96, 230)
        for (i in px.indices) px[i] = if (Color.red(px[i]) < threshold) Color.BLACK else Color.WHITE
        val out = toBitmap(px, clean.width, clean.height)
        clean.recycle()
        return out
    }

    private fun percentile(hist: IntArray, total: Int, p: Double): Int {
        val target = (total * p).toLong()
        var sum = 0L
        for (i in 0..255) {
            sum += hist[i]
            if (sum >= target) return i
        }
        return 255
    }

    internal fun otsu(hist: IntArray, total: Int): Int {
        var sumAll = 0.0
        for (i in 0..255) sumAll += i.toDouble() * hist[i]
        var sumB = 0.0
        var wB = 0
        var best = 0.0
        var threshold = 128
        for (t in 0..255) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += t.toDouble() * hist[t]
            val mB = sumB / wB
            val mF = (sumAll - sumB) / wF
            val between = wB.toDouble() * wF * (mB - mF) * (mB - mF)
            if (between > best) { best = between; threshold = t }
        }
        return threshold
    }

    private fun maxFilter(px: IntArray, w: Int, h: Int, r: Int): IntArray {
        val out = IntArray(px.size)
        for (y in 0 until h) for (x in 0 until w) {
            var mr = 0; var mg = 0; var mb = 0
            for (dy in -r..r) {
                val yy = (y + dy).coerceIn(0, h - 1)
                for (dx in -r..r) {
                    val c = px[yy * w + (x + dx).coerceIn(0, w - 1)]
                    if (Color.red(c) > mr) mr = Color.red(c)
                    if (Color.green(c) > mg) mg = Color.green(c)
                    if (Color.blue(c) > mb) mb = Color.blue(c)
                }
            }
            out[y * w + x] = Color.rgb(mr, mg, mb)
        }
        return out
    }

    private fun boxBlur(px: IntArray, w: Int, h: Int, r: Int): IntArray {
        val out = IntArray(px.size)
        for (y in 0 until h) for (x in 0 until w) {
            var sr = 0; var sg = 0; var sb = 0; var n = 0
            for (dy in -r..r) {
                val yy = (y + dy).coerceIn(0, h - 1)
                for (dx in -r..r) {
                    val c = px[yy * w + (x + dx).coerceIn(0, w - 1)]
                    sr += Color.red(c); sg += Color.green(c); sb += Color.blue(c); n++
                }
            }
            out[y * w + x] = Color.rgb(sr / n, sg / n, sb / n)
        }
        return out
    }
}

/** Finds and corrects small rotations of scanned text (up to ±8°). */
object Deskew {

    fun estimateAngle(page: Bitmap): Float {
        val targetW = 900
        val small = if (page.width > targetW) page.scale(targetW, page.height * targetW / page.width) else page
        val w = small.width
        val h = small.height
        val px = IntArray(w * h)
        small.getPixels(px, 0, w, 0, 0, w, h)
        if (small !== page) small.recycle()

        // Dark pixels only. Every row is sampled (skipping rows aliases at exactly 0°); columns are thinned for speed.
        val xs = ArrayList<Int>()
        val ys = ArrayList<Int>()
        for (y in 0 until h) for (x in 0 until w step 3) {
            if (Color.red(px[y * w + x]) < 128) { xs += x; ys += y }
        }
        if (xs.size < 200) return 0f

        var bestAngle = 0f
        var bestScore = -1.0
        var angle = -8f
        while (angle <= 8f) {
            val score = profileScore(xs, ys, h, angle)
            if (score > bestScore) { bestScore = score; bestAngle = angle }
            angle += 0.25f
        }
        return bestAngle
    }

    /** At the right angle text lines fall into few rows, so the row histogram has the highest variance. */
    private fun profileScore(xs: List<Int>, ys: List<Int>, h: Int, angleDeg: Float): Double {
        val t = Math.toRadians(angleDeg.toDouble())
        val s = sin(t)
        val c = cos(t)
        val bins = IntArray(h * 2)
        for (i in xs.indices) {
            val yy = (ys[i] * c - xs[i] * s).toInt() + h / 2
            if (yy in bins.indices) bins[yy]++
        }
        var score = 0.0
        for (b in bins) score += b.toDouble() * b
        return score
    }

    fun rotate(bitmap: Bitmap, degrees: Float): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees, bitmap.width / 2f, bitmap.height / 2f) }
        val out = createBitmap(bitmap.width, bitmap.height)
        Canvas(out).apply {
            drawColor(Color.WHITE)
            drawBitmap(bitmap, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return out
    }
}
