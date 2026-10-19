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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class ImageFilter(val label: String, val description: String) {
    ORIGINAL("Original", "The photo exactly as taken"),
    ENHANCE("Auto enhance", "Brighter and clearer, keeps the look of the photo"),
    WHITEN("Clean color", "White paper, dark text, colors and pictures kept. No shadows"),
    GRAYSCALE("Clean grey", "White paper and dark text in shades of grey, pictures kept"),
    BLACK_WHITE("Black & white text", "Sharpest text for printing and the smallest files"),
}

/**
 * Document-photo filters, computed on the device. Measured with tools/filter-benchmark
 * (synthetic phone photos of printed pages): the clean filters bring Tesseract's character error
 * rate from 22% (previous filters) to 0%, with pure white paper and near-black ink.
 *
 * All clean filters start from [PaperMap]: the colour of the bare paper under every pixel. Dividing
 * by it removes shadows, uneven light and paper tint while keeping printed photos intact.
 */
object ImageFilters {

    fun apply(source: Bitmap, filter: ImageFilter): Bitmap = when (filter) {
        ImageFilter.ORIGINAL -> source
        ImageFilter.ENHANCE -> enhance(source)
        ImageFilter.WHITEN -> clean(source, gray = false)
        ImageFilter.GRAYSCALE -> clean(source, gray = true)
        ImageFilter.BLACK_WHITE -> blackAndWhite(source)
    }

    /**
     * The filter that should suit this photo best: black & white for plain text, clean grey when
     * there are grey pictures, clean color when the page has colored ink or pictures.
     */
    fun recommend(source: Bitmap): ImageFilter {
        val small = if (max(source.width, source.height) > 700) {
            val s = 700f / max(source.width, source.height)
            source.scale((source.width * s).roundToInt().coerceAtLeast(1), (source.height * s).roundToInt().coerceAtLeast(1))
        } else source
        val cleaned = clean(small, gray = false, sharpen = false)
        if (small !== source) small.recycle()
        val px = pixels(cleaned)
        cleaned.recycle()
        var colored = 0
        var midTones = 0
        for (c in px) {
            val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
            val hi = max(r, max(g, b)); val lo = min(r, min(g, b))
            if (hi - lo > 50 && hi > 60) colored++
            val y = luma(c)
            if (y in 70..200) midTones++
        }
        return when {
            colored > px.size * 0.015 -> ImageFilter.WHITEN
            midTones > px.size * 0.06 -> ImageFilter.GRAYSCALE
            else -> ImageFilter.BLACK_WHITE
        }
    }

    /** OCR input: a straightened greyscale page, with the paper cleaned up when [cleanPaper]. */
    fun prepareForOcr(source: Bitmap, cleanPaper: Boolean = true): Bitmap {
        val clean = if (cleanPaper) clean(source, gray = true, sharpen = false) else grayscale(source)
        val angle = Deskew.estimateAngle(clean)
        if (abs(angle) < 0.3f) return clean
        val straight = Deskew.rotate(clean, -angle)
        if (straight !== clean) clean.recycle()
        return straight
    }

    // ---- Filters ----

    /** Paper becomes pure white, ink is stretched to near black, colors get back their strength. */
    private fun clean(source: Bitmap, gray: Boolean, sharpen: Boolean = true): Bitmap {
        val w = source.width
        val h = source.height
        val px = pixels(source)
        val paper = PaperMap.of(px, w, h)
        val tone = toneCurve()
        val y = FloatArray(px.size)
        val chroma = if (gray) null else FloatArray(px.size * 3)
        paper.forEachPixel { i, pr, pg, pb ->
            val c = px[i]
            val r = norm(Color.red(c), pr); val g = norm(Color.green(c), pg); val b = norm(Color.blue(c), pb)
            val l = 0.299f * r + 0.587f * g + 0.114f * b
            val tl = tone(l)
            y[i] = tl
            if (chroma != null) {
                // Normalisation washes colors out a little: boost them by 1.3 around the luminance.
                chroma[i * 3] = tone(l + (r - l) * 1.3f) - tl
                chroma[i * 3 + 1] = tone(l + (g - l) * 1.3f) - tl
                chroma[i * 3 + 2] = tone(l + (b - l) * 1.3f) - tl
            }
        }
        if (sharpen) unsharp(y, w, h, amount = 0.7f, sigma = 1.2f)
        for (i in px.indices) {
            val l = y[i]
            px[i] = if (chroma == null) {
                val v = to255(l); Color.rgb(v, v, v)
            } else Color.rgb(to255(l + chroma[i * 3]), to255(l + chroma[i * 3 + 1]), to255(l + chroma[i * 3 + 2]))
        }
        return toBitmap(px, w, h)
    }

    /**
     * Flatten, sharpen, then a threshold that follows the page locally (Sauvola) but never turns
     * bright paper into ink. Edges keep a one-pixel anti-aliased ramp, so text prints crisp
     * without jagged stairs.
     */
    private fun blackAndWhite(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val px = pixels(source)
        val paper = PaperMap.of(px, w, h)
        val g = FloatArray(px.size)
        paper.forEachPixel { i, pr, pg, pb ->
            val c = px[i]
            val l = 0.299f * norm(Color.red(c), pr) + 0.587f * norm(Color.green(c), pg) + 0.114f * norm(Color.blue(c), pb)
            g[i] = l.coerceIn(0f, 1f)
        }
        // Dividing by shadowed paper also amplifies camera noise: smooth it first, then sharpen.
        val smooth = Blur.gaussian(g, w, h, 0.8f)
        System.arraycopy(smooth, 0, g, 0, g.size)
        unsharp(g, w, h, amount = 0.8f, sigma = 1.5f)
        val win = max(15, (w / 60) or 1)
        val mean = boxFilter(g, w, h, win / 2)
        val sq = FloatArray(g.size) { g[it] * g[it] }
        val meanSq = boxFilter(sq, w, h, win / 2)
        for (i in px.indices) {
            val m = mean[i]
            val sd = sqrt(max(meanSq[i] - m * m, 0f))
            val t = (m * (1f + 0.2f * (sd / 0.5f - 1f))).coerceIn(0.40f, 0.80f)
            val v = ((g[i] - t) / 0.08f + 0.5f).coerceIn(0f, 1f)
            g[i] = v
        }
        despeckle(g, w, h)
        for (i in px.indices) { val b = to255(g[i]); px[i] = Color.rgb(b, b, b) }
        return toBitmap(px, w, h)
    }

    /** Keeps the photo's character: three-quarter light correction, contrast stretch, livelier color. */
    private fun enhance(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val px = pixels(source)
        val paper = PaperMap.of(px, w, h)
        val hist = IntArray(256)
        for (c in px) hist[luma(c)]++
        val bright = percentile(hist, px.size, 0.95).coerceAtLeast(76) / 255f
        val mixed = FloatArray(px.size * 3)
        paper.forEachPixel { i, pr, pg, pb ->
            val c = px[i]
            mixed[i * 3] = 0.75f * norm(Color.red(c), pr) + 0.25f * Color.red(c) / 255f / bright
            mixed[i * 3 + 1] = 0.75f * norm(Color.green(c), pg) + 0.25f * Color.green(c) / 255f / bright
            mixed[i * 3 + 2] = 0.75f * norm(Color.blue(c), pb) + 0.25f * Color.blue(c) / 255f / bright
        }
        // Contrast stretch between the 0.5th and 99.5th percentiles of all channel values.
        val mh = IntArray(256)
        for (v in mixed) mh[(v * 200f).roundToInt().coerceIn(0, 255)]++
        val lo = percentile(mh, mixed.size, 0.005) / 200f
        val hi = percentile(mh, mixed.size, 0.995) / 200f
        val range = max(hi - lo, 0.1f)
        val y = FloatArray(px.size)
        for (i in px.indices) {
            val r = ((mixed[i * 3] - lo) / range).coerceIn(0f, 1f)
            val g = ((mixed[i * 3 + 1] - lo) / range).coerceIn(0f, 1f)
            val b = ((mixed[i * 3 + 2] - lo) / range).coerceIn(0f, 1f)
            val l = 0.299f * r + 0.587f * g + 0.114f * b
            y[i] = l
            mixed[i * 3] = (r - l) * 1.25f; mixed[i * 3 + 1] = (g - l) * 1.25f; mixed[i * 3 + 2] = (b - l) * 1.25f
        }
        unsharp(y, w, h, amount = 0.5f, sigma = 1.2f)
        for (i in px.indices) {
            val l = y[i]
            px[i] = Color.rgb(to255(l + mixed[i * 3]), to255(l + mixed[i * 3 + 1]), to255(l + mixed[i * 3 + 2]))
        }
        return toBitmap(px, w, h)
    }

    /** Clears dark specks of one or two pixels that touch no other ink (noise, not text). */
    private fun despeckle(v: FloatArray, w: Int, h: Int) {
        val dark = BooleanArray(v.size) { v[it] < 0.5f }
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            if (!dark[i]) continue
            var neighbours = 0
            for (dy in -1..1) for (dx in -1..1) if ((dx != 0 || dy != 0) && dark[i + dy * w + dx]) neighbours++
            if (neighbours <= 1) v[i] = 1f
        }
    }

    private fun grayscale(source: Bitmap): Bitmap {
        val px = pixels(source)
        for (i in px.indices) { val y = luma(px[i]); px[i] = Color.rgb(y, y, y) }
        return toBitmap(px, source.width, source.height)
    }

    // ---- Helpers ----

    /** Pixel value divided by the paper under it: paper is 1, ink is low. */
    private fun norm(v: Int, paper: Float): Float = min(v / max(paper, 24f), 1.25f)

    /** Everything at least 90% as bright as the paper is paper; ink is stretched to black. */
    private fun toneCurve(): (Float) -> Float {
        val black = 0.25f
        val white = 0.90f
        return { x -> ((x - black) / (white - black)).coerceIn(0f, 1f).pow(1.25f) }
    }

    private fun to255(v: Float): Int = (v * 255f + 0.5f).toInt().coerceIn(0, 255)

    internal fun pixels(bitmap: Bitmap): IntArray {
        val px = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(px, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return px
    }

    private fun toBitmap(px: IntArray, w: Int, h: Int): Bitmap =
        createBitmap(w, h).apply { setPixels(px, 0, w, 0, 0, w, h) }

    internal fun luma(c: Int): Int = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000

    private fun percentile(hist: IntArray, total: Int, p: Double): Int {
        val target = (total * p).toLong()
        var sum = 0L
        for (i in hist.indices) {
            sum += hist[i]
            if (sum >= target) return i
        }
        return hist.lastIndex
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

    /** In-place unsharp mask: x += amount * (x - blur(x)). */
    private fun unsharp(x: FloatArray, w: Int, h: Int, amount: Float, sigma: Float) {
        val blurred = Blur.gaussian(x, w, h, sigma)
        for (i in x.indices) x[i] = (x[i] + amount * (x[i] - blurred[i])).coerceIn(0f, 1f)
    }

    /** Mean over a (2r+1)² window, clamped at the edges; two separable running-sum passes. */
    private fun boxFilter(src: FloatArray, w: Int, h: Int, r: Int): FloatArray = Blur.box(src, w, h, r)
}

/** Separable blurs on float planes. */
internal object Blur {

    fun box(src: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        if (r <= 0) return src.copyOf()
        val tmp = FloatArray(src.size)
        val out = FloatArray(src.size)
        val n = 2f * r + 1f
        for (y in 0 until h) {
            val row = y * w
            var sum = 0f
            for (k in -r..r) sum += src[row + k.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                tmp[row + x] = sum / n
                sum += src[row + (x + r + 1).coerceAtMost(w - 1)] - src[row + (x - r).coerceAtLeast(0)]
            }
        }
        for (x in 0 until w) {
            var sum = 0f
            for (k in -r..r) sum += tmp[k.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) {
                out[y * w + x] = sum / n
                sum += tmp[(y + r + 1).coerceAtMost(h - 1) * w + x] - tmp[(y - r).coerceAtLeast(0) * w + x]
            }
        }
        return out
    }

    /** Gaussian: exact separable kernel for small sigmas, three box passes for large ones. */
    fun gaussian(src: FloatArray, w: Int, h: Int, sigma: Float): FloatArray {
        if (sigma > 4f) {
            val r = ((sqrt(12f * sigma * sigma / 3f + 1f) - 1f) / 2f).roundToInt().coerceAtLeast(1)
            return box(box(box(src, w, h, r), w, h, r), w, h, r)
        }
        val radius = (sigma * 3f).toInt().coerceAtLeast(1)
        val kernel = FloatArray(2 * radius + 1) { val d = (it - radius).toFloat(); kotlin.math.exp(-d * d / (2 * sigma * sigma)) }
        val total = kernel.sum()
        for (i in kernel.indices) kernel[i] /= total
        val tmp = FloatArray(src.size)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var s = 0f
                for (k in kernel.indices) s += kernel[k] * src[row + (x + k - radius).coerceIn(0, w - 1)]
                tmp[row + x] = s
            }
        }
        val out = FloatArray(src.size)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0f
            for (k in kernel.indices) s += kernel[k] * tmp[(y + k - radius).coerceIn(0, h - 1) * w + x]
            out[y * w + x] = s
        }
        return out
    }
}

/**
 * The colour of the bare paper under every pixel, kept at about 256 px wide and sampled
 * bilinearly, so full-size photos need no extra full-size buffers.
 *
 * 1. A small max filter (about one text line) and a median remove ink. What is left is paper,
 *    shadows, and large printed areas such as photos or filled boxes.
 * 2. Paper pixels are those that are not very dark compared with the page around them, have the
 *    same tint as the page (shadows keep the tint, photos usually do not), and are not inside an
 *    area with a sharp border (printed content has crisp edges, shadows always have soft ones).
 * 3. The estimate is interpolated from paper pixels only, so photos are never "cleaned" away.
 */
internal class PaperMap private constructor(private val sw: Int, private val sh: Int, private val w: Int, private val h: Int, private val planes: Array<FloatArray>) {

    /** Calls [block] with each full-size pixel index and the paper colour there (0..255). */
    inline fun forEachPixel(block: (i: Int, r: Float, g: Float, b: Float) -> Unit) {
        val (pr, pg, pb) = planesForInline()
        val fx = sw.toFloat() / w
        val fy = sh.toFloat() / h
        for (y in 0 until h) {
            val sy = ((y + 0.5f) * fy - 0.5f).coerceIn(0f, sh - 1f)
            val y0 = sy.toInt(); val y1 = min(y0 + 1, sh - 1); val ty = sy - y0
            for (x in 0 until w) {
                val sx = ((x + 0.5f) * fx - 0.5f).coerceIn(0f, sw - 1f)
                val x0 = sx.toInt(); val x1 = min(x0 + 1, sw - 1); val tx = sx - x0
                val a = y0 * sw + x0; val b = y0 * sw + x1; val c = y1 * sw + x0; val d = y1 * sw + x1
                val w00 = (1 - tx) * (1 - ty); val w01 = tx * (1 - ty); val w10 = (1 - tx) * ty; val w11 = tx * ty
                block(
                    y * w + x,
                    pr[a] * w00 + pr[b] * w01 + pr[c] * w10 + pr[d] * w11,
                    pg[a] * w00 + pg[b] * w01 + pg[c] * w10 + pg[d] * w11,
                    pb[a] * w00 + pb[b] * w01 + pb[c] * w10 + pb[d] * w11,
                )
            }
        }
    }

    @PublishedApi internal fun planesForInline(): Array<FloatArray> = planes

    companion object {
        private const val SMALL = 256

        fun of(px: IntArray, w: Int, h: Int): PaperMap {
            val sw = min(SMALL, w)
            val sh = max(8, (h.toLong() * sw / w).toInt()).coerceAtMost(h)
            val n = sw * sh
            // Area-average downscale.
            val acc = Array(3) { DoubleArray(n) }
            val cnt = IntArray(n)
            for (y in 0 until h) {
                val row = (y.toLong() * sh / h).toInt() * sw
                for (x in 0 until w) {
                    val i = row + (x.toLong() * sw / w).toInt()
                    val c = px[y * w + x]
                    acc[0][i] += Color.red(c).toDouble(); acc[1][i] += Color.green(c).toDouble(); acc[2][i] += Color.blue(c).toDouble()
                    cnt[i]++
                }
            }
            var bg = Array(3) { ch -> FloatArray(n) { (acc[ch][it] / max(cnt[it], 1)).toFloat() } }
            // Remove ink: small max filter, then a median against specks.
            bg = Array(3) { median5(maxFilter(bg[it], sw, sh, 2, round = true), sw, sh) }

            val lum = FloatArray(n) { 0.299f * bg[0][it] + 0.587f * bg[1][it] + 0.114f * bg[2][it] }
            val big = maxFilter(lum, sw, sh, 20, round = false)
            val bright = BooleanArray(n) { lum[it] > 0.80f * big[it] }

            // Paper tint: median chromaticity of bright pixels in the brighter 40% of the page.
            val sorted = lum.sortedArray()
            val p60 = sorted[(n * 0.6).toInt().coerceAtMost(n - 1)]
            val chroma = Array(3) { ArrayList<Float>() }
            for (i in 0 until n) if (bright[i] && lum[i] > p60) for (ch in 0..2) chroma[ch] += bg[ch][i] / max(lum[i], 1f)
            val ref = FloatArray(3) { ch -> chroma[ch].sorted().let { if (it.isEmpty()) 1f else it[it.size / 2] } }

            // Sharp-bordered dark areas are printed content.
            val sharp = FloatArray(n).also { s -> val b = Blur.gaussian(lum, sw, sh, 1.5f); for (i in 0 until n) s[i] = abs(lum[i] - b[i]) }
            val content = sharpBorderedAreas(bright, sharp, sw, sh)

            val paper = BooleanArray(n) { i ->
                val l = max(lum[i], 1f)
                lum[i] > 0.45f * big[i] && !content[i] &&
                    abs(bg[0][i] / l - ref[0]) < 0.06f && abs(bg[1][i] / l - ref[1]) < 0.06f && abs(bg[2][i] / l - ref[2]) < 0.06f
            }
            if (paper.count { it } > n * 0.05) {
                val keep = FloatArray(n) { if (paper[it]) 1f else 0f }
                val near = Blur.gaussian(keep, sw, sh, 6f)
                val far = Blur.gaussian(keep, sw, sh, 30f)
                for (ch in 0..2) {
                    val masked = FloatArray(n) { bg[ch][it] * keep[it] }
                    val numNear = Blur.gaussian(masked, sw, sh, 6f)
                    val numFar = Blur.gaussian(masked, sw, sh, 30f)
                    for (i in 0 until n) if (!paper[i]) {
                        bg[ch][i] = when {
                            near[i] > 0.02f -> numNear[i] / near[i]
                            far[i] > 1e-4f -> numFar[i] / far[i]
                            else -> bg[ch][i]
                        }
                    }
                }
            }
            bg = Array(3) { Blur.gaussian(bg[it], sw, sh, 1.5f) }
            return PaperMap(sw, sh, w, h, bg)
        }

        /** Dark connected areas whose border is, on average, a sharp edge. */
        private fun sharpBorderedAreas(bright: BooleanArray, sharp: FloatArray, w: Int, h: Int): BooleanArray {
            val n = w * h
            val label = IntArray(n) { -1 }
            val content = BooleanArray(n)
            val queue = IntArray(n)
            val members = IntArray(n)
            var next = 0
            for (start in 0 until n) {
                if (bright[start] || label[start] >= 0) continue
                var head = 0; var tail = 0; var count = 0
                queue[tail++] = start; label[start] = next
                var ringSum = 0f; var ringCount = 0
                while (head < tail) {
                    val i = queue[head++]
                    members[count++] = i
                    val x = i % w; val y = i / w
                    var onBorder = false
                    for (d in 0 until 4) {
                        val nx = x + DX[d]; val ny = y + DY[d]
                        if (nx !in 0 until w || ny !in 0 until h) continue
                        val j = ny * w + nx
                        if (bright[j]) { onBorder = true; ringSum += sharp[j]; ringCount++ }
                        else if (label[j] < 0) { label[j] = next; queue[tail++] = j }
                    }
                    if (onBorder) { ringSum += sharp[i]; ringCount++ }
                }
                if (ringCount > 0 && ringSum / ringCount > 5f) for (k in 0 until count) content[members[k]] = true
                next++
            }
            // Grow by one pixel so the light parts of a photo next to its edge are not taken as paper.
            val grown = content.copyOf()
            for (y in 0 until h) for (x in 0 until w) if (content[y * w + x]) {
                for (dy in -1..1) for (dx in -1..1) {
                    val nx = x + dx; val ny = y + dy
                    if (nx in 0 until w && ny in 0 until h) grown[ny * w + nx] = true
                }
            }
            return grown
        }

        private val DX = intArrayOf(1, -1, 0, 0)
        private val DY = intArrayOf(0, 0, 1, -1)

        /** Max over a disc ([round]) or square of radius [r]; the square is separable. */
        private fun maxFilter(src: FloatArray, w: Int, h: Int, r: Int, round: Boolean): FloatArray {
            val out = FloatArray(src.size)
            if (round) {
                for (y in 0 until h) for (x in 0 until w) {
                    var m = 0f
                    for (dy in -r..r) {
                        val yy = (y + dy).coerceIn(0, h - 1)
                        for (dx in -r..r) {
                            if (dx * dx + dy * dy > r * r + r) continue
                            val v = src[yy * w + (x + dx).coerceIn(0, w - 1)]
                            if (v > m) m = v
                        }
                    }
                    out[y * w + x] = m
                }
                return out
            }
            val tmp = FloatArray(src.size)
            for (y in 0 until h) for (x in 0 until w) {
                var m = 0f
                for (dx in -r..r) { val v = src[y * w + (x + dx).coerceIn(0, w - 1)]; if (v > m) m = v }
                tmp[y * w + x] = m
            }
            for (y in 0 until h) for (x in 0 until w) {
                var m = 0f
                for (dy in -r..r) { val v = tmp[(y + dy).coerceIn(0, h - 1) * w + x]; if (v > m) m = v }
                out[y * w + x] = m
            }
            return out
        }

        private fun median5(src: FloatArray, w: Int, h: Int): FloatArray {
            val out = FloatArray(src.size)
            val window = FloatArray(25)
            for (y in 0 until h) for (x in 0 until w) {
                var k = 0
                for (dy in -2..2) for (dx in -2..2) window[k++] = src[(y + dy).coerceIn(0, h - 1) * w + (x + dx).coerceIn(0, w - 1)]
                window.sort()
                out[y * w + x] = window[12]
            }
            return out
        }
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
