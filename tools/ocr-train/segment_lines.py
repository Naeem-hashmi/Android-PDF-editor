"""Cuts real book pages into text-line images for transcription and training.

The page is straightened (the angle that makes the row profile sharpest), ink is found with a
local threshold, and things that are not text are ignored: anything touching the image edge
(phone status bars, page borders), and very tall shapes (decorative frames). Rows of ink then
become lines. Thin rows (loose dots and vowel marks) join the nearest line, and rows much
taller than usual are split at their faintest point. Nastaliq lines often touch, which is why.

  python3 segment_lines.py work/real/pages work/real/lines
writes lines/pNN_LL.png, plus pNN_overview.png with numbered boxes for checking.
"""
import glob, os, sys
import numpy as np, cv2


def ink_mask(g):
    ink = cv2.adaptiveThreshold(g, 1, cv2.ADAPTIVE_THRESH_MEAN_C, cv2.THRESH_BINARY_INV, 41, 18)
    n, lab, st, _ = cv2.connectedComponentsWithStats(ink, connectivity=8)
    h, w = g.shape
    keep = np.ones(n, bool); keep[0] = False
    heights = st[1:, cv2.CC_STAT_HEIGHT]
    typical = np.median(heights[heights > 3]) if (heights > 3).any() else 10
    for i in range(1, n):
        x, y, bw, bh, a = st[i]
        if x <= 1 or y <= 1 or x + bw >= w - 1 or y + bh >= h - 1: keep[i] = False      # edges, bars
        elif bh > 8 * typical or bw > 0.9 * w and bh > 2 * typical: keep[i] = False      # frames
        elif a < 3: keep[i] = False                                                       # specks
    return keep[lab].astype(np.uint8)


def deskew(g):
    ink = ink_mask(g)
    best, angle = -1, 0.0
    for a in np.arange(-3, 3.01, 0.2):
        M = cv2.getRotationMatrix2D((g.shape[1] / 2, g.shape[0] / 2), a, 1)
        r = cv2.warpAffine(ink, M, (g.shape[1], g.shape[0]), flags=cv2.INTER_NEAREST)
        v = np.var(r.sum(1).astype(np.float64))
        if v > best: best, angle = v, a
    M = cv2.getRotationMatrix2D((g.shape[1] / 2, g.shape[0] / 2), angle, 1)
    return cv2.warpAffine(g, M, (g.shape[1], g.shape[0]), flags=cv2.INTER_CUBIC, borderValue=255), angle


def lines(g):
    ink = ink_mask(g)
    prof = cv2.GaussianBlur(ink.sum(1).astype(np.float32).reshape(-1, 1), (1, 0), 2).ravel()
    on = prof > max(2.0, 0.08 * np.percentile(prof[prof > 0], 90)) if (prof > 0).any() else prof > 0
    bands, y = [], 0
    while y < len(on):
        if on[y]:
            s = y
            while y < len(on) and on[y]: y += 1
            bands.append([s, y])
        y += 1
    if not bands: return []
    hs = np.array([b - a for a, b in bands]); med = np.median(hs[hs > np.percentile(hs, 30)])
    # Dense pages (tight leading, watermarks, tilt) merge many lines into a few bands, so the
    # median band height is not a line height. The line pitch from the profile's
    # autocorrelation is reliable either way; when it is clearly smaller, use it.
    q = prof - prof.mean(); ac = np.correlate(q, q, "full")[len(q) - 1:]
    lo_p = max(12, int(0.01 * len(prof)))
    if len(ac) > 3 * lo_p:
        pitch = lo_p + int(np.argmax(ac[lo_p:len(ac) // 3]))
        if pitch < 0.8 * med: med = 0.8 * pitch
    # Thin bands (dots, marks): join the closer neighbour.
    merged = True
    while merged and len(bands) > 1:
        merged = False
        for i, (a, b) in enumerate(bands):
            if b - a < 0.45 * med:
                j = i - 1 if i == len(bands) - 1 or (i > 0 and a - bands[i - 1][1] < bands[i + 1][0] - b) else i + 1
                lo, hi = min(i, j), max(i, j)
                bands[lo] = [min(bands[lo][0], bands[hi][0]), max(bands[lo][1], bands[hi][1])]
                del bands[hi]; merged = True
                break
    # Tall bands (touching lines): split at the faintest rows.
    out = []
    for a, b in bands:
        k = int(round((b - a) / med))
        if k >= 2:
            cuts = [a]
            for m in range(1, k):
                c = a + int((b - a) * m / k); r = int(med * 0.3)
                cuts.append(c - r + int(np.argmin(prof[c - r:c + r + 1])))
            cuts.append(b)
            out += [[cuts[i], cuts[i + 1]] for i in range(k)]
        else:
            out.append([a, b])
    boxes = []
    for a, b in out:
        cols = np.where(ink[a:b].sum(0) > 0)[0]
        if len(cols) < 5: continue
        pad = int(0.15 * (b - a)) + 4
        boxes.append((max(0, cols[0] - pad), max(0, a - pad), min(g.shape[1], cols[-1] + pad), min(g.shape[0], b + pad)))
    return boxes


def main(src, dst):
    os.makedirs(dst, exist_ok=True)
    for f in sorted(glob.glob(os.path.join(src, "*.jpg"))):
        name = os.path.splitext(os.path.basename(f))[0]
        g, angle = deskew(cv2.imread(f, 0))
        boxes = lines(g)
        view = cv2.cvtColor(g, cv2.COLOR_GRAY2BGR)
        for k, (x0, y0, x1, y1) in enumerate(boxes, 1):
            cv2.imwrite(os.path.join(dst, f"{name}_{k:02d}.png"), g[y0:y1, x0:x1])
            cv2.rectangle(view, (x0, y0), (x1, y1), (0, 0, 255) if k % 2 else (255, 0, 0), 2)
            cv2.putText(view, str(k), (4, (y0 + y1) // 2 + 8), cv2.FONT_HERSHEY_SIMPLEX, 0.8, (0, 140, 0), 2)
        cv2.imwrite(os.path.join(dst, f"{name}_overview.png"), view)
        print(f"{name}: {len(boxes)} lines, tilt {angle:+.1f}°")


if __name__ == "__main__":
    main(*sys.argv[1:3])
