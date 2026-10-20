"""Handwriting benchmark: does a filter keep every stroke?

A ruled notebook page (blue lines, red margin) written in black gel pen, blue ballpoint, normal,
light and very faint grainy pencil, and a thin fine-liner (open handwriting fonts Caveat and Indie Flower, SIL OFL), with dots
and decimals, photographed like visual_bench (warm paper, shadow, creases, blur, noise, JPEG).

Per ink it reports:
  kept      share of stroke pixels still clearly visible (at least 40% of the original contrast)
  contrast  stroke darkness kept, relative to the original (1.0 = same, >1 = stronger)
  dots      share of dots ("i", ".", decimals) still present
and for the page: paper white %, crease, false ink (bare paper turned visibly grey) and the ruled
lines kept."""
import os, sys
import numpy as np, cv2
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import visual_bench as vb
from visual_bench import luma
OUT = os.path.join(HERE, "out", "handwriting"); os.makedirs(OUT, exist_ok=True)
CAVEAT = os.path.join(HERE, "fonts", "caveat-latin-400-normal.woff")
INDIE = os.path.join(HERE, "fonts", "indie-flower-latin-400-normal.woff")

INKS = {  # name: (colour, font, size)
    "black gel": ((25, 25, 30), CAVEAT, 76),
    "blue ballpoint": ((40, 62, 160), CAVEAT, 72),
    "pencil": ((120, 120, 126), INDIE, 58),
    "light pencil": ((160, 160, 165), INDIE, 58),
    "faint pencil": ((192, 192, 198), INDIE, 58),
    "thin pen": ((30, 30, 40), CAVEAT, 46),
}
GRAINY = {"pencil", "light pencil", "faint pencil"}  # graphite leaves broken, uneven strokes
LINES = ["Assignment 3: notes from the workshop, x = 2.5 and y = 3.14",
         "Remember: submit before Friday. Write roll no. 0123456 on top.",
         "Questions i, ii and iii are compulsory; iv is optional...",
         "The quick brown fox jumps over the lazy dog - check spelling!"]

def render():
    W, H = 2480, 3508
    img = Image.new("RGB", (W, H), "white"); d = ImageDraw.Draw(img)
    rule = 92; top = 300
    for y in range(top, H - 120, rule): d.line((0, y, W, y), fill=(170, 196, 232), width=3)
    d.line((300, 0, 300, H), fill=(228, 120, 130), width=3)
    ruled = np.asarray(img).copy()
    masks = {}
    rng = np.random.default_rng(3)
    y = top - 70
    for name, (colour, font, size) in INKS.items():
        f = ImageFont.truetype(font, size)
        layer = Image.new("L", (W, H), 0); dl = ImageDraw.Draw(layer)
        for line in LINES:
            dl.text((340, y), line, font=f, fill=255); y += rule
        y += rule
        a = np.asarray(layer) > 127
        arr = np.asarray(img).astype(np.float32)
        k = rng.uniform(0.55, 1.0, (H, W)).astype(np.float32)[..., None] if name in GRAINY else 1.0
        arr = np.where(a[..., None], arr - (arr - np.array(colour, np.float32)) * k, arr)
        img = Image.fromarray(arr.astype(np.uint8))
        masks[name] = a
    dots = np.zeros((H, W), bool)
    for m in masks.values():
        n, lab, st, _ = cv2.connectedComponentsWithStats(m.astype(np.uint8), connectivity=8)
        for i in range(1, n):
            if st[i, cv2.CC_STAT_AREA] < 400: dots |= lab == i
    lines = np.any(np.abs(ruled.astype(int) - 255) > 30, axis=2) & ~np.any(list(masks.values()), axis=0)
    return img, masks, dots, lines

def score(out, page, masks, dots, lines):
    h, w = out.shape[:2]
    ideal = luma(cv2.resize(np.asarray(page), (w, h), interpolation=cv2.INTER_AREA).astype(np.float32))
    go = luma(out.astype(np.float32))
    rs = lambda m: cv2.resize(m.astype(np.uint8), (w, h), interpolation=cv2.INTER_AREA) > 0
    allink = np.zeros((h, w), bool)
    for m in masks.values(): allink |= rs(m)
    paper = cv2.erode((~(allink | rs(lines))).astype(np.uint8), np.ones((9, 9), np.uint8)) > 0
    paper_level = np.median(go[paper])
    r = {}
    for name, m in masks.items():
        core = rs(m) & (ideal < 255 - 0.5 * (255 - ideal[rs(m)].min()))  # stroke centres
        want = 255 - ideal[core]; got = paper_level - go[core]
        r[name] = dict(kept=(got >= 0.4 * want).mean(), contrast=np.median(got / np.maximum(want, 1)))
    dm = rs(dots); n, lab = cv2.connectedComponents(dm.astype(np.uint8))
    present = [((paper_level - go[lab == i]).max() > 40) for i in range(1, n)]
    pf = paper.astype(np.float32)
    local = cv2.GaussianBlur(go * pf, (0, 0), 12) / np.maximum(cv2.GaussianBlur(pf, (0, 0), 12), 1e-3)
    page_r = dict(white=(go[paper] > 245).mean(), crease=np.abs(go - local)[paper].mean(),
                  false_ink=(go[paper] < paper_level - 40).mean(), dots=np.mean(present),
                  lines=np.median((paper_level - go[rs(lines) & ~allink]) / np.maximum(255 - ideal[rs(lines) & ~allink], 1)))
    return r, page_r

def report(name, r, p):
    inks = "  ".join(f"{k}: kept {v['kept']*100:5.1f}% x{v['contrast']:.2f}" for k, v in r.items())
    print(f"{name:16s} {inks} | dots {p['dots']*100:5.1f}% lines x{p['lines']:.2f} | paper white {p['white']*100:5.1f}% crease {p['crease']:.2f} false ink {p['false_ink']*100:.2f}%", flush=True)

FILTERS = [("photo", lambda x: x), ("clean_v07", vb.clean_v07), ("gray_v07", lambda x: vb.clean_v07(x, True)),
           ("bw_v06", vb.bw_v06), ("bold_text_v06", vb.bold_text_v06), ("enhance_v06", vb.enhance_v06),
           ("clean_v08", vb.clean_v08), ("gray_v08", lambda x: vb.clean_v08(x, True)),
           ("bw_v08", vb.bw_v08), ("bold_text_v08", vb.bold_text_v08)]

def main(extra=()):
    page, masks, dots, lines = render()
    page.save(f"{OUT}/ideal.png")
    for tag, crumple in (("", 1.0), ("crumpled_", 2.5)):
        shot = vb.photograph(page, crumple=crumple)
        Image.fromarray(shot).save(f"{OUT}/{tag}photo.jpg")
        print(f"--- {tag or 'creased_'}notebook")
        for name, fn in list(FILTERS) + list(extra):
            if only and name not in only and name != "photo": continue
            out = fn(shot)
            if name != "photo": Image.fromarray(out).save(f"{OUT}/{tag}{name}.png")
            report(name, *score(out, page, masks, dots, lines))

def score_kotlin():
    """Scores the app's output written by FilterBenchmarkTest.filterHandwritingPhotos."""
    page, masks, dots, lines = render()
    for tag in ("", "crumpled_"):
        print(f"--- Kotlin, {tag or 'creased_'}notebook")
        for name in ("ENHANCE", "WHITEN", "VIVID", "GRAYSCALE", "GREY_PAPER", "BOLD_TEXT", "BLACK_WHITE"):
            out = np.asarray(Image.open(f"{OUT}/kotlin/{tag}{name}.png").convert("RGB"))
            report(name, *score(out, page, masks, dots, lines))

only = [a for a in sys.argv[1:] if not a.startswith("--")]
if __name__ == "__main__":
    score_kotlin() if "--score-kotlin" in sys.argv else main()
