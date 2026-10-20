"""Synthetic Nastaliq text lines for fine-tuning Tesseract's Urdu model.

Text comes from Urdu Wikipedia (work/urwiki.parquet), normalised to the letter forms used in
Urdu books (ی ک ہ instead of the Arabic ي ك ه). Each line is rendered right-to-left with
HarfBuzz/Raqm in one of the Nastaliq fonts in work/fonts, then damaged like a real page:
scanner blur and JPEG, phone-photo shading and tilt, photocopy (thick or thin strokes, specks),
low resolution. Writes NAME.png + NAME.gt.txt pairs, the layout tesstrain expects.

  python3 make_lines.py OUT_DIR COUNT --fonts a.ttf,b.ttf --articles 0:150000 --seed 1
"""
import argparse, io, os, random, re, unicodedata
import numpy as np, cv2
import pyarrow.parquet as pq
from fontTools.ttLib import TTFont
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
WORK = os.path.join(HERE, "work")

# Arabic code points that Urdu text writes differently.
MAP = str.maketrans({"ي": "ی", "ى": "ی", "ك": "ک", "ه": "ہ", "ۀ": "ۂ", "٫": ".", "٬": "،", "ـ": None,
                     "‏": None, "‎": None, "‪": None, "‫": None, "‬": None,
                     "​": None, "﻿": None})
AERAB = re.compile("[ً-ْٰ]")   # vowel marks: rare in books, kept on a few lines
URDU = re.compile("[؀-ۿ]")
ALLOWED = set("ءآأؤإئابةتثجحخدذرزسشصضطظعغفقلمنوىئًٌٍَُِّْٰپچژکگںھہۂۃیےۓٹڈڑ"
              "۰۱۲۳۴۵۶۷۸۹0123456789 ،؛؟۔!.:()\"'-/%“”[]")


def normalise(s):
    s = unicodedata.normalize("NFC", s).translate(MAP)
    return re.sub(r"\s+", " ", s).strip()


def text_lines(articles, rng, want):
    """Chunks of 3-12 words from sentences, Urdu-only, each line used once."""
    table = pq.read_table(os.path.join(WORK, "urwiki.parquet"), columns=["text"])
    lo, hi = articles
    order = list(range(lo, min(hi, table.num_rows)))
    rng.shuffle(order)
    seen, out = set(), []
    for k in order:
        text = table.column("text")[k].as_py()
        if len(text) < 2500:
            continue  # short articles are mostly bot-made stubs (towns, species) in the same words
        taken = 0
        for para in text.split("\n"):
            para = normalise(para)
            if len(para) < 60 or taken >= 30:
                continue  # headings, lists; and no more than 30 lines from one article
            if len(URDU.findall(para)) < 0.7 * max(1, len(para.replace(" ", ""))):
                continue  # mostly English, numbers or tables
            words = para.split(" ")
            i = 0
            while i < len(words):
                n = rng.randint(3, 12)
                line = " ".join(words[i:i + n]); i += n
                key = re.sub("[0-9۰-۹]", "", line)
                if len(line) < 8 or not set(AERAB.sub("", line)) <= ALLOWED or key in seen:
                    continue
                seen.add(key); taken += 1
                out.append(line if rng.random() < 0.15 else AERAB.sub("", line))
                if len(out) >= want:
                    return out
    return out


def render(line, font_path, size, rng):
    font = ImageFont.truetype(font_path, size, layout_engine=ImageFont.Layout.RAQM)
    d = ImageDraw.Draw(Image.new("L", (4, 4)))
    x0, y0, x1, y1 = d.textbbox((0, 0), line, font=font, direction="rtl", language="ur")
    pad_x, pad_y = rng.randint(8, 40), rng.randint(int(size * 0.15), int(size * 0.5))
    img = Image.new("L", (x1 - x0 + 2 * pad_x, y1 - y0 + 2 * pad_y), 255)
    ImageDraw.Draw(img).text((pad_x - x0, pad_y - y0), line, font=font, fill=rng.randint(0, 50),
                             direction="rtl", language="ur")
    return np.asarray(img, np.float32) / 255


def damage(a, rng):
    """One of: clean print, scanner, phone photo, photocopy, low resolution."""
    h, w = a.shape
    kind = rng.choices(["clean", "scan", "photo", "copy", "lowres"], [1, 3, 3, 2, 2])[0]
    paper = rng.uniform(0.80, 1.0)
    a = a * paper  # paper from white to light grey
    if kind in ("photo", "scan"):
        yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
        grad = 1 - rng.uniform(0, 0.25) * (xx / w if rng.random() < 0.5 else 1 - xx / w)
        a = a * grad
    if kind == "copy":
        k = np.ones((2, 2), np.uint8)
        a = cv2.erode(a, k) if rng.random() < 0.5 else cv2.dilate(a, k)
        a = np.where(a < rng.uniform(0.45, 0.7), 0.08, 0.95).astype(np.float32)
        specks = rng.random() < 0.5
        if specks:
            m = np.random.default_rng(rng.randint(0, 1 << 30)).random(a.shape) < 0.002
            a[m] = 0.1
    if kind in ("photo", "scan", "lowres"):
        a = cv2.GaussianBlur(a, (0, 0), rng.uniform(0.3, 1.3))
    if kind == "photo" and rng.random() < 0.7:
        ang = rng.uniform(-1.2, 1.2)
        M = cv2.getRotationMatrix2D((w / 2, h / 2), ang, 1)
        a = cv2.warpAffine(a, M, (w, h), borderValue=float(np.median(a)))
    if kind == "lowres":
        s = rng.uniform(0.4, 0.7)
        small = cv2.resize(a, (max(8, int(w * s)), max(8, int(h * s))), interpolation=cv2.INTER_AREA)
        a = cv2.resize(small, (w, h), interpolation=cv2.INTER_CUBIC)
    if kind != "clean":
        a = a + np.random.default_rng(rng.randint(0, 1 << 30)).normal(0, rng.uniform(0.005, 0.04), a.shape)
    a = np.clip(a * 255, 0, 255).astype(np.uint8)
    if kind in ("scan", "photo", "lowres") and rng.random() < 0.8:
        _, enc = cv2.imencode(".jpg", a, [cv2.IMWRITE_JPEG_QUALITY, rng.randint(35, 90)])
        a = cv2.imdecode(enc, 0)
    return a, kind


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("out"); ap.add_argument("count", type=int)
    ap.add_argument("--fonts", required=True, help="comma-separated font files in work/fonts")
    ap.add_argument("--articles", default="0:150000", help="article range (train and test use different ranges)")
    ap.add_argument("--seed", type=int, default=1); ap.add_argument("--prefix", default="l")
    args = ap.parse_args()
    rng = random.Random(args.seed)
    os.makedirs(args.out, exist_ok=True)
    fonts = [os.path.join(WORK, "fonts", f) for f in args.fonts.split(",")]
    # A font without a glyph draws a box, which would teach the model that a box is "(".
    cmaps = {f: set(TTFont(f, fontNumber=0).getBestCmap()) for f in fonts}
    lines = text_lines(tuple(int(v) for v in args.articles.split(":")), rng, args.count)
    for i, line in enumerate(lines):
        need = {ord(c) for c in line if c != " "}
        usable = [f for f in fonts[i % len(fonts):] + fonts[:i % len(fonts)] if need <= cmaps[f]]
        if not usable: continue
        font = usable[0]
        a, kind = damage(render(line, font, rng.randint(28, 60), rng), rng)
        name = f"{args.prefix}{i:06d}"
        cv2.imwrite(os.path.join(args.out, name + ".png"), a)
        with open(os.path.join(args.out, name + ".gt.txt"), "w", encoding="utf-8") as f:
            f.write(line + "\n")
    print(f"{len(lines)} lines in {args.out}")


if __name__ == "__main__":
    main()
