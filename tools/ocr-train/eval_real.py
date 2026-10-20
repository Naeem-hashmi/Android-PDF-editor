"""Per-page character error rate on the real transcribed book lines (work/real/{train,test}).

  python3 eval_real.py TESSDATA_DIR LANG [TESSDATA_DIR LANG ...]
"""
import glob, os, sys
from collections import defaultdict
from concurrent.futures import ThreadPoolExecutor
from rapidfuzz.distance import Levenshtein

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from eval_lines import clean, read

HERE = os.path.dirname(os.path.abspath(__file__))
pngs = sorted(glob.glob(os.path.join(HERE, "work/real/t*/p??_??.png")))
models = list(zip(sys.argv[1::2], sys.argv[2::2]))
rows = defaultdict(dict)
for tessdata, lang in models:
    with ThreadPoolExecutor(os.cpu_count()) as ex:
        hyps = list(ex.map(lambda p: read(tessdata, lang, p), pngs))
    per = defaultdict(lambda: [0, 0, 0, 0])
    for png, hyp in zip(pngs, hyps):
        ref = clean(open(png[:-4] + ".gt.txt", encoding="utf-8").read()); hyp = clean(hyp)
        split = os.path.basename(os.path.dirname(png)); page = os.path.basename(png)[:3]
        for key in (f"{page} ({split})", f"ALL {split}"):
            e = per[key]
            e[0] += Levenshtein.distance(ref, hyp); e[1] += len(ref)
            e[2] += Levenshtein.distance(ref.split(), hyp.split()); e[3] += len(ref.split())
    for key, (ce, cn, we, wn) in per.items(): rows[key][(tessdata, lang)] = (ce / cn, we / wn)
print("page".ljust(14) + "".join(f"{os.path.basename(t.rstrip('/')) + '/' + l:>20s}" for t, l in models) + "   (CER / WER)")
for key in sorted(rows):
    print(key.ljust(14) + "".join(f"{rows[key][m][0]*100:9.1f}% /{rows[key][m][1]*100:5.1f}%" for m in models))
