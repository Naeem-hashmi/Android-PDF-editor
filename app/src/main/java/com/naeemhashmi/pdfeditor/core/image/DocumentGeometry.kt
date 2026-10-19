package com.naeemhashmi.pdfeditor.core.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * A page outline inside a photo: four corners as fractions (0..1) of the upright photo, in the
 * order top-left, top-right, bottom-right, bottom-left. Stored as 8 floats so it serializes simply.
 */
object Corners {
    val FULL: List<Float> = listOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)

    fun isFull(c: List<Float>?): Boolean = c == null || c.zip(FULL).all { (a, b) -> abs(a - b) < 0.002f }

    fun valid(c: List<Float>?): Boolean = c != null && c.size == 8 && c.all { it in -0.01f..1.01f }
}

/** Finds the sheet of paper in a photo: the largest bright, low-colour area with four corners. */
object DocumentDetector {

    fun detect(photo: Bitmap): List<Float>? {
        val side = 320
        val s = side.toFloat() / max(photo.width, photo.height)
        val small = if (s < 1f) photo.scale((photo.width * s).roundToInt().coerceAtLeast(8), (photo.height * s).roundToInt().coerceAtLeast(8)) else photo
        val w = small.width
        val h = small.height
        val px = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
        if (small !== photo) small.recycle()

        // Paper is bright and nearly colourless; desks, cloth and hands are darker or more colourful.
        val score = IntArray(px.size) { i ->
            val c = px[i]
            val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
            val sat = maxOf(r, g, b) - minOf(r, g, b)
            ((r * 299 + g * 587 + b * 114) / 1000 - sat / 2).coerceIn(0, 255)
        }
        val hist = IntArray(256).also { h2 -> score.forEach { h2[it]++ } }
        val t = ImageFilters.otsu(hist, score.size)
        var mask = BooleanArray(px.size) { score[it] > t }
        mask = close(open(mask, w, h), w, h)

        val comp = largestComponent(mask, w, h) ?: return null
        val area = comp.size.toFloat() / px.size
        if (area < 0.15f || area > 0.97f) return null

        var tl = comp[0]; var tr = comp[0]; var br = comp[0]; var bl = comp[0]
        for (i in comp) {
            val x = i % w; val y = i / w
            if (x + y < tl % w + tl / w) tl = i
            if (x + y > br % w + br / w) br = i
            if (x - y > tr % w - tr / w) tr = i
            if (x - y < bl % w - bl / w) bl = i
        }
        val pts = listOf(tl, tr, br, bl).flatMap { listOf((it % w + 0.5f) / w, (it / w + 0.5f) / h) }
        // The shape must really be a quadrilateral: its area should match the region's area.
        val quadArea = polygonArea(pts) // in fractions of the photo
        if (quadArea < area * 0.85f || quadArea > area * 1.2f) return null
        return pts.map { it.coerceIn(0f, 1f) }
    }

    fun polygonArea(c: List<Float>): Float {
        var a = 0f
        for (k in 0 until 4) {
            val x1 = c[k * 2]; val y1 = c[k * 2 + 1]
            val x2 = c[(k + 1) % 4 * 2]; val y2 = c[(k + 1) % 4 * 2 + 1]
            a += x1 * y2 - x2 * y1
        }
        return abs(a) / 2f
    }

    private fun largestComponent(mask: BooleanArray, w: Int, h: Int): IntArray? {
        val seen = BooleanArray(mask.size)
        val queue = IntArray(mask.size)
        var best: IntArray? = null
        for (start in mask.indices) {
            if (!mask[start] || seen[start]) continue
            var head = 0; var tail = 0
            queue[tail++] = start; seen[start] = true
            while (head < tail) {
                val i = queue[head++]
                val x = i % w; val y = i / w
                if (x > 0 && mask[i - 1] && !seen[i - 1]) { seen[i - 1] = true; queue[tail++] = i - 1 }
                if (x < w - 1 && mask[i + 1] && !seen[i + 1]) { seen[i + 1] = true; queue[tail++] = i + 1 }
                if (y > 0 && mask[i - w] && !seen[i - w]) { seen[i - w] = true; queue[tail++] = i - w }
                if (y < h - 1 && mask[i + w] && !seen[i + w]) { seen[i + w] = true; queue[tail++] = i + w }
            }
            if (tail > (best?.size ?: 0)) best = queue.copyOf(tail)
        }
        return best
    }

    private fun erode(m: BooleanArray, w: Int, h: Int, r: Int) = BooleanArray(m.size) { i ->
        val x = i % w; val y = i / w
        var all = true
        for (dy in -r..r) for (dx in -r..r) {
            val nx = (x + dx).coerceIn(0, w - 1); val ny = (y + dy).coerceIn(0, h - 1)
            if (!m[ny * w + nx]) { all = false }
        }
        all
    }

    private fun dilate(m: BooleanArray, w: Int, h: Int, r: Int) = BooleanArray(m.size) { i ->
        val x = i % w; val y = i / w
        var any = false
        for (dy in -r..r) for (dx in -r..r) {
            val nx = (x + dx).coerceIn(0, w - 1); val ny = (y + dy).coerceIn(0, h - 1)
            if (m[ny * w + nx]) { any = true }
        }
        any
    }

    /** Removes text and specks bridging the page to the background. */
    private fun open(m: BooleanArray, w: Int, h: Int) = dilate(erode(m, w, h, 2), w, h, 2)

    /** Fills dark text inside the page. */
    private fun close(m: BooleanArray, w: Int, h: Int) = erode(dilate(m, w, h, 3), w, h, 3)
}

/** Flattens the page inside [corners] into a straight rectangle (perspective correction). */
object Perspective {

    fun warp(src: Bitmap, corners: List<Float>): Bitmap {
        if (!Corners.valid(corners) || Corners.isFull(corners)) return src
        val p = FloatArray(8) { i -> corners[i] * if (i % 2 == 0) src.width else src.height }
        fun d(a: Int, b: Int) = hypot(p[a * 2] - p[b * 2], p[a * 2 + 1] - p[b * 2 + 1])
        val outW = max(d(0, 1), d(3, 2)).roundToInt().coerceIn(16, 8000)
        val outH = max(d(0, 3), d(1, 2)).roundToInt().coerceIn(16, 8000)
        val dst = floatArrayOf(0f, 0f, outW.toFloat(), 0f, outW.toFloat(), outH.toFloat(), 0f, outH.toFloat())
        val matrix = Matrix()
        if (!matrix.setPolyToPoly(p, 0, dst, 0, 4)) return src
        val out = createBitmap(outW, outH)
        Canvas(out).apply {
            drawColor(Color.WHITE)
            drawBitmap(src, matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        }
        return out
    }
}
