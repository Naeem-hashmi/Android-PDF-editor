# Scan filter benchmark

`bench.py` makes synthetic phone photos of printed A4 pages and scores each clean-up filter. The photos have warm grey paper, uneven room light, a soft hand shadow, blur, sensor noise and JPEG compression. The scores are:

| Metric | Meaning |
|---|---|
| CER | Tesseract character error rate on the text block |
| paper white | share of bare-paper pixels that come out pure white |
| ink | mean grey of text strokes (0 = black) |
| photo err | how far a printed photo on the page drifts from the original print |

```bash
pip install numpy opencv-python-headless pillow   # plus the tesseract binary
python3 bench.py                                  # Python prototypes, writes out/
./gradlew :app:testDebugUnitTest --tests '*FilterBenchmarkTest*'   # app filters on the same photos
python3 bench.py --score-kotlin                   # scores the app's output
```

## Results: app filters, mean of 4 pages (2 text sizes × 2 shadow strengths)

| Filter | CER | Paper white | Ink | Photo err |
|---|---|---|---|---|
| Untouched photo | 75.9% | 0% | 62 | 23 |
| v0.3 Clean paper | 21.9% | 93.6% | 66 | 9 |
| v0.3 Black & white | 22.7% | 97.7% | 0 | 116 |
| **v0.4 Clean color** | **0.0%** | 99.8% | 10 | 49* |
| **v0.4 Clean grey** | **0.0%** | 99.8% | 9 | 50* |
| **v0.4 Black & white text** | **0.0%** | 100% | 0 | 85 (by design) |
| v0.4 Auto enhance | 18.5% | 21% | 28 | 35 |

\* The printed photo is kept. The error is the intended contrast boost (blacks deeper, paper whiter), not a loss of the picture. An earlier v0.4 draft without the edge-aware step scored 120 there: it wiped the photo out.

## How the v0.4 filters work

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
