# Urdu OCR: measurements and the plan to improve it

## What was measured (October 2026)

Synthetic test pages (8 lines of everyday Urdu, ~11 pt at 300 DPI) were rendered in **Nastaliq**
(Noto Nastaliq Urdu: the style of most Pakistani books, newspapers and official papers) and
**Naskh** (Noto Naskh Arabic), then degraded like phone scans: shaded paper, noise, blur, 0.8–1.6°
tilt, 25% resolution loss and JPEG compression. Character error rate (CER) after normalising
spaces and Arabic/Urdu letter variants. Script: `tools/ocr-benchmark/bench.py`.

| Setting | Nastaliq clean | Nastaliq noisy | Nastaliq very noisy | Naskh (all levels) |
|---|---|---|---|---|
| `urd` (tessdata_best), as-is, auto layout | 19.8% | 18.2% | 21.7% | 0.0–0.8% |
| `urd`, paper clean-up | 19.8% | 19.8% | 23.3% | 0.0–0.3% |
| `urd`, paper clean-up, single-block layout | 17.1% | 18.4% | 20.3% | 0.3% |
| `urd`, paper clean-up, 400 DPI | 22.0% | 17.9% | 20.9% | 0.0% |
| `urd` tessdata_fast | 19.5% | 18.7% | 23.0% | 0.0–0.3% |
| `script/Arabic` | 36.6% | 33.9% | 40.1% | 0.0–0.5% |
| **`urd+eng` (what "English + Urdu" used to do)** | **58.5%** | **49.1%** | **49.1%** | 1.6–3.5% |

### Conclusions
1. **Naskh Urdu is effectively solved** (<1% errors) on-device.
2. **Nastaliq is the problem**: about 1 character in 5 is wrong whatever the pre-processing,
   resolution or layout mode. This is a limit of Tesseract's `urd` model, which was trained mostly
   on Naskh-like text. That matches what you saw on your scanned PDFs.
3. Combining `urd+eng` in one Tesseract run made Urdu **2–3× worse**. **Fixed in v0.2**: mixed
   pages now read Urdu with `urd` alone and take English lines from ML Kit (`HybridOcrEngine`).
4. Image clean-up doesn't help Tesseract (it binarises internally) and was slightly worse, so
   **v0.2 sends Urdu pages to Tesseract as straightened greyscale**; the clean-up is kept for
   English (ML Kit) and for the visible scan filters.
5. Higher resolution helps a little on noisy pages; it stays as the "Accurate mode" setting.

## Fine-tuned model (v0.9, October 2026)

`app/src/main/assets/tessdata/urd.traineddata` is now a fine-tune of tessdata_best `urd`, made with
[`tools/ocr-train`](../tools/ocr-train/README.md):

1. **Round 1** (160,000 iterations, about 4 hours on 4 CPU cores): 40,000 synthetic lines from Urdu
   Wikipedia in eight Nastaliq fonts (Jameel Noori, AlQalam Taj, Mehr, Emad, Gulzar, Noto Nastaliq).
   Each line is damaged like a scan, phone photo, photocopy or low-resolution image.
2. **Round 2** (40,000 iterations, about 1 hour), which mixes three sources:
   * 301 real book lines from 14 user-supplied pages, each in 25 augmented variants;
   * 12,000 Naskh lines, because round 1 had made Naskh pages worse;
   * 16,000 lines from round 1.
3. **Dictionary**: 120,000 Urdu words from Wikipedia, plus the punctuation and number patterns of `urd`.

Results on real scanned book pages. The test set is 156 lines from six pages that were never used
for training: a novel, old calligraphy, a faint grey Naskh page, a Q&A guide, a typewriter-style
Naskh book and a blurred page.

| Model | Character error | Word error |
|---|---|---|
| tessdata_best `urd` (before) | 39.6% | 81.1% |
| Round 1 + dictionary | 28.4% | 70.7% |
| **Round 2 + dictionary (shipped)** | **18.9%** | **49.6%** |

The 14 training pages went from 37.5% to 7.5% character error. They were seen in training, so
that figure is optimistic. Clean modern pages now reach 3–6% character error. Old hand-written
calligraphy (katib) pages are still at about 34–45%, because there is almost no data like them yet.
Speed is about 1.9 s per page on one desktop CPU core.

**What limits it:** a sentence-long line has about 78 characters. Even 1% character error leaves
fewer than half the lines fully correct. More real, varied, checked lines are the main lever: the
plan is about 10,000 lines from 50–100 books. A larger CNN recogniser trained on GPU (UTRNet-style)
is the next step beyond Tesseract.

## Round 3 (v0.10, October 2026)

Round 3 adds batch 02: 36 more pages from about 14 books, with 580 transcribed lines. Training
starts from round 2 and runs 60,000 iterations, about 3.5 hours on 4 CPU cores. It uses:

* 707 real lines × 30 augmentations;
* 6,000 Naskh lines;
* 10,000 synthetic Nastaliq lines.

Test lines are held out by book and by page:

| Held-out lines | v0.9 (round 2) | **v0.10 (round 3)** |
|---|---|---|
| 6 pages of books never trained on (83 lines) | 30.5% / 70.3% | **21.3% / 52.8%** |
| Unseen pages of trained books (91 lines) | 21.2% / 51.1% | **15.1% / 39.3%** |
| Batch 01 test pages (156 lines) | 18.9% / 49.6% | **17.0% / 46.2%** |

Each cell is character error / word error. Intermediate checkpoints (14,700 and 25,100 iterations)
were worse than the final model on every set.

## Round 4 (v0.11, October 2026)

Round 4 adds batch 03: 57 pages from about 12 books, with 1,156 transcribed lines (page c26 repeats
c22 and is left out). Training starts from round 3 and uses:

* 907 new real lines × 30 augmentations;
* everything from round 3: 707 earlier real lines × 30, 6,000 Naskh and 10,000 synthetic Nastaliq lines.

In total that is 64,420 lines. Training ran 80,000 iterations, about 7 hours on 4 CPU cores.
Checkpoints were tested at 42,000, 66,900 and 80,000 iterations. **The 42,000 checkpoint was best**;
longer training made unseen books slightly worse.

| Held-out lines | v0.10 (round 3) | **v0.11 (round 4)** |
|---|---|---|
| Batch 03, 4 pages of books never trained on (81 lines) | 15.0% / 37.2% | **13.9% / 34.5%** |
| Batch 03, unseen pages of trained books (111 lines) | 5.6% / 18.4% | **4.5% / 14.6%** |
| Batch 02, 6 pages of books never trained on (83 lines) | 21.3% / 52.8% | **20.2% / 49.5%** |
| Batch 02, unseen pages of trained books (91 lines) | 15.1% / 39.3% | **14.4% / 36.9%** |
| Batch 01 test pages (156 lines) | 17.0% / 46.2% | **16.7% / 44.3%** |

Each cell is character error / word error.

## How to make Nastaliq accurate (recommendation)

Yes, a separate training setup is possible, and this cloud environment already has the
Tesseract training tools (`text2image`, `lstmtraining`, `combine_tessdata`) installed.

### Option A – fine-tune Tesseract's `urd` model on Nastaliq (recommended first step)
* **Data**: (1) synthetic line images from a large Urdu text corpus (news, books, government
  notices) rendered with several Nastaliq fonts (Noto Nastaliq Urdu, Jameel Noori Nastaleeq,
  Alvi Nastaleeq, Mehr Nastaliq; check each font's licence) with the same degradations as the
  benchmark; (2) a few hundred **real scanned lines** from your own documents with typed
  ground truth – real data matters most.
* **Training**: `lstmtraining --continue_from urd.lstm` (fine-tuning, not from scratch), roughly
  50k–200k iterations on CPU: hours to a day. Evaluate on a held-out set of *real* scans.
* **Result**: a new `urd.traineddata` dropped into `app/src/main/assets/tessdata/`; no app code
  changes. Published fine-tunes of this kind report large CER reductions on printed Nastaliq,
  but the real gain must be measured on your documents.

### Option B – a modern Nastaliq recogniser (best accuracy, more work)
* Research models such as **UTRNet** (CNN + BiLSTM + CTC, ICDAR 2023) report a few percent CER on
  printed Nastaliq lines. Lines would come from Tesseract's layout analysis, then each line is
  recognised by the model running with TensorFlow Lite / ONNX Runtime on the phone.
* Check the licence first (some research checkpoints are non-commercial); otherwise train an
  equivalent model on the data from option A. Adds roughly 10–30 MB to the APK.

### Option C – on-device generative models (watch, don't depend on)
* Gemini Nano with image input runs only on recent flagship phones, so it can't be the main path.

### What you can do right now for better results
* Scan with the **Scan** tab (sharp, flat pages) or at least 300 DPI.
* Choose **Urdu** (not English + Urdu) for Urdu-only documents.
* Keep **Accurate mode** on in Settings.
* Use the **reader's Edit mode** to correct highlighted (uncertain) words before saving.
