"""Many training variants of each real book line: the same text under other scans.

Each variant gets a random scale (font size), blur or sharpening, contrast and paper tone,
noise, a slight tilt, sometimes a hard black-and-white look, and JPEG. The text label is the
transcription of the original line, so the model learns the real printed shapes, not just
synthetic fonts.

  python3 augment_real.py work/real/train work/data2/real 25
"""
import glob, os, random, sys
import numpy as np, cv2


def variant(g, rng):
    a = g.astype(np.float32) / 255
    s = rng.uniform(0.6, 1.4)
    a = cv2.resize(a, (max(8, int(a.shape[1] * s)), max(8, int(a.shape[0] * s))),
                   interpolation=cv2.INTER_AREA if s < 1 else cv2.INTER_CUBIC)
    lo, hi = np.percentile(a, 2), np.percentile(a, 98)
    a = np.clip((a - lo) / max(hi - lo, 0.05), 0, 1)                      # normalise first
    ink, paper = rng.uniform(0, 0.35), rng.uniform(0.75, 1.0)
    a = ink + a * (paper - ink)                                           # new contrast
    k = rng.random()
    if k < 0.35: a = cv2.GaussianBlur(a, (0, 0), rng.uniform(0.4, 1.2))
    elif k < 0.5: a = np.clip(a + 0.6 * (a - cv2.GaussianBlur(a, (0, 0), 1.0)), 0, 1)
    if rng.random() < 0.15: a = np.where(a < (ink + paper) / 2, ink, paper).astype(np.float32)
    if rng.random() < 0.5:
        h, w = a.shape
        M = cv2.getRotationMatrix2D((w / 2, h / 2), rng.uniform(-0.8, 0.8), 1)
        a = cv2.warpAffine(a, M, (w, h), borderValue=float(paper))
    a = a + np.random.default_rng(rng.randint(0, 1 << 30)).normal(0, rng.uniform(0, 0.03), a.shape)
    a = np.clip(a * 255, 0, 255).astype(np.uint8)
    if rng.random() < 0.7:
        _, enc = cv2.imencode(".jpg", a, [cv2.IMWRITE_JPEG_QUALITY, rng.randint(40, 92)])
        a = cv2.imdecode(enc, 0)
    return a


def main(src, dst, n):
    rng = random.Random(9)
    os.makedirs(dst, exist_ok=True)
    count = 0
    for png in sorted(glob.glob(os.path.join(src, "*.png"))):
        g = cv2.imread(png, 0)
        text = open(png[:-4] + ".gt.txt", encoding="utf-8").read()
        name = os.path.basename(png)[:-4]
        for k in range(n):
            out = g if k == 0 else variant(g, rng)
            cv2.imwrite(os.path.join(dst, f"r{name}_{k:02d}.png"), out)
            open(os.path.join(dst, f"r{name}_{k:02d}.gt.txt"), "w", encoding="utf-8").write(text)
            count += 1
    print(f"{count} lines in {dst}")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2], int(sys.argv[3]))
