"""Whole-page test, the way the app reads a scan: Tesseract finds the lines itself (--psm 3).

Pages of 12 lines each are set in a font, right-aligned like a book, with text from Wikipedia
articles never used for training. Each page is then lightly scanned (blur, noise, JPEG, a
slight tilt). It reports CER and WER per font for each model.

  python3 eval_pages.py TESSDATA_DIR LANG [TESSDATA_DIR LANG ...]
"""
import os, random, subprocess, sys, tempfile
import numpy as np, cv2
from PIL import Image, ImageDraw, ImageFont
from rapidfuzz.distance import Levenshtein

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_lines import WORK, text_lines
from eval_lines import clean

FONTS = {"Jameel Noori": "jameel-noori.ttf", "Faiz (unseen)": "faiz.ttf", "Noto Nastaliq": "NotoNastaliqUrdu-Regular.ttf"}
PAGES, LINES = 4, 12


def page(lines, font_file, rng):
    font = ImageFont.truetype(os.path.join(WORK, "fonts", font_file), 44, layout_engine=ImageFont.Layout.RAQM)
    W, margin, lh = 2480, 160, 120
    img = Image.new("L", (W, margin * 2 + lh * len(lines)), 255); d = ImageDraw.Draw(img)
    for i, line in enumerate(lines):
        x0, _, x1, _ = d.textbbox((0, 0), line, font=font, direction="rtl", language="ur")
        d.text((W - margin - (x1 - x0) - x0, margin + i * lh), line, font=font, fill=25, direction="rtl", language="ur")
    a = np.asarray(img, np.float32) / 255 * 0.92
    h, w = a.shape
    a = cv2.warpAffine(a, cv2.getRotationMatrix2D((w / 2, h / 2), rng.uniform(-0.6, 0.6), 1), (w, h), borderValue=0.92)
    a = cv2.GaussianBlur(a, (0, 0), 0.8) + np.random.default_rng(rng.randint(0, 99999)).normal(0, 0.02, a.shape)
    a = np.clip(a * 255, 0, 255).astype(np.uint8)
    _, enc = cv2.imencode(".jpg", a, [cv2.IMWRITE_JPEG_QUALITY, 75])
    return cv2.imdecode(enc, 0)


def main():
    pairs = list(zip(sys.argv[1::2], sys.argv[2::2]))
    rng = random.Random(5)
    text = text_lines((193000, 201000), rng, PAGES * LINES * len(FONTS) * 2)
    text = [t for t in text if 25 <= len(t) <= 60]  # book-width lines
    k = 0
    with tempfile.TemporaryDirectory() as tmp:
        for name, font in FONTS.items():
            pages = []
            for _ in range(PAGES):
                lines = text[k:k + LINES]; k += LINES
                path = os.path.join(tmp, f"p{k}.png"); cv2.imwrite(path, page(lines, font, rng))
                pages.append((path, " ".join(lines)))
            for tessdata, lang in pairs:
                ce = cn = we = wn = 0
                for path, truth in pages:
                    out = subprocess.run(["tesseract", path, "-", "--tessdata-dir", tessdata, "-l", lang, "--psm", "3"],
                                         capture_output=True, text=True).stdout
                    ref, hyp = clean(truth), clean(out)
                    ce += Levenshtein.distance(ref, hyp); cn += len(ref)
                    we += Levenshtein.distance(ref.split(), hyp.split()); wn += len(ref.split())
                print(f"{name:14s} {lang:6s} CER {ce / cn * 100:5.1f}%  WER {we / wn * 100:5.1f}%", flush=True)


if __name__ == "__main__":
    main()
