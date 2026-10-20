"""Character and word error rate of a Tesseract model on a folder of line images (NAME.png +
NAME.gt.txt). Both sides are normalised the same way (Urdu letter forms, no vowel marks or
direction marks, single spaces), so only real reading errors count.

  python3 eval_lines.py TESSDATA_DIR LANG DIR [DIR ...]
"""
import glob, os, subprocess, sys
from concurrent.futures import ThreadPoolExecutor
from rapidfuzz.distance import Levenshtein

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_lines import AERAB, normalise


def clean(s):
    return AERAB.sub("", normalise(s))


def read(tessdata, lang, png):
    r = subprocess.run(["tesseract", png, "-", "--tessdata-dir", tessdata, "-l", lang, "--psm", "7"],
                       capture_output=True, text=True, env={**os.environ, "OMP_THREAD_LIMIT": "1"})
    return r.stdout


def score(tessdata, lang, folder):
    pngs = sorted(glob.glob(os.path.join(folder, "*.png")))
    with ThreadPoolExecutor(os.cpu_count()) as ex:
        hyps = list(ex.map(lambda p: read(tessdata, lang, p), pngs))
    ce = cn = we = wn = 0
    for png, hyp in zip(pngs, hyps):
        ref = clean(open(png[:-4] + ".gt.txt", encoding="utf-8").read())
        hyp = clean(hyp)
        ce += Levenshtein.distance(ref, hyp); cn += len(ref)
        we += Levenshtein.distance(ref.split(), hyp.split()); wn += len(ref.split())
    return ce / cn, we / wn, len(pngs)


if __name__ == "__main__":
    tessdata, lang, *folders = sys.argv[1:]
    for f in folders:
        cer, wer, n = score(tessdata, lang, f)
        print(f"{lang:14s} {os.path.basename(f.rstrip('/')):12s} lines {n:4d}  CER {cer * 100:5.1f}%  WER {wer * 100:5.1f}%", flush=True)
