# Fine-tuning Tesseract for printed Nastaliq Urdu

The app reads Urdu with Tesseract's `urd` model (tessdata_best), which was trained mostly on
Naskh-style text. On Nastaliq — the style of most Pakistani books — it gets about a third of the
characters and three quarters of the words wrong. This folder fine-tunes that model on Nastaliq
lines. The result is a drop-in `urd.traineddata` for `app/src/main/assets/tessdata/`.

## Pipeline

| Step | What it does |
|---|---|
| `work/fonts/` | Nastaliq fonts, used only to render training images. They are not stored in git and not shipped in the app. Jameel Noori Nastaleeq, AlQalam Taj, Mehr, Emad, Faiz Lahori and Nafees come from the [urdu-fonts](https://www.npmjs.com/package/urdu-fonts) CDN packages; Gulzar from Google Fonts; Noto Nastaliq Urdu from the system. |
| `work/urwiki.parquet` | Urdu Wikipedia ([wikimedia/wikipedia](https://huggingface.co/datasets/wikimedia/wikipedia) `20231101.ur`). |
| `make_lines.py` | Builds text lines of 3–12 words from long human-written articles; stub articles, headings and repeats are skipped. It normalises letters to Urdu forms (ی ک ہ) and renders each line right-to-left. Each line then gets one kind of damage: clean, scanner, phone photo, photocopy or low resolution. |
| `train.sh lists` | Uses tesstrain (`LANG_TYPE=RTL`, `PSM=13`) to turn line images into `.lstmf` files, with 3% kept for evaluation. |
| `train.sh training N` | Fine-tunes from `urd` with `lstmtraining --continue_from`. New characters are added: `،` (the Urdu comma, missing from `urd`) and `%`. Training resumes from the last checkpoint. |
| `eval_lines.py` | Measures character and word error rate on held-out lines. Both sides are normalised, ignoring vowel marks and spaces. |

## Data used

* **Training:** 40,000 lines from Wikipedia articles 0–168,000, in Jameel Noori, AlQalam Taj, Mehr, Emad, Gulzar and Noto Nastaliq (regular and bold).
* **Test sets** (text from articles never used for training):
  * `test_seen`: 600 lines in the training fonts;
  * `test_faiz`: 600 lines in **Faiz Lahori Nastaliq**, a Noori-style font the model never sees;
  * `test_nafees`: 600 lines in **Nafees Nastaleeq**, also never seen.

## Results

See [`docs/URDU_OCR.md`](../../docs/URDU_OCR.md). Real-page tools:

* `segment_lines.py`: cuts page images into lines and writes an overview image for checking.
* `augment_real.py`: makes 25 scan-like variants of every transcribed line.
* `eval_real.py`: per-page character and word error on the transcribed real lines.
* `keep_training.sh`: resumes training from the last checkpoint after any interruption. `ROUND=2` selects the second round.

Transcriptions live in `work/real/gt/pNN.txt`, one `NN<TAB>text` row per cut line; `SKIP` marks a non-text row. The page images and transcriptions are the user's own data, so they are kept out of git.

## Reproduce

```bash
pip install numpy opencv-python-headless pillow pyarrow fonttools brotli rapidfuzz python-bidi
# fonts and Wikipedia as listed above into work/fonts and work/urwiki.parquet;
# tesstrain cloned into work/tesstrain, its langdata into work/tesstrain/data/langdata;
# tessdata_best urd.traineddata into work/tessdata/
python3 make_lines.py work/data/gt 10000 --fonts jameel-noori.ttf,... --articles 0:42000 --seed 11 --prefix a
sh train.sh lists
sh train.sh training 20000
sh train.sh traineddata
python3 eval_lines.py work/tesstrain/data/urdn/tessdata_best urdn_... work/data/test_seen work/data/test_faiz work/data/test_nafees
```

The synthetic lines teach the model the Nastaliq letter shapes. Real scanned lines with typed text are what close the remaining gap; add them as more `NAME.png` + `NAME.gt.txt` pairs in `work/data/gt`.
