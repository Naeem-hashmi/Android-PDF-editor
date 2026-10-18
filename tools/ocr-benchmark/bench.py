import subprocess, os, random, math, sys, io, itertools
from PIL import Image, ImageDraw, ImageFont, ImageFilter
random.seed(7)
os.chdir(os.path.dirname(os.path.abspath(__file__)))
LINES = [
 "پاکستان کے شمالی علاقوں میں اس سال غیر معمولی بارشیں ہوئیں",
 "حکومت نے متاثرہ خاندانوں کے لیے امدادی پیکج کا اعلان کیا ہے",
 "تعلیمی اداروں میں نئے داخلوں کا سلسلہ اگلے ماہ سے شروع ہوگا",
 "شہریوں سے گزارش ہے کہ وہ پانی کا استعمال احتیاط سے کریں",
 "اجلاس میں صحت، تعلیم اور روزگار کے منصوبوں پر تفصیلی بات ہوئی",
 "طلبہ کو ہدایت کی گئی ہے کہ وہ اپنے شناختی کارڈ ساتھ لائیں",
 "بازار میں سبزیوں اور پھلوں کی قیمتوں میں نمایاں کمی دیکھی گئی",
 "کتاب پڑھنے کی عادت انسان کی سوچ کو وسیع کرتی ہے",
]
def render(fontfile, px):
    font = ImageFont.truetype(fontfile, px, layout_engine=ImageFont.Layout.RAQM)
    W = 2480; margin = 150
    lh = int(px * (2.3 if 'Nastaliq' in fontfile else 1.8))
    H = margin*2 + lh*len(LINES)
    img = Image.new('L', (W, H), 255); d = ImageDraw.Draw(img)
    for i, line in enumerate(LINES):
        bb = d.textbbox((0,0), line, font=font, direction='rtl', language='ur')
        d.text((W - margin - (bb[2]-bb[0]), margin + i*lh), line, font=font, fill=20, direction='rtl', language='ur')
    return img
def degrade(img, level):
    if level == 0: return img
    w,h = img.size
    grad = Image.linear_gradient('L').resize((w,h)).point(lambda v: 245 - v*55//255)  # shaded paper
    px = Image.composite(img, grad, img.point(lambda v: 255 if v < 128 else 0))
    px = Image.blend(px.convert('L'), grad, 0.0)
    out = Image.new('L', (w,h)); a = px.load(); o = out.load()
    noise = 6 * level
    for y in range(0, h):
        for x in range(0, w):
            v = a[x,y]
            if v > 128: v = min(255, max(0, int(grad.getpixel((x,y)) + random.gauss(0, noise))))
            o[x,y] = v
    out = out.filter(ImageFilter.GaussianBlur(0.6 * level)).rotate(0.8 * level, fillcolor=230, resample=Image.BICUBIC)
    # Phone-camera resolution loss, then JPEG.
    small = out.resize((int(w*0.75), int(h*0.75)), Image.BILINEAR)
    buf = io.BytesIO(); small.save(buf, 'JPEG', quality=55); buf.seek(0)
    return Image.open(buf).convert('L').resize((w,h), Image.BICUBIC)
def whiten(img):
    w,h = img.size
    sw = max(16, min(160, w//24)); sh = max(16, h*sw//w)
    small = img.resize((sw, sh), Image.BILINEAR)
    for _ in range(3): small = small.filter(ImageFilter.MaxFilter(5))
    for _ in range(2): small = small.filter(ImageFilter.BoxBlur(2))
    bg = small.resize((w,h), Image.BILINEAR)
    a = img.load(); b = bg.load(); out = Image.new('L', (w,h)); o = out.load()
    for y in range(h):
        for x in range(w):
            v = min(255, a[x,y]*255 // max(48, b[x,y]))
            o[x,y] = 255 if v >= 232 else max(0, min(255, (v-24)*255//208))
    return out
def lev(a, b):
    prev = list(range(len(b)+1))
    for i, ca in enumerate(a, 1):
        cur = [i]
        for j, cb in enumerate(b, 1):
            cur.append(min(prev[j]+1, cur[j-1]+1, prev[j-1] + (ca != cb)))
        prev = cur
    return prev[-1]
def norm(s):
    s = s.replace('ي','ی').replace('ك','ک').replace('ى','ی').replace('ه','ہ').replace('‌','').replace('‍','')
    return ''.join(ch for ch in s if not ch.isspace() and ch not in '،.,۔')
TRUTH = norm(''.join(LINES))
def ocr(img, lang, psm, scale=1.0):
    if scale != 1.0: img = img.resize((int(img.width*scale), int(img.height*scale)), Image.LANCZOS)
    img.save('in.png', dpi=(int(300*scale),)*2)
    r = subprocess.run(['tesseract', 'in.png', '-', '--tessdata-dir', 'tessdata', '-l', lang, '--psm', str(psm), '-c', 'preserve_interword_spaces=1'], capture_output=True, text=True)
    return r.stdout
def cer(text): return lev(norm(text), TRUTH) / len(TRUTH)
results = []
for fontname, fontfile in [('Nastaliq', 'NotoNastaliqUrdu-Regular.ttf'), ('Naskh', 'NotoNaskhArabic-Regular.ttf')]:
    clean = render(fontfile, 46)   # ~11pt at 300 DPI
    for level in (0, 1, 2):
        page = degrade(clean, level)
        variants = [
            ('urd best, raw, psm3', page, 'urd', 3, 1.0),
            ('urd best, whiten, psm3', whiten(page), 'urd', 3, 1.0),
            ('urd best, whiten, psm6', whiten(page), 'urd', 6, 1.0),
            ('urd best, whiten, 400dpi', whiten(page), 'urd', 3, 4/3),
            ('urd fast, whiten', whiten(page), 'urd_fast', 3, 1.0),
            ('script/Arabic, whiten', whiten(page), 'Arabic', 3, 1.0),
            ('urd+eng, whiten', whiten(page), 'urd+eng', 3, 1.0),
        ]
        for name, img, lang, psm, sc in variants:
            t = ocr(img, lang, psm, sc)
            c = cer(t)
            results.append((fontname, level, name, c))
            print(f"{fontname:8} noise={level} {name:28} CER={c*100:5.1f}%", flush=True)
        if level == 2 and fontname == 'Nastaliq':
            page.save('sample_nastaliq_noisy.png'); whiten(page).save('sample_nastaliq_whitened.png')
            print('SAMPLE OCR:', ocr(whiten(page), 'urd', 3, 4/3)[:300])
