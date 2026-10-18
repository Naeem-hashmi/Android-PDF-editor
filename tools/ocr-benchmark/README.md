# Urdu OCR benchmark

Renders Urdu text in Nastaliq and Naskh fonts, degrades it like a phone scan (shaded paper,
noise, blur, slight tilt, resolution loss, JPEG), runs Tesseract with different settings and
reports the character error rate (CER).

```bash
sudo apt-get install tesseract-ocr        # 5.3+
pip install pillow                        # with libraqm for Urdu shaping
mkdir -p tessdata && cp ../../app/src/main/assets/tessdata/*.traineddata tessdata/
curl -L -o tessdata/urd_fast.traineddata https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/urd.traineddata
curl -L -o tessdata/Arabic.traineddata https://raw.githubusercontent.com/tesseract-ocr/tessdata_best/main/script/Arabic.traineddata
# fonts: NotoNastaliqUrdu-Regular.ttf and NotoNaskhArabic-Regular.ttf next to bench.py
python3 bench.py
```

Results are in [`docs/URDU_OCR.md`](../../docs/URDU_OCR.md).
