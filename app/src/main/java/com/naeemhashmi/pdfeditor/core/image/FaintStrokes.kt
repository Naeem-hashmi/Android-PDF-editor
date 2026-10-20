package com.naeemhashmi.pdfeditor.core.image

import android.graphics.Color
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Faint handwriting (pencil, light or skipping pen) that the paper/tone step would whiten.
 * Follows the document binarization contest (H-DIBCO) winners: estimate the background at the
 * scale of a pen stroke, compensate for it, then intensify the contrast of what is left.
 *
 * 1. Local background: a max filter a little wider than a stroke, so every stroke is measured
 *    against the paper right next to it. Creases and leftover shading cancel out.
 * 2. Stroke darkness = 1 − brightness / background, lightly smoothed.
 * 3. The paper's own noise (robust spread) sets the thresholds. Hysteresis keeps every connected
 *    trace that reaches 5σ (at least 6% darker than the paper) somewhere and follows it down to
 *    2σ (at least 2.5%), so broken pencil lines are
 *    followed but isolated grain is not.
 * 4. Each stroke is scaled by a gain set from its own peak darkness: faint strokes gain the most
 *    (a 10% trace becomes about 45%), keeping their anti-aliased shape. Strokes peaking above
 *    45–60% darkness (print, pen) are not touched, so they stay exactly as the tone curve
 *    makes them and text does not get bolder.
 * 5. Ruled lines, margins and table rules are not boosted: they are long straight runs, which
 *    handwriting never is, so notebook lines do not turn into heavy bars. (A colour test was
 *    tried first, but phone JPEGs keep colour at half resolution, so thin blue lines look grey.)
 *
 * Tuned with tools/filter-benchmark/handwriting_bench.py (gel, ballpoint, pencil, light and
 * faint grainy pencil, a thin fine-liner, on creased and crumpled ruled paper).
 */
internal object FaintStrokes {

    private const val BACKGROUND = 0.004f   // background window radius, share of the page width
    private const val SMOOTH = 0.0004f      // smoothing sigma, share of the width
    private const val PEAK = 0.002f         // radius over which a stroke's peak darkness is taken
    private const val HIGH = 5f             // seed threshold, in noise sigmas
    private const val LOW = 2f              // follow threshold, in noise sigmas
    private const val CAP = 0.85f
    private const val GAIN = 0.12f
    private const val FADE_FROM = 0.20f     // strokes darker than this get less gain...
    private const val FADE_TO = 0.45f       // ...and none from here on,
    private const val OFF = 0.60f           // and from here on no boost at all
    private const val MAX_GAIN = 4f
    private const val LINE = 0.04f          // a straight run this long (share of the width) is a rule

    /** Minimum darkness (0..1) for every pixel of a faint stroke; 0 elsewhere. */
    fun darkness(px: IntArray, w: Int, h: Int, paper: PaperMap): FloatArray {
        val n = px.size
        val l = FloatArray(n)
        paper.forEachPixel { i, pr, pg, pb, _ ->
            val c = px[i]
            val r = min(Color.red(c) / max(pr, 24f), 1.25f)
            val g = min(Color.green(c) / max(pg, 24f), 1.25f)
            val b = min(Color.blue(c) / max(pb, 24f), 1.25f)
            l[i] = 0.299f * r + 0.587f * g + 0.114f * b
        }
        val dl = localDarkness(l, w, h)
        // 3. Noise level of the paper: median and median absolute deviation.
        val med = median(dl) { it }
        val sigma = 1.4826f * median(dl) { abs(it - med) } + 1e-4f
        // Floors: a clean digital page has almost no noise, and JPEG ringing must not count as ink.
        val hi = med + max(HIGH * sigma, 0.06f)
        val lo = med + max(LOW * sigma, 0.025f)
        val keep = hysteresis(dl, w, h, lo, hi)
        // 4. Per-stroke gain from the stroke's peak darkness.
        val d0 = FloatArray(n) { i -> if (keep[i]) max(dl[i] - med, 0f) else 0f }
        val peak = PaperMap.maxFilter(d0, w, h, max(1, (w * PEAK).roundToInt()), round = false)
        // 5. Not on long straight lines.
        val ruled = longLines(dl, w, h, lo, max(20, (w * LINE).roundToInt()))
        val out = l // reuse
        for (i in 0 until n) {
            if (!keep[i] || ruled[i]) { out[i] = 0f; continue }
            val p = peak[i]
            var target = CAP * (1f - exp(-p / GAIN))
            target = p + (target - p) * ((FADE_TO - p) / (FADE_TO - FADE_FROM)).coerceIn(0f, 1f)
            val gain = (target / max(p, 1e-3f)).coerceIn(1f, MAX_GAIN)
            val soft = ((dl[i] - lo) / max(hi - lo, 1e-4f)).coerceIn(0f, 1f)
            // Dark print and pen are left to the tone curve entirely: even gain 1 would darken
            // their soft edges and make text bolder.
            val faint = ((OFF - p) / (OFF - FADE_TO)).coerceIn(0f, 1f)
            out[i] = (d0[i] * gain).coerceIn(0f, 1f) * soft * faint
        }
        return out
    }

    /** Steps 1–2: darkness against the paper right next to each pixel, lightly smoothed. */
    private fun localDarkness(l: FloatArray, w: Int, h: Int): FloatArray {
        val r = max(2, (w * BACKGROUND).roundToInt())
        val bg = Blur.gaussian(PaperMap.maxFilter(l, w, h, r, round = false), w, h, r / 2f)
        for (i in bg.indices) bg[i] = (1f - l[i] / max(max(bg[i], l[i]), 1e-3f)).coerceIn(0f, 1f)
        return Blur.gaussian(bg, w, h, max(0.6f, w * SMOOTH))
    }

    /**
     * Pixels above [lo] on a horizontal or vertical run at least [length] long, grown by one
     * pixel so the soft edges of the line go too.
     */
    private fun longLines(v: FloatArray, w: Int, h: Int, lo: Float, length: Int): BooleanArray {
        val on = BooleanArray(v.size)
        fun scan(count: Int, size: Int, at: (Int, Int) -> Int) {
            for (a in 0 until count) {
                var start = 0
                for (b in 0..size) {
                    if (b < size && v[at(a, b)] > lo) continue
                    if (b - start >= length) for (k in start until b) on[at(a, k)] = true
                    start = b + 1
                }
            }
        }
        scan(h, w) { y, x -> y * w + x }
        scan(w, h) { x, y -> y * w + x }
        return BooleanArray(v.size) { i ->
            val x = i % w; val y = i / w
            var any = false
            for (dy in -1..1) { val yy = y + dy; if (yy < 0 || yy >= h) continue; for (dx in -1..1) { val xx = x + dx; if (xx in 0 until w && on[yy * w + xx]) { any = true; break } }; if (any) break }
            any
        }
    }

    /** Pixels above [lo] that are connected (8-way) to a pixel above [hi]. */
    private fun hysteresis(v: FloatArray, w: Int, h: Int, lo: Float, hi: Float): BooleanArray {
        val keep = BooleanArray(v.size)
        val queue = IntArray(v.size)
        var tail = 0
        for (i in v.indices) if (v[i] > hi) { keep[i] = true; queue[tail++] = i }
        var head = 0
        while (head < tail) {
            val i = queue[head++]
            val x = i % w; val y = i / w
            for (dy in -1..1) {
                val yy = y + dy
                if (yy < 0 || yy >= h) continue
                for (dx in -1..1) {
                    val xx = x + dx
                    if (xx < 0 || xx >= w) continue
                    val j = yy * w + xx
                    if (!keep[j] && v[j] > lo) { keep[j] = true; queue[tail++] = j }
                }
            }
        }
        return keep
    }

    /** Median of f(v) over 0..1, to 1/4096. */
    private inline fun median(v: FloatArray, f: (Float) -> Float): Float {
        val hist = IntArray(4097)
        for (x in v) hist[(f(x).coerceIn(0f, 1f) * 4096f).toInt()]++
        var sum = 0
        for (k in hist.indices) { sum += hist[k]; if (sum * 2 >= v.size) return k / 4096f }
        return 1f
    }
}
