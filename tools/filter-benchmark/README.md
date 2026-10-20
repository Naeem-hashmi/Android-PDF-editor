# Scan filter benchmark

`bench.py` makes synthetic phone photos of printed A4 pages and scores each clean-up filter. The photos have warm grey paper, uneven room light, a soft hand shadow, blur, sensor noise and JPEG compression. The scores are:

| Metric | Meaning |
|---|---|
| CER | Tesseract character error rate on the text block |
| paper white | share of bare-paper pixels that come out pure white |
| ink | mean grey of text strokes (0 = black) |
| photo err | how far a printed photo on the page drifts from the original print |

```bash
pip install numpy opencv-python-headless pillow scikit-image rapidfuzz   # plus the tesseract binary
python3 bench.py                                  # Python prototypes, writes out/
./gradlew :app:testDebugUnitTest --tests '*FilterBenchmarkTest*'   # app filters on the same photos
python3 bench.py --score-kotlin                   # scores the app's output
```

## Handwriting (v0.8): `handwriting_bench.py`

A ruled notebook page (blue lines, red margin) is handwritten in six inks: black gel pen, blue ballpoint, pencil, light pencil, very faint grainy pencil and a thin fine-liner. The handwriting fonts are Caveat and Indie Flower (SIL OFL, in `fonts/`). It is photographed creased and crumpled like the other pages. Per ink, **kept** is the share of stroke centres that keep at least 40% of their original contrast; **x** is the stroke darkness relative to the original. The page also measures dots ("i", periods, decimals), ruled lines, white paper and false ink.

```bash
python3 handwriting_bench.py                      # prototypes
./gradlew :app:testDebugUnitTest --tests '*FilterBenchmarkTest*'
python3 handwriting_bench.py --score-kotlin       # the app's filters
```

**What was wrong.** The text tone turns everything at least 90% as bright as the paper into white. Light and faint pencil sit right at that level, so they faded or vanished. Black & white's threshold dropped them completely.

**Fix: faint-stroke recovery** (`FaintStrokes.kt`), following the document binarization contest (H-DIBCO) winners and work on enhancing degraded handwriting. The steps are: estimate the background at stroke scale, compensate for it, then intensify the contrast.

1. **Local background**: a max filter a little wider than a pen stroke (0.4% of the width). Each stroke is measured against the paper right beside it, so creases and leftover shadow cancel out.
2. **Noise-based hysteresis**: the paper's own noise σ (median absolute deviation) sets the thresholds. A trace is kept when it reaches 5σ (at least 6% darker than the paper) somewhere, and it is followed down to 2σ (at least 2.5%). Broken pencil is followed; isolated grain is not. The floors matter on clean digital pages, which have almost no noise: without them, JPEG ringing around text was picked up.
3. **Per-stroke gain**: each stroke is scaled by a gain set from its own peak darkness, up to 4×. A 10% trace becomes about 45%, keeping its anti-aliased shape. Strokes peaking above 45–60% darkness (print, pen) are not touched at all. Even gain 1 darkened their soft edges, which made text bolder and PDFs 40% larger.
4. **Not on ruled lines**: horizontal or vertical runs longer than 4% of the width are rules, margins or table lines and are not boosted. A colour test was tried first, but phone JPEGs keep colour at half resolution, so thin blue lines look grey. It leaked and drew dark "underlines" where lines touched letters.

The boost is a minimum darkness. Clean color, Bright color and Clean grey (and so Grey paper) darken a faint stroke to at least that level and keep its hue. Bold text and Black & white apply it before their tone and threshold. A second fix: a fold meeting the page edge was taken for a grey printed box and left as a grey stripe. Printed-fill regions touching the page border are now ignored.

App (Kotlin), **kept** for faint pencil / light pencil, crumpled notebook:

| Filter | v0.7 | v0.8 |
|---|---|---|
| Clean color | 66% (x0.55) / 95% (x0.89) | **99% (x2.86) / 100% (x2.42)** |
| Grey paper | 60% / 93% | **99% / 100%** |
| Bold text | 95% (x1.42) / 100% | **100% (x5.48) / 100%** |
| Black & white | **4%** / 52% | **94% / 99%** |
| Dots kept (B&W) | 86% | **98%** |

Black gel, blue ballpoint and the thin pen stay at 100% in every filter. Ruled lines stay as before (Clean color x0.79; Black & white drops them). The paper stays 99.9–100% white and false ink stays at or below 0.08%. On the visual page, print fidelity is unchanged: pale header dE 6.0, grey box 1.7, coloured text 12–14, CER 0%. Small-print SSIM is 0.92–0.93, the same as v0.7's app output. The faint printed pencil note gets darker (grey 116 against 138).

Cost: about 1.2 s more per 2250 × 3000 page on the desktop JVM (Clean color 4.1 s, Black & white 2.9 s in `LargeBatchTest`). PDF size per page is unchanged. The square max filter now uses van Herk / Gil-Werman, three comparisons per pixel for any radius.

## Print fidelity (v0.7): pale fills, highlighter, coloured and small text

The test page also carries print that cleaning must not damage: a pale-blue table header, a light-grey box with text, yellow highlighter over text, blue, green and red printed text, and small black print. Each is compared with the original by CIEDE2000; the small print also by SSIM.

**What was wrong.** The v0.6 crease map trusted any area up to 16–26% darker than its surroundings. A pale fill is exactly that, so the paper estimate followed the pale header and the grey box, and they came out white.

**Fixes:**

* **Tint gate.** Creases keep the paper's tint; coloured fills don't. The crease map is not trusted where the colour differs from the paper by more than 3–6%.
* **Neutral printed fills.** On the ink-free page at 768 px, regions enclosed by steep edges (a printed edge is about 2× steeper than a normal crease) that are at least 3% darker than the paper around them are content, not paper, and keep their own tone. When heavy creases break a box's edges, it is not found and is treated as before.
* **Colour clamp.** The app clamped sharpened brightness before adding colour back, which drained colour from dark coloured strokes. Only final channels are clamped now.

| Clean color (app), creased page | v0.6 | v0.7 |
|---|---|---|
| Pale-blue header dE | 9.8 | **6.0** |
| Light-grey box dE | 4.8 (became white) | **1.7** |
| Highlighter dE | 3.7 | 4.0 |
| Photos dE | 5.0 | **4.7** |
| Crease (0 = flat) | 0.00 | 0.00 |

Coloured text stays at about 12–14 dE (the untouched photo is about 17). That residue is camera blur mixing thin strokes with paper. A hue-preserving tone curve was tested and measured worse (15–19), so per-channel tone stays.

## Flat paper (v0.6): creases and the new filters

v0.6 is about flat paper and clear text, not OCR. `visual_bench.py` also runs a **heavily crumpled** copy of the page (2.5× the folds), and measures:

* **crease**: brightness changes left on bare paper at a 5 mm scale (0 = perfectly flat);
* **paper**: paper level and unevenness;
* **faint**: how dark a faint pencil note (grey 150) ends up.

**Two-scale paper map.** The coarse map (256 px) cannot follow sharp folds. A fine map (768 px, ink removed by a small max filter) is trusted only where it stays within 16% of the coarse map, fading out by 26%. Creases move the paper's brightness a little, while headings, photos and ink are far darker and are ignored. The parameters won a sweep over map size (768 / 1024), trust range (8–26%) and max-filter size (5 / 7), scored on crease and white paper with no loss of ink darkness.

| App filter (Kotlin), crumpled page | Page SSIM | Paper | White | Crease | Ink | Faint pencil |
|---|---|---|---|---|---|---|
| Untouched photo | 0.806 | 190 | 2% | 3.51 | 59 | 147 |
| v0.5 Clean color | 0.928 | 255 | 96.4% | 1.01 | 10 | 152 |
| **v0.6 Clean color** | **0.958** | 255 | **100%** | **0.03** | 13 | 153 |
| **v0.6 Bright color** (new) | 0.955 | 255 | 99.9% | 0.04 | **10** | 138 |
| **v0.6 Clean grey** | 0.956 | 255 | 100% | 0.02 | 10 | 153 |
| **v0.6 Grey paper** (new) | 0.950 | **224 (even grey)** | n/a | 0.02 | 9 | 135 |
| **v0.6 Bold text** (new) | 0.917 | 255 | 99.9% | 0.08 | **2** | **46** |
| **v0.6 Black & white** | 0.937 | 255 | 100% | 0.00 | 2 | 55 |
| v0.5 Auto enhance | 0.897 | 251 | 88.1% | 2.15 | 46 | 165 |
| **v0.6 Auto enhance** | **0.932** | 251 | **98.8%** | **1.10** | 49 | 166 |

Bold text deliberately turns faint pencil (147) into dark, readable strokes (46) and thickens text a little; that lowers SSIM against the thin original but is the point of the filter. Grey paper's "white" share is not applicable: its paper is an even 224 by design.

Speed: on a 2200 × 3000 photo, each filter takes 2.6–4.6 s in the JVM test (`FilterBenchmarkTest.filterTimings`). The paper map is about 0.9 s of that.

## Visual benchmark (v0.5): `visual_bench.py`

A research-report page with a **colour portrait** (NASA's public-domain astronaut photo), a food photo, colour boxes, a blue pen signature and text. It is photographed with warm paper, uneven light, a hand shadow, **paper creases**, blur, noise and JPEG. Every output is compared with the original digital page:

* **SSIM**: structural similarity, the standard perceptual quality score; 1 = identical.
* **photo dE**: CIEDE2000 colour difference inside the photos; under about 3 is hardly visible, over 10 is obvious.
* **photo SSIM**: detail kept in the face photo.

| App filter (Kotlin) | Page SSIM | Photo dE | Face SSIM | Paper white | Paper unevenness | Text CER |
|---|---|---|---|---|---|---|
| Untouched photo | 0.826 | 7.9 | 0.865 | 0% | 25.5 | 26% |
| v0.4 Clean color | 0.931 | 10.7 | 0.680 | 100% | 0.1 | 0% |
| **v0.5 Clean color** | **0.959** | **4.5** | **0.837** | 100% | 0.2 | 0% |
| v0.4 Black & white | 0.867 | 24.2 | 0.531 | 100% | 0.0 | 0% |
| **v0.5 Black & white** | **0.939** | 16.8* | **0.832** | 100% | 0.0 | 0% |
| v0.4 Auto enhance | 0.743 | 4.4 | 0.847 | 21% | 9.4 | 0% |
| **v0.5 Auto enhance** | **0.942** | 4.9 | **0.860** | 99% | 1.5 | 0% |

\* Black & white and Clean grey are grey by design, so their colour difference is high. Their pictures now stay as smooth greyscale instead of breaking into black and white specks.

v0.4 applied one hard contrast curve to the whole page: photos lost their shadows and faces turned harsh. v0.5 finds **pictures** and treats them separately.

## Text benchmark: `bench.py` (text page with a grey photo, 4 shots)

| App filter (Kotlin) | CER | Paper white | Printed-photo error |
|---|---|---|---|
| Untouched photo | 23% | 0% | 23 |
| v0.3 Clean paper | 7.2% | 94% | 9 |
| v0.4 Clean color | 0.0% | 100% | 48 |
| **v0.5 Clean color** | **0.0%** | 99.8% | **8.6** |
| **v0.5 Black & white** | **0.0%** | 100% | **8.6** |

Earlier notes quoted 22% CER for v0.3. That figure came from `difflib`, which mis-aligns long repetitive text. CER is now a true Levenshtein distance; with it, v0.3 measures 7.2%.

## How the v0.5 filters work

1. **Paper map** (as in v0.4): the bare-paper colour under every pixel, which removes shadows, light and tint.
2. **Picture map** (new):
   * Shrink the photo by keeping each cell's *brightest* pixel. A text block always contains bare paper, so text vanishes; a cell inside a photo keeps the photo's colour.
   * What is still clearly darker or more colourful than the paper is a picture or filled area.
   * Areas under about 5 mm are dropped, and enclosed holes are filled (a white cup or a sky).
   * The edge is feathered inwards, so the paper beside a picture stays pure white.
3. **Clean color / grey:**
   * text and paper: tone curve (paper white, ink black);
   * pictures: light correction only, with soft highlight roll-off and midtones a touch deeper (gamma 1.1, the best dE and SSIM in a parameter sweep);
   * luminance sharpening, gentler inside pictures (no halos on faces).
4. **Black & white:** text gets the Sauvola threshold below. Pictures, grown by one step for clean edges, are blended in as Clean grey.
5. **Auto enhance:**
   * light fully corrected;
   * levels from the 0.5th percentile, gamma 1.12;
   * a soft white knee (creases and grain fade, nothing clips);
   * a faint trace of the paper's own tone, and colour ×1.12.

Research behind the split: [Bako et al., "Removing Shadows from Images of Documents" (ACCV 2016)](https://web.ece.ucsb.edu/~psen/Papers/ACCV16_RemovingShadows.pdf) (constant paper colour, shading map); [Li et al., patch-based CNN (2019)](https://arxiv.org/pdf/1909.09470) (illumination correction that keeps colour illustrations); [Readdle, "Scanner Pro shadow removal"](https://readdle.com/blog/scanner-pro-shadow) (shadows and coloured areas look alike, so they must be told apart).

## Black & white text and recommendation details (from v0.4)

1. **Paper map** (about 256 px wide):
   * A small max filter and a median remove ink.
   * Paper pixels must pass three tests:
     * they are not very dark compared with the page around them;
     * they have the page's tint (shadows keep the tint, photos usually don't);
     * they are not inside an area with a **sharp** border (printed content has crisp edges, shadows have soft ones).
   * The paper colour is interpolated from paper pixels only, by normalized convolution.
2. **Clean color / grey:**
   * divide by the paper map;
   * tone curve: anything at least 90% as bright as paper becomes white, ink is stretched to black, gamma 1.25;
   * colour boost ×1.3;
   * unsharp mask on luminance.
3. **Black & white text:**
   * flatten, denoise (σ 0.8) and sharpen;
   * threshold: Sauvola (k = 0.2, window = width/60), clamped to 0.40–0.80 so bright paper is never ink;
   * a 1-px anti-aliased edge, then removal of isolated specks.
4. **Recommendation:**
   * colored ink or pictures → Clean color;
   * grey pictures → Clean grey;
   * plain text → Black & white text.

Background reading: [illumination normalization by division, JUCS 2019](https://www.jucs.org/jucs_25_6/fast_binarization_of_unevenly/jucs_25_06_0627_0646_michalak.pdf); [Otsu vs Sauvola on documents, SJI 2025](https://journal.unnes.ac.id/journals/sji/article/view/40245).
