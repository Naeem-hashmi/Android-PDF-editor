"""Scan filter benchmark.

Synthetic phone photos of printed A4 pages (warm paper, uneven light, a hand shadow, blur, noise,
JPEG) are cleaned by each filter and scored on:
  * OCR character error rate (Tesseract, English) on the text block,
  * paper: share of background pixels that come out pure white,
  * ink: mean grey level of text strokes (0 = black),
  * photo: mean absolute error inside a printed photo against the original print (lower = kept).
The v0.4 functions are the reference for core/image/ImageFilters.kt."""
import difflib, os, subprocess, tempfile
import numpy as np, cv2
from PIL import Image, ImageDraw, ImageFont

np.random.seed(3)
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "out"); os.makedirs(OUT, exist_ok=True)
TEXT = ("The open university assignments must be submitted before the due date. "
        "Students should write their roll number, course code and semester clearly on the first page. "
        "Late submissions will not be accepted unless approved by the regional office. "
        "Research reports need a title page, an abstract, references and appendices where needed. "
        "Keep a copy of every assignment for your own record and bring it to the workshop.").split()
SERIF = "/usr/share/fonts/truetype/dejavu/DejaVuSerif.ttf"
BOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf"

def render_page(font_px):
    """A4 at 300 dpi: title, paragraphs, a printed photo, a blue signature."""
    W, H = 2480, 3508
    img = Image.new("RGB", (W, H), (255, 255, 255)); d = ImageDraw.Draw(img)
    serif = ImageFont.truetype(SERIF, font_px); bold = ImageFont.truetype(BOLD, int(font_px * 1.5))
    d.text((200, 200), "Assignment Guidelines", font=bold, fill=(170, 20, 30))
    lines, line = [], ""
    for w in TEXT * 4:
        t = (line + " " + w).strip()
        if d.textlength(t, font=serif) > W - 400: lines.append(line); line = w
        else: line = t
    lines.append(line)
    y = 200 + int(font_px * 2.8)
    for l in lines:
        d.text((200, y), l, font=serif, fill=(20, 20, 20)); y += int(font_px * 1.55)
    text_end = y
    # Printed photo: smooth gradient sky with a dark object.
    px0, py0, px1, py1 = 200, y + 60, 1200, y + 760
    grad = np.linspace(90, 200, px1 - px0)[None, :] * np.ones((py1 - py0, 1))
    photo = np.stack([grad * 0.8, grad * 0.9, grad], -1).astype(np.uint8)
    img.paste(Image.fromarray(photo), (px0, py0)); d.ellipse((px0 + 300, py0 + 200, px0 + 650, py0 + 550), fill=(50, 45, 40))
    for k in range(5): d.arc((1500 + k * 50, y + 300, 1800 + k * 50, y + 500), 200, 340, fill=(30, 50, 170), width=6)
    return img, "Assignment Guidelines " + " ".join(lines), text_end, (px0, py0, px1, py1)

def photograph(page, shadow):
    a = np.asarray(page).astype(np.float32) / 255
    H, W = a.shape[:2]
    a = a * np.array([0.92, 0.88, 0.80], np.float32)           # warm, slightly grey paper
    yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
    light = 1.0 - 0.30 * (xx / W) * (yy / H) - 0.08 * (yy / H)  # uneven room light
    hand = np.clip((xx - W * 0.6) / 200, 0, 1) * np.clip((H * 0.35 - yy) / 200, 0, 1)
    light *= 1 - shadow * cv2.GaussianBlur(hand, (0, 0), 60)    # soft phone/hand shadow
    a = a * light[..., None]
    a = cv2.GaussianBlur(a, (0, 0), 1.6)                        # focus + motion blur
    a = cv2.resize(a, (int(W * 0.55), int(H * 0.55)), interpolation=cv2.INTER_AREA)  # ~165 dpi
    a = a + np.random.normal(0, 0.025, a.shape).astype(np.float32)
    a = np.clip(a * 255, 0, 255).astype(np.uint8)
    _, enc = cv2.imencode(".jpg", cv2.cvtColor(a, cv2.COLOR_RGB2BGR), [cv2.IMWRITE_JPEG_QUALITY, 85])
    return cv2.cvtColor(cv2.imdecode(enc, 1), cv2.COLOR_BGR2RGB)

def luma(a): return a[..., 0] * 0.299 + a[..., 1] * 0.587 + a[..., 2] * 0.114

# ---------------- v0.3 (shipping) ----------------
def bg_v03(img):
    h, w = img.shape[:2]
    sw = max(16, min(160, w // 24)); sh = max(16, h * sw // w)
    s = cv2.resize(img, (sw, sh), interpolation=cv2.INTER_LINEAR)
    for _ in range(3): s = cv2.dilate(s, np.ones((5, 5), np.uint8))
    for _ in range(2): s = cv2.blur(s, (5, 5))
    return cv2.resize(s, (w, h), interpolation=cv2.INTER_LINEAR)

def clean_v03(img, gray=False):
    bg = bg_v03(img).astype(np.float32)
    n = np.minimum(img.astype(np.float32) * 255 / np.maximum(bg, 48), 255)
    out = np.where(n >= 232, 255, np.clip((n - 24) * 255 / 208, 0, 255))
    if gray: out = np.repeat(luma(out)[..., None], 3, 2)
    return out.astype(np.uint8)

def bw_v03(img):
    c = luma(clean_v03(img, True)).astype(np.uint8)
    t, _ = cv2.threshold(c, 0, 255, cv2.THRESH_OTSU)
    return np.repeat(np.where(c < int(np.clip(t + 12, 96, 230)), 0, 255).astype(np.uint8)[..., None], 3, 2)

# ---------------- v0.4 ----------------
SMALL = 256  # working width for the paper estimate

def paper_v04(img, edge_aware=True, content_dark=0.80, content_sharp=5.0, extra_content=None):
    """Paper colour under every pixel, estimated at SMALL px wide.

    1. A small max filter (about one text line) and a median remove ink: what is left is paper
       plus any large printed areas (photos, filled boxes) plus shadows.
    2. Paper pixels are the ones that are (a) bright compared with the page nearby, (b) the same
       tint as the page (shadows keep the tint; photos usually do not), and (c) not inside an area
       bounded by a sharp edge (printed content has crisp borders; shadows are always soft).
    3. The paper estimate is interpolated from paper pixels only (normalized convolution), so
       printed photos are never mistaken for shadows and keep their tones."""
    h, w = img.shape[:2]
    sw = SMALL; sh = max(8, round(h * sw / w))
    s = cv2.resize(img, (sw, sh), interpolation=cv2.INTER_AREA).astype(np.float32)
    bg = cv2.dilate(s, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (5, 5)))
    bg = cv2.medianBlur(bg.astype(np.uint8), 5).astype(np.float32)
    if edge_aware:
        L = luma(bg)
        big = cv2.dilate(L, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (41, 41)))
        bright = L > 0.80 * big
        chroma = bg / np.maximum(L, 1)[..., None]
        ref = np.median(chroma[bright & (L > np.percentile(L, 60))], axis=0)
        same_tint = np.abs(chroma - ref).max(axis=2) < 0.06
        # Sharp-bordered dark areas: printed content.
        dark = (L < content_dark * big).astype(np.uint8)  # candidates for printed content
        sharp = np.abs(L - cv2.GaussianBlur(L, (0, 0), 1.5))
        n, labels = cv2.connectedComponents(dark, connectivity=4)
        content = np.zeros_like(bright)
        edge = cv2.dilate(dark, np.ones((3, 3), np.uint8)) != cv2.erode(dark, np.ones((3, 3), np.uint8))
        for i in range(1, n):
            comp = labels == i
            ring = edge & (cv2.dilate(comp.astype(np.uint8), np.ones((3, 3), np.uint8)) > 0)
            if ring.any() and sharp[ring].mean() > content_sharp: content |= comp
        # Sharp-bordered areas grow a little so their light parts are not taken as paper.
        content = cv2.dilate(content.astype(np.uint8), np.ones((3, 3), np.uint8)) > 0
        # Ink is already gone here, so only very dark areas are excluded by brightness: a soft
        # shadow edge must stay "paper", or it is filled from the brighter page beside it.
        if extra_content is not None:  # printed fills found at a finer scale (v0.7)
            content |= cv2.resize(extra_content.astype(np.uint8), (sw, sh), interpolation=cv2.INTER_NEAREST) > 0
        paper = (L > 0.45 * big) & same_tint & ~content
        if paper.mean() > 0.05:
            keep = paper.astype(np.float32)
            sigma = 6
            num = cv2.GaussianBlur(bg * keep[..., None], (0, 0), sigma)
            den = cv2.GaussianBlur(keep, (0, 0), sigma)[..., None]
            far = cv2.GaussianBlur(bg * keep[..., None], (0, 0), 30) / np.maximum(cv2.GaussianBlur(keep, (0, 0), 30)[..., None], 1e-4)
            interp = np.where(den > 0.02, num / np.maximum(den, 1e-4), far)
            bg = np.where(paper[..., None], bg, interp)
    bg = cv2.GaussianBlur(bg, (0, 0), 1.5)
    return cv2.resize(bg, (w, h), interpolation=cv2.INTER_CUBIC)

def normalized(img, edge_aware=True, paper=None):
    p = paper(img) if paper else paper_v04(img, edge_aware)
    return np.clip(img.astype(np.float32) / np.maximum(p, 24), 0, 1.25)

def tone(x, white=0.90, black=0.25, gamma=1.25):
    """Paper (>= white) becomes pure white; ink stretched to near black, mid-tones gently darkened."""
    t = np.clip((x - black) / (white - black), 0, 1)
    return t ** gamma

def unsharp(x, amount, sigma):
    return np.clip(x + amount * (x - cv2.GaussianBlur(x, (0, 0), sigma)), 0, 1)

def clean_v04(img, gray=False, edge_aware=True):
    n = normalized(img, edge_aware)
    y = luma(n)[..., None]
    n = y if gray else y + (n - y) * 1.3  # normalization washes colours out a little
    if gray: n = np.repeat(n, 3, 2)
    out = unsharp(tone(n), 0.7, 1.2)
    return (out * 255 + 0.5).astype(np.uint8)

def bw_v04(img, paper=None):
    """Flatten, denoise and sharpen, then a threshold that follows the page locally (Sauvola-style) but
    never calls bright paper ink; edges keep a 1-px anti-aliased ramp so text prints crisp."""
    g = unsharp(cv2.GaussianBlur(np.clip(luma(normalized(img, paper=paper)), 0, 1), (0, 0), 0.8), 0.8, 1.5)
    win = max(15, (img.shape[1] // 60) | 1)
    m = cv2.boxFilter(g, -1, (win, win)); m2 = cv2.boxFilter(g * g, -1, (win, win))
    sd = np.sqrt(np.maximum(m2 - m * m, 0))
    t_local = m * (1 + 0.2 * (sd / 0.5 - 1))
    t = np.clip(np.minimum(t_local, 0.80), 0.40, 0.80)
    out = np.clip((g - t) / 0.08 + 0.5, 0, 1)
    return np.repeat((out * 255 + 0.5).astype(np.uint8)[..., None], 3, 2)

def enhance_v04(img):
    """Keeps the photo's character: three-quarter light correction, contrast stretch, more colour."""
    a = img.astype(np.float32) / 255
    n = normalized(img)
    mix = 0.75 * n + 0.25 * a / max(np.percentile(luma(a), 95), 0.3)
    lo, hi = np.percentile(mix, 0.5), np.percentile(mix, 99.5)
    out = np.clip((mix - lo) / max(hi - lo, 0.1), 0, 1)
    y = luma(out)[..., None]; out = np.clip(y + (out - y) * 1.25, 0, 1)
    return (unsharp(out, 0.5, 1.2) * 255 + 0.5).astype(np.uint8)

# ---------------- scoring ----------------
def ocr(img):
    with tempfile.NamedTemporaryFile(suffix=".png") as f:
        Image.fromarray(img).save(f.name)
        return subprocess.run(["tesseract", f.name, "-", "--psm", "6", "-l", "eng"], capture_output=True, text=True).stdout

def cer(ref, hyp):
    ref = " ".join(ref.split()); hyp = " ".join(hyp.split())
    # True edit distance; difflib mis-aligns long repetitive text and over-counts errors.
    from rapidfuzz.distance import Levenshtein
    return Levenshtein.distance(ref, hyp) / max(len(ref), 1)

FILTERS = [
    ("photo", lambda x: x),
    ("clean_v03", clean_v03), ("clean_v04", clean_v04), ("clean_v04_noedge", lambda x: clean_v04(x, edge_aware=False)),
    ("gray_v03", lambda x: clean_v03(x, True)), ("gray_v04", lambda x: clean_v04(x, True)),
    ("bw_v03", bw_v03), ("bw_v04", bw_v04),
    ("enhance_v04", enhance_v04),
]

def main():
    rows = []
    for font_px in (42, 34):          # ~10 pt and ~8 pt at 300 dpi
        page, gt, text_end, box = render_page(font_px)
        ideal = luma(np.asarray(page).astype(np.float32))
        for shadow in (0.25, 0.45):
            shot = photograph(page, shadow)
            h, w = shot.shape[:2]; s = w / page.width
            ideal_s = cv2.resize(ideal, (w, h), interpolation=cv2.INTER_AREA)
            ink = ideal_s < 60
            paper = cv2.erode((ideal_s > 252).astype(np.uint8), np.ones((7, 7), np.uint8)) > 0
            x0, y0, x1, y1 = [int(v * s) for v in box]; m = 8
            tag = f"f{font_px}_s{int(shadow*100)}"
            Image.fromarray(shot).save(f"{OUT}/{tag}_photo.jpg")
            for name, fn in FILTERS:
                out = fn(shot); g = luma(out.astype(np.float32))
                if name != "photo": Image.fromarray(out).save(f"{OUT}/{tag}_{name}.png")
                r = dict(case=tag, name=name, cer=cer(gt, ocr(out[: int(text_end * s)])),
                         paper=(g[paper] > 240).mean(), ink=g[ink].mean(),
                         photo=np.abs(g[y0 + m:y1 - m, x0 + m:x1 - m] - ideal_s[y0 + m:y1 - m, x0 + m:x1 - m]).mean())
                rows.append(r)
                print(f"{tag:9s} {name:16s} CER {r['cer']*100:5.1f}%  paper {r['paper']*100:5.1f}%  ink {r['ink']:5.1f}  photo err {r['photo']:5.1f}", flush=True)
    print("\nMean over the 4 cases")
    for name, _ in FILTERS:
        sel = [r for r in rows if r["name"] == name]
        print(f"{name:16s} CER {np.mean([r['cer'] for r in sel])*100:5.1f}%  paper white {np.mean([r['paper'] for r in sel])*100:5.1f}%  "
              f"ink {np.mean([r['ink'] for r in sel]):5.1f}  photo err {np.mean([r['photo'] for r in sel]):5.1f}")

def score_kotlin():
    """Scores the PNGs written by FilterBenchmarkTest (the app's Kotlin filters)."""
    rows = []
    for font_px in (42, 34):
        page, gt, text_end, box = render_page(font_px)
        ideal = luma(np.asarray(page).astype(np.float32))
        for shadow in (0.25, 0.45):
            tag = f"f{font_px}_s{int(shadow*100)}"
            for name in ("ENHANCE", "WHITEN", "GRAYSCALE", "BLACK_WHITE"):
                out = np.asarray(Image.open(f"{OUT}/kotlin/{tag}_{name}.png").convert("RGB"))
                h, w = out.shape[:2]; s = w / page.width
                ideal_s = cv2.resize(ideal, (w, h), interpolation=cv2.INTER_AREA)
                ink = ideal_s < 60
                paper = cv2.erode((ideal_s > 252).astype(np.uint8), np.ones((7, 7), np.uint8)) > 0
                x0, y0, x1, y1 = [int(v * s) for v in box]; m = 8
                g = luma(out.astype(np.float32))
                rows.append(dict(name=name, cer=cer(gt, ocr(out[: int(text_end * s)])), paper=(g[paper] > 240).mean(), ink=g[ink].mean(),
                                 photo=np.abs(g[y0 + m:y1 - m, x0 + m:x1 - m] - ideal_s[y0 + m:y1 - m, x0 + m:x1 - m]).mean()))
            print(tag, "recommended:", open(f"{OUT}/kotlin/{tag}_recommended.txt").read())
    print("Kotlin filters, mean over the 4 cases")
    for name in ("ENHANCE", "WHITEN", "GRAYSCALE", "BLACK_WHITE"):
        sel = [r for r in rows if r["name"] == name]
        print(f"{name:12s} CER {np.mean([r['cer'] for r in sel])*100:5.1f}%  paper white {np.mean([r['paper'] for r in sel])*100:5.1f}%  "
              f"ink {np.mean([r['ink'] for r in sel]):5.1f}  photo err {np.mean([r['photo'] for r in sel]):5.1f}")

if __name__ == "__main__":
    import sys
    score_kotlin() if "--score-kotlin" in sys.argv else main()
