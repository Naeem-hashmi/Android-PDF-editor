"""Visual-quality benchmark for the scan filters.

A digital A4 page (headings, text, a colour portrait, a food photo, a blue pen signature, a
colour bar) is "photographed": warm paper, uneven light, a hand shadow, paper wrinkles, blur,
sensor noise and JPEG. Each filter's output is compared with the original digital page:

  SSIM       structural similarity of the whole page (1 = identical), the standard
             perceptual image-quality score
  photo dE   mean CIEDE2000 colour difference inside the photos (< 3 hardly visible, > 10 obvious)
  photo SSIM structure kept inside the photos (faces, detail)
  paper      share of bare paper that is pure white, and its unevenness (std, lower = flatter)
  ink        mean grey of text strokes (0 = black)
  CER        Tesseract character error rate on the text (a readability check)

`python3 visual_bench.py` prototypes; `--score-kotlin` scores the app's output written by
FilterBenchmarkTest (see README)."""
import difflib, os, subprocess, sys, tempfile
import numpy as np, cv2
from PIL import Image, ImageDraw, ImageFont
from skimage import data
from skimage.color import rgb2lab, deltaE_ciede2000
from skimage.metrics import structural_similarity

np.random.seed(5)
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "out", "visual"); os.makedirs(OUT, exist_ok=True)
SERIF = "/usr/share/fonts/truetype/dejavu/DejaVuSerif.ttf"
BOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf"
TEXT = ("The open university students submit two assignments for every course. Each assignment "
        "needs the roll number, course code and semester on the first page. Research reports include a "
        "title page, abstract, references and appendices. Keep a copy of your work for the workshop.").split()

def render_page():
    W, H = 2480, 3508
    img = Image.new("RGB", (W, H), "white"); d = ImageDraw.Draw(img)
    d.text((200, 180), "Research Report", font=ImageFont.truetype(BOLD, 72), fill=(170, 20, 30))
    serif = ImageFont.truetype(SERIF, 40)
    lines, line = [], ""
    for w in TEXT * 3:
        t = (line + " " + w).strip()
        if d.textlength(t, font=serif) > W - 400: lines.append(line); line = w
        else: line = t
    lines.append(line)
    y = 330
    for l in lines: d.text((200, y), l, font=serif, fill=(20, 20, 20)); y += 62
    text_end = y
    # Colour portrait and food photo.
    face = Image.fromarray(data.astronaut()).resize((1000, 1000), Image.LANCZOS)
    food = Image.fromarray(data.coffee()).resize((900, 600), Image.LANCZOS)
    py = y + 80
    img.paste(face, (200, py)); img.paste(food, (1360, py + 200))
    boxes = [(200, py, 1200, py + 1000), (1360, py + 200, 2260, py + 800)]
    # Colour bar (chart-like), pen signature, caption.
    for k, c in enumerate([(220, 50, 50), (240, 170, 30), (40, 150, 70), (40, 90, 200), (120, 60, 160)]):
        d.rectangle((1360 + k * 180, py + 900, 1520 + k * 180, py + 1000), fill=c)
    for k in range(5): d.arc((300 + k * 60, py + 1150, 650 + k * 60, py + 1400), 200, 340, fill=(25, 45, 170), width=7)
    d.text((1360, py + 1100), "Figure 1: Field visit, 2026", font=ImageFont.truetype(SERIF, 36), fill=(60, 60, 60))
    # Faint pencil note: should become clearly readable in the text filters.
    d.text((200, py + 1450), "Pencil note: check references before submission", font=ImageFont.truetype(SERIF, 38), fill=(150, 150, 158))
    boxes.append((1360, py + 900, 2260, py + 1000))
    # Print that cleaning must not damage: pale fills, highlighter, coloured and small text.
    small = ImageFont.truetype(SERIF, 34); tiny = ImageFont.truetype(SERIF, 26)
    y0 = py + 1560
    prints = {}
    d.rectangle((200, y0, 2280, y0 + 80), fill=(205, 222, 250)); d.text((220, y0 + 18), "Course code      Title of the course      Marks", font=small, fill=(15, 15, 15))
    prints["pale blue header"] = (200, y0, 2280, y0 + 80)
    d.rectangle((200, y0 + 130, 1300, y0 + 330), fill=(232, 232, 232)); d.text((230, y0 + 210), "Note in a light grey box", font=small, fill=(15, 15, 15))
    prints["light grey box"] = (200, y0 + 130, 1300, y0 + 330)
    d.rectangle((200, y0 + 380, 1500, y0 + 440), fill=(255, 243, 130)); d.text((210, y0 + 388), "Highlighted line of important text", font=small, fill=(15, 15, 15))
    prints["highlighter"] = (200, y0 + 380, 1500, y0 + 440)
    for k, (c, words) in enumerate([((30, 60, 200), "Blue printed text for the definitions"), ((20, 120, 40), "Green printed text for the examples"), ((190, 20, 30), "Red printed text for the warnings")]):
        d.text((200, y0 + 490 + k * 60), words, font=small, fill=c)
        prints[f"text {('blue', 'green', 'red')[k]}"] = (200, y0 + 490 + k * 60, 1100, y0 + 535 + k * 60)
    d.text((200, y0 + 690), "Small print: page 2 of 14, submitted 12 March, roll number 0123456", font=tiny, fill=(20, 20, 20))
    prints["small black text"] = (200, y0 + 685, 1500, y0 + 725)
    return img, "Research Report " + " ".join(lines), text_end, boxes, prints

def photograph(page, shadow=0.4, wrinkles=True, crumple=1.0):
    a = np.asarray(page).astype(np.float32) / 255
    H, W = a.shape[:2]
    a = a * np.array([0.93, 0.89, 0.81], np.float32)
    yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
    light = 1.0 - 0.28 * (xx / W) * (yy / H) - 0.08 * (yy / H)
    hand = np.clip((xx - W * 0.62) / 220, 0, 1) * np.clip((H * 0.30 - yy) / 220, 0, 1)
    light *= 1 - shadow * cv2.GaussianBlur(hand, (0, 0), 60)
    if wrinkles:
        rng = np.random.default_rng(7)
        crease = np.zeros((H, W), np.float32)
        for _ in range(int(6 * crumple)):  # folds: a bright and a dark side along a line
            x0, y0 = rng.uniform(0, W), rng.uniform(0, H); ang = rng.uniform(0, np.pi)
            dist = (xx - x0) * np.sin(ang) - (yy - y0) * np.cos(ang)
            crease += np.tanh(dist / 25) * np.exp(-(dist / 60) ** 2) * rng.uniform(0.04, 0.09) * crumple
        # Crumpled paper: soft random bumps.
        bumps = cv2.GaussianBlur(rng.normal(0, 1, (H // 16, W // 16)).astype(np.float32), (0, 0), 3)
        crease += cv2.resize(bumps / max(np.abs(bumps).max(), 1e-6) * 0.04, (W, H), interpolation=cv2.INTER_CUBIC)
        light *= 1 + crease
    a = a * light[..., None]
    a = cv2.GaussianBlur(a, (0, 0), 1.4)
    a = cv2.resize(a, (int(W * 0.55), int(H * 0.55)), interpolation=cv2.INTER_AREA)
    a = a + np.random.normal(0, 0.02, a.shape).astype(np.float32)
    a = np.clip(a * 255, 0, 255).astype(np.uint8)
    _, enc = cv2.imencode(".jpg", cv2.cvtColor(a, cv2.COLOR_RGB2BGR), [cv2.IMWRITE_JPEG_QUALITY, 88])
    return cv2.cvtColor(cv2.imdecode(enc, 1), cv2.COLOR_BGR2RGB)

def luma(a): return a[..., 0] * 0.299 + a[..., 1] * 0.587 + a[..., 2] * 0.114

def ocr(img):
    with tempfile.NamedTemporaryFile(suffix=".png") as f:
        Image.fromarray(img).save(f.name)
        return subprocess.run(["tesseract", f.name, "-", "--psm", "6", "-l", "eng"], capture_output=True, text=True).stdout

def cer(ref, hyp):
    ref = " ".join(ref.split()); hyp = " ".join(hyp.split())
    # True edit distance; difflib mis-aligns long repetitive text and over-counts errors.
    from rapidfuzz.distance import Levenshtein
    return Levenshtein.distance(ref, hyp) / max(len(ref), 1)

class Truth:
    def __init__(self):
        self.page, self.text, self.text_end, self.boxes, self.prints = render_page()
    def at(self, w, h):
        ideal = cv2.resize(np.asarray(self.page), (w, h), interpolation=cv2.INTER_AREA)
        s = w / self.page.width
        boxes = [tuple(int(v * s) for v in b) for b in self.boxes]
        return ideal, s, boxes

    def print_regions(self, w):
        s = w / self.page.width
        return {k: tuple(int(v * s) for v in b) for k, b in self.prints.items()}

def score(out, truth):
    h, w = out.shape[:2]
    ideal, s, boxes = truth.at(w, h)
    gi, go = luma(ideal.astype(np.float32)), luma(out.astype(np.float32))
    ssim = structural_similarity(gi, go, data_range=255)
    photo_mask = np.zeros((h, w), bool)
    for x0, y0, x1, y1 in boxes: photo_mask[y0 + 6:y1 - 6, x0 + 6:x1 - 6] = True
    de = deltaE_ciede2000(rgb2lab(ideal[photo_mask][None] / 255.0), rgb2lab(out[photo_mask][None] / 255.0)).mean()
    x0, y0, x1, y1 = boxes[0]
    pss = structural_similarity(gi[y0:y1, x0:x1], go[y0:y1, x0:x1], data_range=255)
    paper = cv2.erode((gi > 252).astype(np.uint8), np.ones((9, 9), np.uint8)) > 0
    paper &= ~cv2.dilate(photo_mask.astype(np.uint8), np.ones((15, 15), np.uint8)).astype(bool)
    ink = (gi < 60) & ~photo_mask
    faint = (gi > 130) & (gi < 170) & ~photo_mask
    faint &= np.arange(h)[:, None] > int((truth.boxes[0][3] + 300) * s)
    # Crease visibility: local (5 mm scale) brightness changes left on bare paper.
    pm = paper.astype(np.float32)
    local = cv2.GaussianBlur(go * pm, (0, 0), 12) / np.maximum(cv2.GaussianBlur(pm, (0, 0), 12), 1e-3)
    hp = np.abs(go - local)
    # Print fidelity: colour difference of each print element, and SSIM of the small text.
    pr = {}
    for k, (x0, y0, x1, y1) in truth.print_regions(w).items():
        a = ideal[y0:y1, x0:x1].astype(np.float32) / 255; b = out[y0:y1, x0:x1].astype(np.float32) / 255
        m = luma(a) < 0.7 if (k.startswith("text") or k.startswith("small")) else luma(a) > 0.5  # strokes, or the fill
        pr[k] = deltaE_ciede2000(rgb2lab(a[m][None]), rgb2lab(b[m][None])).mean() if m.any() else 0
    x0, y0, x1, y1 = truth.print_regions(w)["small black text"]
    pr["small text SSIM"] = structural_similarity(gi[y0:y1, x0:x1], go[y0:y1, x0:x1], data_range=255)
    return dict(ssim=ssim, de=de, pssim=pss, prints=pr, white=(go[paper] > 245).mean(), flat=go[paper].std(), crease=hp[paper].mean(),
                paper_level=go[paper].mean(), faint=go[faint].mean(),
                ink=go[ink].mean(), cer=cer(truth.text, ocr(out[: int(truth.text_end * s)])))

def report_prints(name, r):
    p = r["prints"]
    print(f"{name:16s} " + "  ".join(f"{k} {v:4.2f}" if "SSIM" in k else f"{k} {v:4.1f}" for k, v in p.items()), flush=True)

def report(name, r):
    print(f"{name:14s} SSIM {r['ssim']:.3f}  photo dE {r['de']:5.1f}  photo SSIM {r['pssim']:.3f}  "
          f"paper {r['paper_level']:5.1f} white {r['white']*100:5.1f}% std {r['flat']:4.1f} crease {r['crease']:4.2f}  ink {r['ink']:5.1f} faint {r['faint']:5.1f}  CER {r['cer']*100:4.1f}%", flush=True)

# ---------------- filters ----------------
sys.path.insert(0, HERE)
import bench as v4  # the v0.4 prototypes

def paper_v06(img, coarse_fn=None, no_trust=None):
    """Two-scale paper estimate. The coarse map (v0.4/v0.5) is reliable but too smooth to follow
    sharp folds. A fine map (768 px, ink removed by a small max filter) follows creases, and is
    trusted only where it stays within ~15% of the coarse map: creases change the paper's
    brightness a little, while headings, photos or leftover ink are much darker and are ignored.
    Parameters (768 px, 5 px max filter, trust up to 16% then fading by 26%) won a sweep on a
    heavily crumpled page."""
    coarse = (coarse_fn or v4.paper_v04)(img).astype(np.float32)
    h, w = img.shape[:2]
    fw = min(768, w); fh = max(8, round(h * fw / w))
    s = cv2.resize(img, (fw, fh), interpolation=cv2.INTER_AREA).astype(np.float32)
    fine = cv2.dilate(s, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (5, 5)))
    fine = cv2.medianBlur(fine.astype(np.uint8), 5).astype(np.float32)
    fine = cv2.GaussianBlur(fine, (0, 0), 1.0)
    c = cv2.resize(coarse, (fw, fh), interpolation=cv2.INTER_AREA)
    ratio = luma(fine) / np.maximum(luma(c), 1)
    # Creases keep the paper's tint; coloured fills (pale headers, highlighter) do not.
    tint = np.abs(fine / np.maximum(luma(fine), 1)[..., None] - c / np.maximum(luma(c), 1)[..., None]).max(axis=2)
    trust = np.clip(1 - (np.abs(ratio - 1) - 0.16) / 0.10, 0, 1)  # best in the parameter sweep
    if TINT_GATE[0]: trust *= np.clip(1 - (tint - 0.03) / 0.03, 0, 1)
    if no_trust is not None: trust[cv2.resize(no_trust.astype(np.uint8), (fw, fh), interpolation=cv2.INTER_NEAREST) > 0] = 0
    trust = cv2.GaussianBlur(trust, (0, 0), 1.0)
    corr = 1 + trust * (ratio - 1)                        # brightness correction only; tint from coarse
    corr = cv2.resize(corr, (w, h), interpolation=cv2.INTER_CUBIC)
    return coarse * corr[..., None]

def fills_v07(img):
    """Neutral printed fills (light-grey boxes): regions enclosed by steep edges on the ink-free
    page at 768 px. A printed edge is a step, ~2x steeper than a normal crease. A region counts
    when it is not the main paper, covers 0.08-30% of the page and is at least 3% darker than the
    paper just around it. When creases break the edges the box is simply not found (same result
    as before). Coloured fills are handled by the tint test in the paper map instead."""
    h, w = img.shape[:2]
    fw = min(768, w); fh = max(8, round(h * fw / w))
    s = cv2.resize(img, (fw, fh), interpolation=cv2.INTER_AREA).astype(np.float32)
    bg = cv2.dilate(s, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (5, 5)))
    L = luma(cv2.medianBlur(bg.astype(np.uint8), 5).astype(np.float32))
    gx = cv2.Sobel(L, cv2.CV_32F, 1, 0, ksize=3) / 8; gy = cv2.Sobel(L, cv2.CV_32F, 0, 1, ksize=3) / 8
    edge = (np.hypot(gx, gy) / np.maximum(L, 1)) > FILL_EDGE[0]
    edge = cv2.dilate(edge.astype(np.uint8), np.ones((3, 3), np.uint8)) > 0
    n, lab, stats, _ = cv2.connectedComponentsWithStats((~edge).astype(np.uint8), connectivity=4)
    fills = np.zeros((fh, fw), bool)
    if n <= 2: return fills
    main = 1 + np.argmax(stats[1:, cv2.CC_STAT_AREA])
    for i in range(1, n):
        a = stats[i, cv2.CC_STAT_AREA]
        if i == main or a < fw * fh * 0.0008 or a > fw * fh * 0.30: continue
        x, y, bw_, bh_ = stats[i, :4]
        if (x <= 1 or y <= 1 or x + bw_ >= fw - 1 or y + bh_ >= fh - 1): continue  # a fold meeting the page edge, not a printed box
        comp = lab == i
        ring = (cv2.dilate(comp.astype(np.uint8), np.ones((9, 9), np.uint8)) > 0) & ~comp & ~edge
        if ring.sum() < 10: continue
        if np.median(L[comp]) < 0.97 * np.median(L[ring]): fills |= comp
    return cv2.dilate(fills.astype(np.uint8), np.ones((5, 5), np.uint8)) > 0

FILL_EDGE = [0.022]
TINT_GATE = [False]

def paper_v07(img):
    """v0.6 two-scale paper map plus: the fine map never follows a change of tint (coloured
    fills), and neutral printed fills are neither paper nor crease."""
    fills = fills_v07(img)
    h, w = img.shape[:2]
    full = cv2.resize(fills.astype(np.uint8), (w, h), interpolation=cv2.INTER_NEAREST)
    coarse_fn = lambda x: v4.paper_v04(x, extra_content=full)
    TINT_GATE[0] = True
    try: return paper_v06(img, coarse_fn=coarse_fn, no_trust=fills)
    finally: TINT_GATE[0] = False

def photo_mask_v05(img, paper_bg, grow=False, fills=None):
    """Pictures and filled areas: after ink removal they are still clearly darker or more colourful
    than the paper around them. Small specks are dropped; edges are feathered for blending."""
    h, w = img.shape[:2]
    sw = v4.SMALL; sh = max(8, round(h * sw / w))
    # Max pooling: every cell of a text block still holds some bare paper, so text vanishes,
    # while a cell inside a picture keeps the picture's colour.
    k = max(1, w // sw)
    hh, ww = (h // k) * k, (w // k) * k
    s = img[:hh, :ww].astype(np.float32).reshape(hh // k, k, ww // k, k, 3).max(axis=(1, 3))
    s = cv2.resize(s, (sw, sh), interpolation=cv2.INTER_AREA)
    bg = cv2.medianBlur(s.astype(np.uint8), 3).astype(np.float32)
    paper = cv2.resize(paper_bg, (sw, sh), interpolation=cv2.INTER_AREA)
    n = bg / np.maximum(paper, 1)
    L = luma(n); chroma = n.max(2) - n.min(2)
    m = ((L < 0.80) | (chroma > 0.12)).astype(np.uint8)
    m = cv2.morphologyEx(m, cv2.MORPH_OPEN, np.ones((3, 3), np.uint8))
    num, lab, stats, _ = cv2.connectedComponentsWithStats(m, connectivity=8)
    keep = np.zeros_like(m)
    for i in range(1, num):
        if stats[i, cv2.CC_STAT_AREA] >= sw * sh * 0.0005: keep[lab == i] = 1  # about 5 mm square and up
    # Pictures are solid: fill enclosed holes (white cups, sky) so they get the picture tone too.
    flood = keep.copy(); ff = np.zeros((sh + 2, sw + 2), np.uint8)
    cv2.floodFill(flood, ff, (0, 0), 1)
    keep = keep | (flood == 0).astype(np.uint8)
    if fills is not None:  # printed fills count as pictures: they keep their own tone
        keep |= (cv2.resize(fills.astype(np.uint8), (sw, sh), interpolation=cv2.INTER_AREA) > 0).astype(np.uint8)
    if grow: keep = cv2.dilate(keep, np.ones((3, 3), np.uint8))  # black & white: no ragged picture edges
    # Feather inwards only, so the paper around a picture stays pure white (no glow).
    soft = cv2.GaussianBlur(keep.astype(np.float32), (0, 0), 1.0) * keep
    return np.clip(cv2.resize(soft, (w, h), interpolation=cv2.INTER_LINEAR), 0, 1)

TEXT_WHITE = [0.90]
def clean_v05(img, gray=False, paper=None, fills=None):
    """Text and paper: flat white paper, deep ink. Pictures: only the light is corrected, their
    own contrast and colours are kept (gentle levels, no clipping)."""
    paper_bg = (paper or v4.paper_v04)(img)
    n = np.clip(img.astype(np.float32) / np.maximum(paper_bg, 24), 0, 1.25)
    mask = photo_mask_v05(img, paper_bg, fills=fills)[..., None]
    if gray: n = np.repeat(luma(n)[..., None], 3, 2)
    # Text/paper tone (as v0.4): paper (>= 0.90) white, ink stretched to black, colours boosted a little.
    y = luma(n)[..., None]
    nt = n if gray else y + (n - y) * 1.25
    text = v4.tone(nt, white=TEXT_WHITE[0], black=0.25, gamma=1.25)
    # Picture tone: light corrected only; a soft knee so highlights never clip harshly.
    pic = np.clip(n / 0.97, 0, None)
    pic = np.where(pic > 0.85, 0.85 + (1 - np.exp(-(pic - 0.85) / 0.15)) * 0.15, pic)
    pic = np.clip(pic, 0, 1) ** 1.1  # slightly deeper midtones (best dE and SSIM in tuning)
    out = text * (1 - mask) + pic * mask
    # Sharpen luminance only, less inside pictures (no halos on faces).
    Y = luma(out)
    det = Y - cv2.GaussianBlur(Y, (0, 0), 1.2)
    out = out + (det * (0.6 - 0.35 * mask[..., 0]))[..., None]
    return (np.clip(out, 0, 1) * 255 + 0.5).astype(np.uint8)

def bw_v05(img, paper=None):
    """Text is black & white; pictures stay as clean greyscale instead of becoming specks."""
    text = v4.bw_v04(img, paper=paper).astype(np.float32)
    paper_bg = (paper or v4.paper_v04)(img)
    mask = photo_mask_v05(img, paper_bg, grow=True)[..., None]
    grey = clean_v05(img, gray=True, paper=paper).astype(np.float32)
    return (text * (1 - mask) + grey * mask + 0.5).astype(np.uint8)

def enhance_v05(img, paper=None):
    """Natural look: shadows, wrinkles and uneven light are removed completely, but nothing is
    forced to pure white or black. Paper keeps a hint of its own tone; ink gets deeper, colours
    a little livelier. The gentle choice for photos, certificates and coloured pages."""
    paper_bg = (paper or v4.paper_v04)(img)
    n = np.clip(img.astype(np.float32) / np.maximum(paper_bg, 24), 0, 1.2)
    ref = np.median(paper_bg.reshape(-1, 3), axis=0) / 255
    tint = 0.96 + 0.04 * ref / ref.max()                       # a faint trace of the paper colour
    lo = np.percentile(luma(n), 0.5)
    out = np.clip((n - lo) / (1 - lo), 0, 1) ** 1.12
    # Soft white knee: near-paper tones (creases, grain) ease towards white without clipping.
    out = np.where(out > 0.82, 0.82 + (1 - np.exp(-(out - 0.82) / 0.06)) * 0.18, out) * tint
    y = luma(out)[..., None]; out = np.clip(y + (out - y) * 1.12, 0, 1)
    Y = luma(out); out = out + (0.45 * (Y - cv2.GaussianBlur(Y, (0, 0), 1.2)))[..., None]
    return (np.clip(out, 0, 1) * 255 + 0.5).astype(np.uint8)

clean_v06 = lambda x, gray=False: clean_v05(x, gray, paper=paper_v06)
clean_v07 = lambda x, gray=False: clean_v05(x, gray, paper=paper_v07, fills=fills_v07(x))

def grey_paper_v06(img):
    """Grey paper: an even light-grey page (no glare) with black text; pictures in grey."""
    out = clean_v05(img, gray=True, paper=paper_v06).astype(np.float32) / 255
    return (out * 0.88 * 255 + 0.5).astype(np.uint8)            # paper 224, black stays black

def bold_text_v06(img):
    """Bold text: white paper, deep black text. Faint pencil and faded print are pulled down hard
    and strokes thickened by about half a pixel; pictures stay clean grey."""
    paper_bg = paper_v06(img)
    n = np.clip(luma(img.astype(np.float32) / np.maximum(paper_bg, 24)), 0, 1.25)
    t = v4.tone(n, white=0.90, black=0.62, gamma=1.3)            # anything clearly darker than paper -> near black
    thick = cv2.erode(t, np.ones((3, 3), np.uint8))               # dark strokes grow by one pixel
    t = 0.65 * t + 0.35 * thick
    t = np.clip(t + 0.5 * (t - cv2.GaussianBlur(t, (0, 0), 1.0)), 0, 1)
    mask = photo_mask_v05(img, paper_bg, grow=True)
    grey = luma(clean_v05(img, gray=True, paper=paper_v06).astype(np.float32)) / 255
    out = t * (1 - mask) + grey * mask
    return np.repeat((out * 255 + 0.5).astype(np.uint8)[..., None], 3, 2)

def bright_color_v06(img):
    """Bright colour: white paper, vivid pen and highlighter colours, darker text."""
    paper_bg = paper_v06(img)
    n = np.clip(img.astype(np.float32) / np.maximum(paper_bg, 24), 0, 1.25)
    mask = photo_mask_v05(img, paper_bg)[..., None]
    y = luma(n)[..., None]
    text = v4.tone(y + (n - y) * 1.7, white=0.90, black=0.28, gamma=1.35)
    pic = vb_pic(n)
    py = luma(pic)[..., None]; pic = np.clip(py + (pic - py) * 1.15, 0, 1)
    out = text * (1 - mask) + pic * mask
    Y = luma(out); out = out + ((Y - cv2.GaussianBlur(Y, (0, 0), 1.2)) * (0.7 - 0.4 * mask[..., 0]))[..., None]
    return (np.clip(out, 0, 1) * 255 + 0.5).astype(np.uint8)

def vb_pic(n):
    pic = np.clip(n / 0.97, 0, None)
    pic = np.where(pic > 0.85, 0.85 + (1 - np.exp(-(pic - 0.85) / 0.15)) * 0.15, pic)
    return np.clip(pic, 0, 1) ** 1.1
enhance_v06 = lambda x: enhance_v05(x, paper=paper_v06)
bw_v06 = lambda x: bw_v05(x, paper=paper_v06)

FILTERS = [("photo", lambda x: x), ("clean_v04", v4.clean_v04), ("clean_v05", clean_v05),
           ("gray_v04", lambda x: v4.clean_v04(x, True)), ("gray_v05", lambda x: clean_v05(x, True)),
           ("bw_v04", v4.bw_v04), ("bw_v05", bw_v05), ("enhance_v04", v4.enhance_v04), ("enhance_v05", enhance_v05),
           ("clean_v06", clean_v06), ("enhance_v06", enhance_v06), ("bw_v06", bw_v06),
           ("clean_v07", clean_v07), ("gray_v07", lambda x: clean_v07(x, True)),
           ("gray_v06", lambda x: clean_v06(x, True)), ("grey_paper_v06", grey_paper_v06), ("bold_text_v06", bold_text_v06), ("bright_color_v06", bright_color_v06)]

def main():
    truth = Truth()
    for tag, crumple in (("", 1.0), ("crumpled_", 2.5)):
        shot = photograph(truth.page, crumple=crumple)
        Image.fromarray(shot).save(f"{OUT}/{tag}visual_photo.jpg")
        print(f"--- {tag or 'creased_'}page")
        for name, fn in FILTERS:
            if only and name not in only and name != "photo": continue
            out = fn(shot)
            if name != "photo": Image.fromarray(out).save(f"{OUT}/{tag}{name}.png")
            r = score(out, truth); report(name, r); prints_rows.append((name, r))
        print("print fidelity (dE vs original; small text SSIM)")
        for name, r in prints_rows: report_prints(name, r)
        prints_rows.clear()

prints_rows = []
only = [a for a in sys.argv[1:] if not a.startswith("--")]

def score_kotlin():
    truth = Truth()
    for tag in ("", "crumpled_"):
        print(f"--- Kotlin, {tag or 'creased_'}page (recommended: {open(f'{OUT}/kotlin/{tag}visual_recommended.txt').read()})")
        for name in ("ENHANCE", "WHITEN", "VIVID", "GRAYSCALE", "GREY_PAPER", "BOLD_TEXT", "BLACK_WHITE"):
            out = np.asarray(Image.open(f"{OUT}/kotlin/{tag}visual_{name}.png").convert("RGB"))
            r = score(out, truth); report(name, r); prints_rows.append((name, r))
        print("print fidelity (dE vs original; small text SSIM)")
        for name, r in prints_rows: report_prints(name, r)
        prints_rows.clear()


# ---------------- v0.8: stroke-preserving tone for handwriting ----------------
def maxf(x, r):
    return cv2.dilate(x, cv2.getStructuringElement(cv2.MORPH_RECT, (2 * r + 1, 2 * r + 1)))

STROKE = dict(r=0.004, sigma=0.0004, hi=5.0, lo=2.0, gain=0.12, cap=0.85, peak=0.002, gmax=4.0, fade=(0.20, 0.45), off=0.60)
def strokes_v08(y, scale_w):
    """Faint handwriting the paper/tone step would whiten. Following the H-DIBCO winners
    (background estimate sized by stroke width, compensation, then contrast intensification):
      1. local background: a max filter a little wider than a pen stroke, so every stroke is
         measured against the paper right next to it (creases and leftover shading cancel);
      2. stroke darkness dl = 1 - y / background, lightly smoothed;
      3. the paper's own noise sigma (robust MAD) sets the thresholds: hysteresis keeps every
         connected trace that reaches 5 sigma somewhere and follows it down to 2 sigma, so
         broken pencil is followed but isolated grain is not;
      4. each stroke is scaled by a gain set from its own peak darkness: faint strokes gain the
         most, already dark print and pen are untouched.
    Wide areas (fills, headings) have no local contrast at stroke scale and are left alone."""
    P = STROKE
    r = max(2, round(scale_w * P["r"]))
    bg = cv2.GaussianBlur(maxf(y, r), (0, 0), r / 2)
    bg = np.maximum(bg, y)
    dl = np.clip(1 - y / np.maximum(bg, 1e-3), 0, 1)
    dl = cv2.GaussianBlur(dl, (0, 0), max(0.6, scale_w * P["sigma"]))
    med = np.median(dl); sigma = 1.4826 * np.median(np.abs(dl - med)) + 1e-4
    # Floors: a clean digital page has almost no noise, and JPEG ringing must not count as ink.
    hi, lo = med + max(P["hi"] * sigma, 0.06), med + max(P["lo"] * sigma, 0.025)
    weak = (dl > lo).astype(np.uint8)
    n, lab = cv2.connectedComponents(weak, connectivity=8)
    seeds = np.unique(lab[dl > hi]); keep = np.zeros(n, bool); keep[seeds] = True; keep[0] = False
    mask = keep[lab]
    soft = np.clip((dl - lo) / max(hi - lo, 1e-4), 0, 1) * mask
    # Contrast intensification per stroke: the gain comes from the stroke's own peak darkness,
    # so a faint trace is scaled up as a whole (its anti-aliased profile kept) while print and
    # pen that are already dark get gain 1 and stay exactly as the tone curve made them.
    d0 = np.maximum(dl - med, 0) * mask
    peak = maxf(d0, max(1, round(scale_w * P["peak"])))
    target = P["cap"] * (1 - np.exp(-peak / P["gain"]))
    lo_p, hi_p = P["fade"]  # strokes this dark already read well: no gain
    target = peak + (target - peak) * np.clip((hi_p - peak) / (hi_p - lo_p), 0, 1)
    g = np.clip(target / np.maximum(peak, 1e-3), 1, P["gmax"])
    # Dark print and pen are left to the tone curve entirely (even gain 1 would darken their soft
    # edges and make text bolder): the boost fades out for strokes peaking above 45-60%.
    dark = np.clip((P["off"] - peak) / (P["off"] - hi_p), 0, 1)
    return np.clip(d0 * g, 0, 1) * soft * dark, mask, dl > lo

def clean_v08(img, gray=False, paper=None, fills=None, vivid=False):
    paper = paper or paper_v07
    if fills is None and paper is paper_v07: fills = fills_v07(img)
    paper_bg = paper(img)
    n = np.clip(img.astype(np.float32) / np.maximum(paper_bg, 24), 0, 1.25)
    mask = photo_mask_v05(img, paper_bg, fills=fills)[..., None]
    if gray: n = np.repeat(luma(n)[..., None], 3, 2)
    y = luma(n)[..., None]
    nt = n if gray else y + (n - y) * (1.7 if vivid else 1.25)
    text = v4.tone(nt, white=TEXT_WHITE[0], black=0.28 if vivid else 0.25, gamma=1.35 if vivid else 1.25)
    # Faint strokes: darken to at least the boosted darkness, keeping their hue.
    D = stroke_darkness_v08(img, paper_bg)
    Yt = luma(text)
    want = 1 - D
    f = np.where(want < Yt, want / np.maximum(Yt, 1e-3), 1)
    text = text * f[..., None]
    pic = vb_pic(n)
    if vivid: py = luma(pic)[..., None]; pic = np.clip(py + (pic - py) * 1.15, 0, 1)
    out = text * (1 - mask) + pic * mask
    Y = luma(out)
    det = Y - cv2.GaussianBlur(Y, (0, 0), 1.2)
    out = out + (det * ((0.7 if vivid else 0.6) - (0.4 if vivid else 0.35) * mask[..., 0]))[..., None]
    return (np.clip(out, 0, 1) * 255 + 0.5).astype(np.uint8)

def long_lines_v08(weak, length):
    """Pixels on straight horizontal or vertical runs at least `length` long (ruled lines,
    margins, table rules). Handwriting never runs that straight for that long."""
    out = np.zeros_like(weak)
    for axis in (1, 0):
        m = weak if axis == 1 else weak.T
        o = out if axis == 1 else out.T
        pos = np.cumsum(np.pad(m, ((0, 0), (1, 0)))[:, :-1] != m, axis=1)  # run number within the row
        rid = pos + np.arange(m.shape[0])[:, None] * (m.shape[1] + 1)
        cnt = np.bincount(rid.ravel(), minlength=rid.max() + 1)
        o |= m & (cnt[rid] >= length)
    return cv2.dilate(out.astype(np.uint8), np.ones((3, 3), np.uint8)) > 0

def stroke_darkness_v08(img, paper_bg):
    """Boosted darkness of faint strokes (see strokes_v08) for every text filter. Ruled lines,
    margins and table rules are left as the tone curve makes them: they are long straight runs,
    which handwriting never is. (A colour test was tried first; phone JPEGs keep colour at half
    resolution, so thin blue lines look grey and it leaked.)"""
    n = np.clip(img.astype(np.float32) / np.maximum(paper_bg, 24), 0, 1.25)
    D, _, weak = strokes_v08(luma(n), img.shape[1])
    return D * ~long_lines_v08(weak, max(20, round(img.shape[1] * 0.04)))

def bw_v08(img):
    """Black & white that keeps faint pencil: the threshold sees boosted strokes."""
    paper_bg = paper_v07(img)
    D = stroke_darkness_v08(img, paper_bg)
    g = unsharp_l(cv2.GaussianBlur(np.clip(luma(np.clip(img.astype(np.float32) / np.maximum(paper_bg, 24), 0, 1.25)), 0, 1), (0, 0), 0.8))
    g = np.minimum(g, 1 - D)
    win = max(15, (img.shape[1] // 60) | 1)
    m = cv2.boxFilter(g, -1, (win, win)); m2 = cv2.boxFilter(g * g, -1, (win, win))
    sd = np.sqrt(np.maximum(m2 - m * m, 0))
    t = np.clip(np.minimum(m * (1 + 0.2 * (sd / 0.5 - 1)), 0.80), 0.40, 0.80)
    text = np.repeat(np.clip((g - t) / 0.08 + 0.5, 0, 1)[..., None], 3, 2)
    mask = photo_mask_v05(img, paper_bg, grow=True)[..., None]
    grey = clean_v08(img, gray=True).astype(np.float32) / 255
    return ((text * (1 - mask) + grey * mask) * 255 + 0.5).astype(np.uint8)

def unsharp_l(x): return v4.unsharp(x, 0.8, 1.5)

def bold_text_v08(img):
    paper_bg = paper_v07(img)
    n = np.clip(luma(img.astype(np.float32) / np.maximum(paper_bg, 24)), 0, 1.25)
    n = np.minimum(n, 1 - stroke_darkness_v08(img, paper_bg))
    t = v4.tone(n, white=0.90, black=0.62, gamma=1.3)
    thick = cv2.erode(t, np.ones((3, 3), np.uint8))
    t = 0.65 * t + 0.35 * thick
    t = np.clip(t + 0.5 * (t - cv2.GaussianBlur(t, (0, 0), 1.0)), 0, 1)
    mask = photo_mask_v05(img, paper_bg, grow=True)
    grey = luma(clean_v08(img, gray=True).astype(np.float32)) / 255
    out = t * (1 - mask) + grey * mask
    return np.repeat((out * 255 + 0.5).astype(np.uint8)[..., None], 3, 2)

FILTERS += [("clean_v08", clean_v08), ("gray_v08", lambda x: clean_v08(x, True)), ("bright_color_v08", lambda x: clean_v08(x, vivid=True)),
            ("bw_v08", bw_v08), ("bold_text_v08", bold_text_v08)]

if __name__ == "__main__":
    score_kotlin() if "--score-kotlin" in sys.argv else main()
