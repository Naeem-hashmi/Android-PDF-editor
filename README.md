# PDF Editor for Android

An iLovePDF-style PDF toolkit as a **fully native Android app** (Kotlin + Jetpack Compose, Material 3).
Every tool runs **on the phone**. The app has **no internet permission**, so documents never leave the device.
It is built to be **screen-reader (TalkBack) friendly** from the start.

## Tools in this version (0.1.0)

| Group | Tool | What it does |
|---|---|---|
| Organize | **Organize PDF** | Page grid with long-press **drag-and-drop**; rotate, duplicate, delete pages; insert blank pages, pages from other PDFs, or images |
| | **Merge PDF** | Combine many PDFs, drag to set order (keeps bookmarks/forms where possible) |
| | **Split PDF** | By ranges (`1-3, 5, 8-`), every N pages, or every page |
| | **Remove pages** / **Extract pages** | Pick pages visually or by typing ranges; extract to one PDF or one per page |
| Optimize | **Compress PDF** | Extreme / Recommended / Less. Re-encodes and downsizes images, Flate-compresses streams, never makes a file bigger |
| Convert to PDF | **Images to PDF** | Photo picker or files; reorder, rotate; A4 / Letter / same-as-image; orientation; margins; EXIF-aware |
| Convert from PDF | **PDF to Word** | Editable `.docx` with headings, paragraphs, bold, page breaks; Urdu paragraphs right-to-left |
| | **PDF to Text** | `.txt` or Markdown `.md` |
| | **PDF to PowerPoint** | `.pptx`, one slide per page, looks exactly like the PDF |
| | **PDF to JPG** | JPG or PNG at 72 / 150 / 300 DPI |
| Edit | **Rotate PDF** | Selected or all pages |
| | **Page numbers** | 6 positions, 4 formats, start number, size; correct on rotated pages |
| | **Watermark** | Text, position (diagonal/center/top/bottom), color, size, opacity |
| Security | **Protect PDF** | AES-256 password, optional print permission |
| | **Unlock PDF** | Remove password/restrictions with the known password |

Also included: “Open with” and “Share to” for PDFs and images, and a result screen with **Open / Share / Save** (single file or all files to a folder).

## How text extraction works (PDF to Word / Text)

Each page is classified first:

* **Digital page** (has stored text): PdfBox reads every character with font size and weight. Lines are grouped into headings and paragraphs by font-size changes and line gaps, and hyphenated words are re-joined. The result is exact.
* **Scanned page** (only an image): the page is rendered at 300 DPI and read with **on-device OCR**:
  * English: **Google ML Kit** Text Recognition (bundled model, offline).
  * Urdu, and English + Urdu: **Tesseract** (`urd` best model + `eng`), shipped inside the APK. ML Kit does not support Arabic script.

“Detect automatically” OCRs only the scanned pages. You can also force OCR on every page, or turn it off.

## Accessibility

* Every drag gesture has a TalkBack equivalent. In the page actions menu: *Move earlier / later / to start / to end, Rotate, Duplicate, Delete*. In file lists: *Move up / down / to top / to bottom, Remove*. Moves are announced (“Moved to position 3 of 12”).
* Pages describe themselves: “Page 2 of 8, originally page 5, rotated 90 degrees, Selected”.
* Pages can also be selected by typing ranges, which is faster than tapping on long documents.
* Option chips are exposed as radio buttons with selected state. Headings are marked for heading navigation.
* Progress is a polite live region (“Page 3 of 10 done · 30%”) with a real progress range.
* Touch targets are at least 48 dp. Colors meet WCAG AA in light and dark themes. Dynamic color is used on Android 12+.

## Build and test

Requirements: JDK 17+ and the Android SDK (platform 36).

```bash
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-arm64-v8a-debug.apk, …
./gradlew assembleRelease        # minified, per-ABI APKs (signed with the debug key for testing)
./gradlew testDebugUnitTest      # 40 JVM/Robolectric tests: engine, conversions, accessibility, screenshots
./gradlew lintDebug
```

Screenshot tests write PNGs of key screens to `app/build/screenshots/`.
Generated Office files from tests are written to `app/build/test-office-output/`.

Before publishing to Google Play, replace the release `signingConfig` in `app/build.gradle.kts` with your own upload key.

## Project layout

```
app/src/main/java/com/naeemhashmi/pdfeditor/
  core/pdf       PdfEngine (merge, assemble, split, numbers, watermark, protect/unlock), PdfCompressor
  core/render    PdfPageRenderer (Android PdfRenderer) + thumbnail cache
  core/text      Digital text extraction and layout grouping
  core/ocr       ML Kit (English) and Tesseract (Urdu) OCR engines
  core/office    DOCX / PPTX / TXT writers (hand-written Office Open XML)
  core/convert   PdfConverter: digital-vs-scanned pipeline, PDF to images and PowerPoint
  core/files     FileStore: SAF import/export, FileProvider sharing
  ui/            Compose screens, navigation, theme, accessible components
```

Libraries: PdfBox-Android (Apache 2.0), Google ML Kit Text Recognition, Tesseract4Android (Apache 2.0), sh.calvin.reorderable (Apache 2.0), Jetpack Compose. No AGPL dependencies.

See [`docs/RESEARCH.md`](docs/RESEARCH.md) for the research behind these choices and the full roadmap.
