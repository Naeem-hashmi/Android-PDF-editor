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
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class ImageFilter(val label: String, val description: String) {
    ORIGINAL("Original", "The photo exactly as taken"),
    ENHANCE("Auto enhance", "Natural look: shadows and creases removed, colours livelier"),
    WHITEN("Clean color", "Flat white paper, dark text, colours and pictures kept"),
    VIVID("Bright color", "Flat white paper, darker text, vivid pen and highlighter colours"),
    GRAYSCALE("Clean grey", "Flat white paper, dark text, everything in grey"),
    GREY_PAPER("Grey paper", "Even soft-grey page with black text, easy on the eyes"),
    BOLD_TEXT("Bold text", "White paper, deep black text; faint pencil and faded print made dark"),
    BLACK_WHITE("Black & white", "Sharpest text for printing; pictures stay in grey"),
}

/**
 * Document-photo filters, computed on the device and measured with tools/filter-benchmark
 * (synthetic phone photos of printed pages with a colour portrait, creases and a hand shadow,
 * compared with the original page by SSIM, CIEDE2000 colour difference and paper flatness).
 *
 * All filters start from [PaperMap]: the colour of the bare paper under every pixel, including
 * creases. Dividing by it flattens shadows, wrinkles, uneven light and paper tint; pictures are
 * found separately and keep their own tones.
 */
object ImageFilters {

    fun apply(source: Bitmap, filter: ImageFilter): Bitmap = when (filter) {
        ImageFilter.ORIGINAL -> source
        ImageFilter.ENHANCE -> enhance(source)
        ImageFilter.WHITEN -> clean(source, gray = false)
        ImageFilter.VIVID -> clean(source, gray = false, vivid = true)
        ImageFilter.GRAYSCALE -> clean(source, gray = true)
        ImageFilter.GREY_PAPER -> greyPaper(source)
        ImageFilter.BOLD_TEXT -> boldText(source)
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

    /**
     * Text and paper: the paper becomes pure white and ink is stretched to near black. Pictures
     * (photos, faces, charts, coloured boxes): only the light is corrected, so they keep their own
     * contrast and colours. The two are blended with a soft mask found by [PaperMap].
     */
    private fun clean(source: Bitmap, gray: Boolean, sharpen: Boolean = true, vivid: Boolean = false, faint: FloatArray? = null): Bitmap {
        val w = source.width
        val h = source.height
        val px = pixels(source)
        val paper = PaperMap.of(px, w, h)
        val strokes = faint ?: FaintStrokes.darkness(px, w, h, paper)
        // Bright color: stronger colour and darker text; pictures get a little more colour too.
        val tone = if (vivid) toneCurve(black = 0.28f, white = 0.90f, gamma = 1.35f) else toneCurve()
        val boost = if (vivid) 1.7f else 1.25f
        val picSat = if (vivid) 1.15f else 1f
        // Memory: a 3000 px page has ~7 million pixels, so the picture mask is kept as bytes and the
        // colour offsets as 16-bit numbers (1/8192 steps, far finer than 8-bit output).
        val y = FloatArray(px.size)
        val mask = ByteArray(px.size)
        val chroma = if (gray) null else ShortArray(px.size * 3)
        paper.forEachPixel { i, pr, pg, pb, m ->
            val c = px[i]
            var r = norm(Color.red(c), pr); var g = norm(Color.green(c), pg); var b = norm(Color.blue(c), pb)
            val l = 0.299f * r + 0.587f * g + 0.114f * b
            if (gray) { r = l; g = l; b = l }
            // Text tone (colours boosted a little: normalisation washes them out) and picture tone.
            var pr2 = pictureTone(r); var pg2 = pictureTone(g); var pb2 = pictureTone(b)
            if (picSat != 1f) {
                val pl = 0.299f * pr2 + 0.587f * pg2 + 0.114f * pb2
                pr2 = (pl + (pr2 - pl) * picSat).coerceIn(0f, 1f); pg2 = (pl + (pg2 - pl) * picSat).coerceIn(0f, 1f); pb2 = (pl + (pb2 - pl) * picSat).coerceIn(0f, 1f)
            }
            var tr = tone(l + (r - l) * boost); var tg = tone(l + (g - l) * boost); var tb = tone(l + (b - l) * boost)
            // Faint handwriting: at least as dark as its boosted stroke darkness, hue kept.
            val want = 1f - strokes[i]
            val ty = 0.299f * tr + 0.587f * tg + 0.114f * tb
            if (want < ty) { val k = want / max(ty, 1e-3f); tr *= k; tg *= k; tb *= k }
            val fr = tr * (1 - m) + pr2 * m
            val fg = tg * (1 - m) + pg2 * m
            val fb = tb * (1 - m) + pb2 * m
            val fy = 0.299f * fr + 0.587f * fg + 0.114f * fb
            y[i] = fy
            mask[i] = (m * 127f + 0.5f).toInt().toByte()
            if (chroma != null) { chroma[i * 3] = toShort(fr - fy); chroma[i * 3 + 1] = toShort(fg - fy); chroma[i * 3 + 2] = toShort(fb - fy) }
        }
        // Sharpen luminance; gently inside pictures so faces get no halos.
        if (sharpen) {
            val blurred = Blur.gaussian(y, w, h, 1.2f)
            val amount = if (vivid) 0.7f else 0.6f
            // Not clamped here: clamping brightness before the colour is added back would drain the
            // colour out of dark coloured strokes. Only the final channels are clamped.
            val inPictures = if (vivid) 0.4f else 0.35f
            for (i in y.indices) y[i] = y[i] + (amount - inPictures * mask[i] / 127f) * (y[i] - blurred[i])
        }
        for (i in px.indices) {
            val l = y[i]
            px[i] = if (chroma == null) {
                val v = to255(l); Color.rgb(v, v, v)
            } else Color.rgb(to255(l + chroma[i * 3] / 8192f), to255(l + chroma[i * 3 + 1] / 8192f), to255(l + chroma[i * 3 + 2] / 8192f))
        }
        return toBitmap(px, w, h)
    }

    private fun toShort(v: Float): Short = (v * 8192f).roundToInt().coerceIn(-32767, 32767).toShort()

    /** Grey paper: Clean grey on an even 88% grey page; black stays black (no glare when reading). */
    private fun greyPaper(source: Bitmap): Bitmap {
        val clean = clean(source, gray = true)
        val px = pixels(clean)
        clean.recycle()
        for (i in px.indices) { val v = (Color.red(px[i]) * 0.88f + 0.5f).toInt(); px[i] = Color.rgb(v, v, v) }
        return toBitmap(px, source.width, source.height)
    }

    /**
     * Bold text: white paper and deep black text. Anything clearly darker than the paper (faint
     * pencil, faded print) is pulled down hard and strokes grow by about a third of a pixel, then
     * sharpened. Pictures stay as clean grey.
     */
    private fun boldText(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val px = pixels(source)
        val paper = PaperMap.of(px, w, h, growPictures = true)
        val tone = toneCurve(black = 0.62f, white = 0.90f, gamma = 1.3f)
        val strokes = FaintStrokes.darkness(px, w, h, paper)
        val t = FloatArray(px.size)
        val mask = FloatArray(px.size)
        paper.forEachPixel { i, pr, pg, pb, m ->
            val c = px[i]
            val l = 0.299f * norm(Color.red(c), pr) + 0.587f * norm(Color.green(c), pg) + 0.114f * norm(Color.blue(c), pb)
            t[i] = tone(min(l, 1f - strokes[i]))
            mask[i] = m
        }
        // Thicken: blend with a 3×3 minimum (dark strokes grow by one pixel).
        val thick = FloatArray(t.size)
        for (y in 0 until h) for (x in 0 until w) {
            var mn = 1f
            for (dy in -1..1) { val yy = (y + dy).coerceIn(0, h - 1); for (dx in -1..1) { val v = t[yy * w + (x + dx).coerceIn(0, w - 1)]; if (v < mn) mn = v } }
            thick[y * w + x] = mn
        }
        for (i in t.indices) t[i] = 0.65f * t[i] + 0.35f * thick[i]
        unsharp(t, w, h, amount = 0.5f, sigma = 1.0f)
        val hasPictures = mask.any { it > 0f }
        val grey = if (hasPictures) clean(source, gray = true, faint = strokes).let { b -> pixels(b).also { b.recycle() } } else null
        for (i in px.indices) {
            val m = mask[i]
            val v = if (grey == null || m <= 0f) t[i] else t[i] * (1 - m) + Color.red(grey[i]) / 255f * m
            val b = to255(v); px[i] = Color.rgb(b, b, b)
        }
        return toBitmap(px, w, h)
    }

    /** Pictures: light corrected only, highlights roll off softly, midtones a touch deeper. */
    private fun pictureTone(v: Float): Float {
        var x = v / 0.97f
        if (x > 0.85f) x = 0.85f + (1f - exp(-(x - 0.85f) / 0.15f)) * 0.15f
        return x.coerceIn(0f, 1f).pow(1.1f)
    }

    /**
     * Text: flatten, denoise and sharpen, then a threshold that follows the page locally (Sauvola)
     * but never turns bright paper into ink; edges keep a one-pixel anti-aliased ramp so text
     * prints crisp. Pictures are not thresholded into specks: they stay as clean greyscale.
     */
    private fun blackAndWhite(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val px = pixels(source)
        // Pictures reach one step further here so their edges are never thresholded into a ragged rim.
        val paper = PaperMap.of(px, w, h, growPictures = true)
        val g = FloatArray(px.size)
        val mask = FloatArray(px.size)
        paper.forEachPixel { i, pr, pg, pb, m ->
            val c = px[i]
            val l = 0.299f * norm(Color.red(c), pr) + 0.587f * norm(Color.green(c), pg) + 0.114f * norm(Color.blue(c), pb)
            g[i] = l.coerceIn(0f, 1f)
            mask[i] = m
        }
        // Dividing by shadowed paper also amplifies camera noise: smooth it first, then sharpen.
        val smooth = Blur.gaussian(g, w, h, 0.8f)
        System.arraycopy(smooth, 0, g, 0, g.size)
        unsharp(g, w, h, amount = 0.8f, sigma = 1.5f)
        // Faint pencil would fall above the threshold: the threshold sees its boosted darkness.
        val strokes = FaintStrokes.darkness(px, w, h, paper)
        for (i in g.indices) g[i] = min(g[i], 1f - strokes[i])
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
        val hasPictures = mask.any { it > 0f }
        val grey = if (hasPictures) clean(source, gray = true, faint = strokes).let { b -> pixels(b).also { b.recycle() } } else null
        for (i in px.indices) {
            val m = mask[i]
            val v = if (grey == null || m <= 0f) g[i] else g[i] * (1 - m) + Color.red(grey[i]) / 255f * m
            val b = to255(v); px[i] = Color.rgb(b, b, b)
        }
        return toBitmap(px, w, h)
    }

    /**
     * Natural look: shadows, wrinkles and uneven light are removed completely, but nothing is
     * forced to pure white or black. Paper keeps a hint of its own tone, ink gets deeper and colours
     * a little livelier. The gentle choice for photos, certificates and coloured pages.
     */
    private fun enhance(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val px = pixels(source)
        val paper = PaperMap.of(px, w, h)
        val ref = paper.reference
        val refMax = max(ref[0], max(ref[1], ref[2])).coerceAtLeast(1f)
        val tint = FloatArray(3) { 0.96f + 0.04f * ref[it] / refMax }
        val n = FloatArray(px.size * 3)
        val hist = IntArray(256)
        paper.forEachPixel { i, pr, pg, pb, _ ->
            val c = px[i]
            val r = min(norm(Color.red(c), pr), 1.2f); val g = min(norm(Color.green(c), pg), 1.2f); val b = min(norm(Color.blue(c), pb), 1.2f)
            n[i * 3] = r; n[i * 3 + 1] = g; n[i * 3 + 2] = b
            hist[((0.299f * r + 0.587f * g + 0.114f * b) * 200f).roundToInt().coerceIn(0, 255)]++
        }
        val lo = (percentile(hist, px.size, 0.005) / 200f).coerceAtMost(0.6f)
        fun level(v: Float, ch: Int): Float {
            var x = ((v - lo) / (1f - lo)).coerceIn(0f, 1f).pow(1.12f)
            // Soft white knee: near-paper tones (creases, grain) ease towards white without clipping.
            if (x > 0.82f) x = 0.82f + (1f - exp(-(x - 0.82f) / 0.06f)) * 0.18f
            return x * tint[ch]
        }
        val y = FloatArray(px.size)
        for (i in px.indices) {
            val r = level(n[i * 3], 0); val g = level(n[i * 3 + 1], 1); val b = level(n[i * 3 + 2], 2)
            val l = 0.299f * r + 0.587f * g + 0.114f * b
            y[i] = l
            n[i * 3] = (r - l) * 1.12f; n[i * 3 + 1] = (g - l) * 1.12f; n[i * 3 + 2] = (b - l) * 1.12f
        }
        unsharp(y, w, h, amount = 0.45f, sigma = 1.2f, clamp = false)
        for (i in px.indices) {
            val l = y[i]
            px[i] = Color.rgb(to255(l + n[i * 3]), to255(l + n[i * 3 + 1]), to255(l + n[i * 3 + 2]))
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
    private fun toneCurve(black: Float = 0.25f, white: Float = 0.90f, gamma: Float = 1.25f): (Float) -> Float =
        { x -> ((x - black) / (white - black)).coerceIn(0f, 1f).pow(gamma) }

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
    private fun unsharp(x: FloatArray, w: Int, h: Int, amount: Float, sigma: Float, clamp: Boolean = true) {
        val blurred = Blur.gaussian(x, w, h, sigma)
        for (i in x.indices) {
            val v = x[i] + amount * (x[i] - blurred[i])
            x[i] = if (clamp) v.coerceIn(0f, 1f) else v
        }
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
internal class PaperMap private constructor(
    private val sw: Int, private val sh: Int, private val w: Int, private val h: Int,
    private val planes: Array<FloatArray>,
    /** Brightness correction for creases, on a finer grid ([fw] × [fh]); 1 = no change. */
    private val fine: FloatArray, private val fw: Int, private val fh: Int,
    /** Pictures and filled areas, 0..1, feathered inwards. */
    private val pictures: FloatArray,
    /** The page's paper colour (median of the map), 0..255 per channel. */
    val reference: FloatArray,
) {

    /** Calls [block] with each full-size pixel index, the paper colour there (0..255) and how much it is a picture (0..1). */
    inline fun forEachPixel(block: (i: Int, r: Float, g: Float, b: Float, picture: Float) -> Unit) {
        val (pr, pg, pb) = planesForInline()
        val pm = picturesForInline()
        val cf = fineForInline()
        val fx = sw.toFloat() / w
        val fy = sh.toFloat() / h
        val gx = fwForInline().toFloat() / w
        val gy = fhForInline().toFloat() / h
        val gw = fwForInline(); val gh = fhForInline()
        for (y in 0 until h) {
            val sy = ((y + 0.5f) * fy - 0.5f).coerceIn(0f, sh - 1f)
            val y0 = sy.toInt(); val y1 = min(y0 + 1, sh - 1); val ty = sy - y0
            val qy = ((y + 0.5f) * gy - 0.5f).coerceIn(0f, gh - 1f)
            val v0 = qy.toInt(); val v1 = min(v0 + 1, gh - 1); val tv = qy - v0
            for (x in 0 until w) {
                val sx = ((x + 0.5f) * fx - 0.5f).coerceIn(0f, sw - 1f)
                val x0 = sx.toInt(); val x1 = min(x0 + 1, sw - 1); val tx = sx - x0
                val a = y0 * sw + x0; val b = y0 * sw + x1; val c = y1 * sw + x0; val d = y1 * sw + x1
                val w00 = (1 - tx) * (1 - ty); val w01 = tx * (1 - ty); val w10 = (1 - tx) * ty; val w11 = tx * ty
                val qx = ((x + 0.5f) * gx - 0.5f).coerceIn(0f, gw - 1f)
                val u0 = qx.toInt(); val u1 = min(u0 + 1, gw - 1); val tu = qx - u0
                val k = (cf[v0 * gw + u0] * (1 - tu) + cf[v0 * gw + u1] * tu) * (1 - tv) + (cf[v1 * gw + u0] * (1 - tu) + cf[v1 * gw + u1] * tu) * tv
                block(
                    y * w + x,
                    (pr[a] * w00 + pr[b] * w01 + pr[c] * w10 + pr[d] * w11) * k,
                    (pg[a] * w00 + pg[b] * w01 + pg[c] * w10 + pg[d] * w11) * k,
                    (pb[a] * w00 + pb[b] * w01 + pb[c] * w10 + pb[d] * w11) * k,
                    pm[a] * w00 + pm[b] * w01 + pm[c] * w10 + pm[d] * w11,
                )
            }
        }
    }

    @PublishedApi internal fun planesForInline(): Array<FloatArray> = planes
    @PublishedApi internal fun picturesForInline(): FloatArray = pictures
    @PublishedApi internal fun fineForInline(): FloatArray = fine
    @PublishedApi internal fun fwForInline(): Int = fw
    @PublishedApi internal fun fhForInline(): Int = fh

    companion object {
        private const val SMALL = 256

        fun of(px: IntArray, w: Int, h: Int, growPictures: Boolean = false): PaperMap {
            val fineLevel = FineLevel.of(px, w, h)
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
            // Neutral printed fills (light-grey boxes) found at the finer level are content too.
            val fillsCoarse = BooleanArray(n) { i -> fineLevel.fillAt((i % sw + 0.5f) / sw, (i / sw + 0.5f) / sh) }
            for (i in 0 until n) if (fillsCoarse[i]) content[i] = true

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
            val reference = FloatArray(3) { ch -> bg[ch].sortedArray()[n / 2] }
            val fine = creaseCorrection(fineLevel, sw, sh, bg)
            val pictures = pictureMask(px, w, h, sw, sh, bg, growPictures, fillsCoarse)
            return PaperMap(sw, sh, w, h, bg, fine, fineLevel.fw, fineLevel.fh, pictures, reference)
        }

        /**
         * The coarse map is reliable but too smooth to follow sharp folds. A finer map (768 px wide,
         * ink removed by a small max filter) follows creases; it is trusted only where it stays
         * within ~16% of the coarse map (fading out by 26%). Creases change the paper's brightness a
         * little, while headings, photos or leftover ink are much darker and are ignored. These
         * values won a parameter sweep on a heavily crumpled page (tools/filter-benchmark).
         */
        private fun creaseCorrection(level: FineLevel, sw: Int, sh: Int, bg: Array<FloatArray>): FloatArray {
            val fw = level.fw
            val fh = level.fh
            val n = fw * fh
            val fine = Blur.gaussian(level.inkFree, fw, fh, 1f)
            // The coarse map's brightness and tint at the same points.
            val coarseL = FloatArray(sw * sh) { 0.299f * bg[0][it] + 0.587f * bg[1][it] + 0.114f * bg[2][it] }
            fun sample(plane: FloatArray, x: Int, y: Int): Float {
                val sy = ((y + 0.5f) * sh / fh - 0.5f).coerceIn(0f, sh - 1f)
                val y0 = sy.toInt(); val y1 = min(y0 + 1, sh - 1); val ty = sy - y0
                val sx = ((x + 0.5f) * sw / fw - 0.5f).coerceIn(0f, sw - 1f)
                val x0 = sx.toInt(); val x1 = min(x0 + 1, sw - 1); val tx = sx - x0
                return (plane[y0 * sw + x0] * (1 - tx) + plane[y0 * sw + x1] * tx) * (1 - ty) + (plane[y1 * sw + x0] * (1 - tx) + plane[y1 * sw + x1] * tx) * ty
            }
            val trust = FloatArray(n)
            val ratio = FloatArray(n)
            for (y in 0 until fh) for (x in 0 until fw) {
                val i = y * fw + x
                val c = sample(coarseL, x, y)
                ratio[i] = fine[i] / max(c, 1f)
                var t = (1f - (abs(ratio[i] - 1f) - 0.16f) / 0.10f).coerceIn(0f, 1f)
                // Creases keep the paper's tint; coloured fills (pale headers, highlighter) do not.
                if (t > 0f) {
                    val cl = max(c, 1f); val fl = max(level.meanL[i], 1f)
                    val tint = maxOf(
                        abs(level.meanR[i] / fl - sample(bg[0], x, y) / cl),
                        abs(level.meanG[i] / fl - sample(bg[1], x, y) / cl),
                        abs(level.meanB[i] / fl - sample(bg[2], x, y) / cl),
                    )
                    t *= (1f - (tint - 0.03f) / 0.03f).coerceIn(0f, 1f)
                }
                if (level.fills[i]) t = 0f // printed fills are not creases
                trust[i] = t
            }
            val smoothTrust = Blur.gaussian(trust, fw, fh, 1f)
            return FloatArray(n) { 1f + smoothTrust[it] * (ratio[it] - 1f) }
        }

        /**
         * Pictures and filled areas: shrunk by keeping each cell's brightest pixel (a text block
         * always holds some bare paper, so text vanishes; a cell inside a photo keeps the photo's
         * colour), they are still clearly darker or more colourful than the paper. Areas smaller
         * than about 5 mm are ignored, enclosed holes (a white cup, a sky) are filled, and the
         * edge is feathered inwards so the paper next to a picture stays pure white.
         */
        private fun pictureMask(px: IntArray, w: Int, h: Int, sw: Int, sh: Int, paper: Array<FloatArray>, grow: Boolean, fills: BooleanArray): FloatArray {
            val n = sw * sh
            val pooled = Array(3) { FloatArray(n) }
            for (y in 0 until h) {
                val row = (y.toLong() * sh / h).toInt() * sw
                for (x in 0 until w) {
                    val i = row + (x.toLong() * sw / w).toInt()
                    val c = px[y * w + x]
                    val r = Color.red(c).toFloat(); val g = Color.green(c).toFloat(); val b = Color.blue(c).toFloat()
                    if (r > pooled[0][i]) pooled[0][i] = r
                    if (g > pooled[1][i]) pooled[1][i] = g
                    if (b > pooled[2][i]) pooled[2][i] = b
                }
            }
            val p = Array(3) { median3(pooled[it], sw, sh) }
            var mask = BooleanArray(n) { i ->
                val r = p[0][i] / max(paper[0][i], 1f); val g = p[1][i] / max(paper[1][i], 1f); val b = p[2][i] / max(paper[2][i], 1f)
                val l = 0.299f * r + 0.587f * g + 0.114f * b
                l < 0.80f || max(r, max(g, b)) - min(r, min(g, b)) > 0.12f
            }
            mask = morph(morph(mask, sw, sh, dilate = false), sw, sh, dilate = true) // open: drop specks
            // Keep areas of about 5 mm square and up.
            val keep = BooleanArray(n)
            val seen = BooleanArray(n)
            val queue = IntArray(n)
            for (start in 0 until n) {
                if (!mask[start] || seen[start]) continue
                var head = 0; var tail = 0
                queue[tail++] = start; seen[start] = true
                while (head < tail) {
                    val i = queue[head++]
                    val x = i % sw; val y = i / sw
                    for (dy in -1..1) for (dx in -1..1) {
                        val nx = x + dx; val ny = y + dy
                        if (nx !in 0 until sw || ny !in 0 until sh) continue
                        val j = ny * sw + nx
                        if (mask[j] && !seen[j]) { seen[j] = true; queue[tail++] = j }
                    }
                }
                if (tail >= n * 0.0005f) for (k in 0 until tail) keep[queue[k]] = true
            }
            // Fill enclosed holes: whatever the outside cannot reach belongs to the picture.
            val outside = BooleanArray(n)
            var head = 0; var tail = 0
            for (i in 0 until n) {
                val x = i % sw; val y = i / sw
                if ((x == 0 || y == 0 || x == sw - 1 || y == sh - 1) && !keep[i]) { outside[i] = true; queue[tail++] = i }
            }
            while (head < tail) {
                val i = queue[head++]
                val x = i % sw; val y = i / sw
                for (d in 0 until 4) {
                    val nx = x + DX[d]; val ny = y + DY[d]
                    if (nx !in 0 until sw || ny !in 0 until sh) continue
                    val j = ny * sw + nx
                    if (!keep[j] && !outside[j]) { outside[j] = true; queue[tail++] = j }
                }
            }
            // Printed fills keep their own tone too, like pictures.
            var solid = BooleanArray(n) { keep[it] || !outside[it] || fills[it] }
            if (grow) solid = morph(solid, sw, sh, dilate = true)
            val soft = Blur.gaussian(FloatArray(n) { if (solid[it]) 1f else 0f }, sw, sh, 1f)
            return FloatArray(n) { if (solid[it]) soft[it] else 0f }
        }

        /** 3×3 erosion or dilation. */
        private fun morph(m: BooleanArray, w: Int, h: Int, dilate: Boolean) = BooleanArray(m.size) { i ->
            val x = i % w; val y = i / w
            var any = false; var all = true
            for (dy in -1..1) for (dx in -1..1) {
                val v = m[(y + dy).coerceIn(0, h - 1) * w + (x + dx).coerceIn(0, w - 1)]
                any = any || v; all = all && v
            }
            if (dilate) any else all
        }

        private fun median3(src: FloatArray, w: Int, h: Int): FloatArray {
            val out = FloatArray(src.size)
            val window = FloatArray(9)
            for (y in 0 until h) for (x in 0 until w) {
                var k = 0
                for (dy in -1..1) for (dx in -1..1) window[k++] = src[(y + dy).coerceIn(0, h - 1) * w + (x + dx).coerceIn(0, w - 1)]
                window.sort()
                out[y * w + x] = window[4]
            }
            return out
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
        internal fun maxFilter(src: FloatArray, w: Int, h: Int, r: Int, round: Boolean): FloatArray {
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
            // Square: separable, van Herk / Gil-Werman (three comparisons per pixel for any r).
            val tmp = FloatArray(src.size)
            val k = 2 * r + 1
            val len = ((max(w, h) + 2 * r + k - 1) / k) * k
            val pad = FloatArray(len); val g = FloatArray(len); val hh = FloatArray(len)
            fun line(from: FloatArray, to: FloatArray, start: Int, stride: Int, n: Int) {
                pad.fill(0f)
                for (j in 0 until n) pad[r + j] = from[start + j * stride]
                var b = 0
                while (b < len) {
                    g[b] = pad[b]
                    for (j in b + 1 until b + k) g[j] = max(g[j - 1], pad[j])
                    hh[b + k - 1] = pad[b + k - 1]
                    for (j in b + k - 2 downTo b) hh[j] = max(hh[j + 1], pad[j])
                    b += k
                }
                for (j in 0 until n) to[start + j * stride] = max(hh[j], g[j + 2 * r])
            }
            for (y in 0 until h) line(src, tmp, y * w, 1, w)
            for (x in 0 until w) line(tmp, out, x, w, h)
            return out
        }

        internal fun median5(src: FloatArray, w: Int, h: Int): FloatArray {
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

/**
 * The page at 768 px wide, shared by the crease correction and the printed-fill detector:
 * average colour per cell, and brightness with ink removed (small max filter, then a median).
 */
internal class FineLevel private constructor(
    val fw: Int, val fh: Int,
    val meanR: FloatArray, val meanG: FloatArray, val meanB: FloatArray, val meanL: FloatArray,
    val inkFree: FloatArray,
    /** Neutral printed fills (light-grey boxes, shaded table cells). */
    val fills: BooleanArray,
) {
    fun fillAt(fx: Float, fy: Float): Boolean =
        fills[(fy * fh).toInt().coerceIn(0, fh - 1) * fw + (fx * fw).toInt().coerceIn(0, fw - 1)]

    companion object {
        fun of(px: IntArray, w: Int, h: Int): FineLevel {
            val fw = min(768, w)
            val fh = max(8, (h.toLong() * fw / w).toInt()).coerceAtMost(h)
            val n = fw * fh
            val r = FloatArray(n); val g = FloatArray(n); val b = FloatArray(n)
            val cnt = IntArray(n)
            for (y in 0 until h) {
                val row = (y.toLong() * fh / h).toInt() * fw
                for (x in 0 until w) {
                    val i = row + (x.toLong() * fw / w).toInt()
                    val c = px[y * w + x]
                    r[i] += Color.red(c).toFloat(); g[i] += Color.green(c).toFloat(); b[i] += Color.blue(c).toFloat(); cnt[i]++
                }
            }
            val l = FloatArray(n)
            for (i in 0 until n) {
                val k = max(cnt[i], 1).toFloat()
                r[i] /= k; g[i] /= k; b[i] /= k
                l[i] = 0.299f * r[i] + 0.587f * g[i] + 0.114f * b[i]
            }
            val inkFree = PaperMap.median5(PaperMap.maxFilter(l, fw, fh, 2, round = true), fw, fh)
            return FineLevel(fw, fh, r, g, b, l, inkFree, neutralFills(inkFree, fw, fh))
        }

        /**
         * Regions enclosed by steep edges on the ink-free page. A printed edge is a step, about
         * twice as steep as a normal crease. A region counts when it is not the main paper, covers
         * 0.08–30% of the page and is at least 3% darker than the paper just around it. When
         * creases break a box's edges the box is simply not found (the earlier behaviour).
         */
        private fun neutralFills(l: FloatArray, w: Int, h: Int): BooleanArray {
            val n = w * h
            var edge = BooleanArray(n)
            for (y in 1 until h - 1) for (x in 1 until w - 1) {
                val i = y * w + x
                val gx = (l[i - w + 1] + 2 * l[i + 1] + l[i + w + 1] - l[i - w - 1] - 2 * l[i - 1] - l[i + w - 1]) / 8f
                val gy = (l[i + w - 1] + 2 * l[i + w] + l[i + w + 1] - l[i - w - 1] - 2 * l[i - w] - l[i - w + 1]) / 8f
                edge[i] = sqrt(gx * gx + gy * gy) / max(l[i], 1f) > 0.022f
            }
            edge = BooleanArray(n) { i ->
                val x = i % w; val y = i / w
                var any = false
                for (dy in -1..1) for (dx in -1..1) { val xx = x + dx; val yy = y + dy; if (xx in 0 until w && yy in 0 until h && edge[yy * w + xx]) any = true }
                any
            }
            // Regions between edges (4-connected).
            val label = IntArray(n) { -1 }
            val sizes = ArrayList<Int>()
            val queue = IntArray(n)
            for (start in 0 until n) {
                if (edge[start] || label[start] >= 0) continue
                val id = sizes.size
                var head = 0; var tail = 0
                queue[tail++] = start; label[start] = id
                while (head < tail) {
                    val i = queue[head++]
                    val x = i % w; val y = i / w
                    if (x > 0 && !edge[i - 1] && label[i - 1] < 0) { label[i - 1] = id; queue[tail++] = i - 1 }
                    if (x < w - 1 && !edge[i + 1] && label[i + 1] < 0) { label[i + 1] = id; queue[tail++] = i + 1 }
                    if (y > 0 && !edge[i - w] && label[i - w] < 0) { label[i - w] = id; queue[tail++] = i - w }
                    if (y < h - 1 && !edge[i + w] && label[i + w] < 0) { label[i + w] = id; queue[tail++] = i + w }
                }
                sizes += tail
            }
            val fills = BooleanArray(n)
            if (sizes.size < 2) return fills
            val main = sizes.indices.maxBy { sizes[it] }
            val candidates = sizes.indices.filter { it != main && sizes[it] >= n * 0.0008f && sizes[it] <= n * 0.30f }.toSet()
            for (id in candidates) {
                val inside = ArrayList<Float>()
                var minX = w; var maxX = 0; var minY = h; var maxY = 0
                for (i in 0 until n) if (label[i] == id) {
                    inside += l[i]; val x = i % w; val y = i / w
                    if (x < minX) minX = x; if (x > maxX) maxX = x; if (y < minY) minY = y; if (y > maxY) maxY = y
                }
                // The paper just around it: within 4 px, not an edge, not the region itself.
                val ring = ArrayList<Float>()
                for (y in max(0, minY - 4)..min(h - 1, maxY + 4)) for (x in max(0, minX - 4)..min(w - 1, maxX + 4)) {
                    val i = y * w + x
                    if (label[i] == id || edge[i]) continue
                    var near = false
                    for (dy in -4..4) { val yy = y + dy; if (yy !in 0 until h) continue; for (dx in -4..4) { val xx = x + dx; if (xx in 0 until w && label[yy * w + xx] == id) { near = true; break } }; if (near) break }
                    if (near) ring += l[i]
                }
                if (ring.size < 10) continue
                // Touching the page edge: a fold meeting the edge, not a printed box.
                if (minX <= 1 || minY <= 1 || maxX >= w - 2 || maxY >= h - 2) continue
                if (inside.sorted()[inside.size / 2] < 0.97f * ring.sorted()[ring.size / 2]) {
                    for (i in 0 until n) if (label[i] == id) fills[i] = true
                }
            }
            // Include the edge band around each fill.
            return BooleanArray(n) { i ->
                val x = i % w; val y = i / w
                var any = false
                for (dy in -2..2) for (dx in -2..2) { val xx = x + dx; val yy = y + dy; if (xx in 0 until w && yy in 0 until h && fills[yy * w + xx]) any = true }
                any
            }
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
