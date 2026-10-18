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
