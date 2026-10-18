# On-Device Android PDF Editor: Research and Recommendation

Goal: an iLovePDF-style toolkit as a **native Android app**. Every operation runs **on the device** with no server. It must have a high-quality UI and work fully with **TalkBack** (screen reader).

---

## 1. Framework options

| Criterion | Native (Kotlin + Jetpack Compose) | Flutter | React Native |
|---|---|---|---|
| PDF engine access | Direct: `PdfRenderer`, `PdfDocument`, PdfBox-Android, PDFium, qpdf (NDK), ML Kit | Through plugins: `pdfrx` (PDFium), `pdf`, `syncfusion_flutter_pdf`, `pdf_manipulator` | Through JS/native modules: `pdf-lib` (pure JS), `react-native-pdf` (viewer). Heavy work needs custom native modules anyway |
| Large-file performance | Best. Streams files, uses coroutines and WorkManager | Good (FFI to PDFium) | Weakest. Bytes cross the JS bridge, and `pdf-lib` loads the whole file into memory |
| TalkBack | Best. Compose semantics, `customActions` (e.g. "Move page left"), live regions, traversal order | Good with `Semantics`, but custom drag/drop needs extra work | OK. `accessibilityActions` exist, but drag/drop libraries are often inaccessible |
| Material 3 / native look | First class | Imitated | Imitated |
| Office conversions (PPT/Word to PDF) | Possible in Kotlin (OOXML parsing + Canvas) | Would need native code anyway | Would need native code anyway |
| Can be built and tested in this cloud environment | Yes: Gradle + Android SDK downloads work. Unit, Robolectric and Compose UI tests run here (no emulator: no KVM) | Flutter SDK downloadable; same no-emulator limit | Node available; same no-emulator limit |

**Recommendation: fully native Kotlin + Jetpack Compose (Material 3).**
Every hard part (rendering, compression, OCR, Office conversion, accessibility) ends up in Android-native code even with Flutter or React Native. Going native removes a layer and gives the best TalkBack support.

---

## 2. On-device library landscape (Android)

| Library | Purpose | License | Notes |
|---|---|---|---|
| `android.graphics.pdf.PdfRenderer` (platform) | Render pages to bitmaps (thumbnails, viewer, PDF to JPG) | Platform | Fast. API 35+ adds text, search and forms |
| `android.graphics.pdf.PdfDocument` (platform) | Create PDFs by drawing on a Canvas (images to PDF, Office to PDF) | Platform | No editing of existing files |
| **androidx.pdf** (`pdf-viewer-fragment`, `pdf-core`, `pdf-ocr-play-services`) | Viewer, search, form fill, ink annotations (`EditablePdfViewerFragment`) | Apache 2.0 | 1.0.0-beta01 (Aug 2026). Editing APIs still `@ExperimentalPdfApi` |
| **PdfBox-Android** (`com.tom-roush:pdfbox-android:2.0.27.0`) | Merge, split, reorder, rotate, delete/insert pages, watermark, page numbers, text extraction, encrypt/decrypt, metadata, form fields, re-encode images (compression) | Apache 2.0 | The core manipulation engine. Pure Java |
| PDFium (via `pdfium-android` forks / pdfrx) | High-fidelity rendering | BSD/Apache | Alternative renderer |
| **qpdf** (NDK build) | Structural compression (object streams), linearize, repair, encryption | Apache 2.0 | Optional native addition for "Repair PDF" and better compression |
| **ML Kit Text Recognition v2** | On-device OCR, used for "OCR PDF" and searchable scans | Free (Google) | Bundled model works offline |
| **ML Kit Document Scanner** (`GmsDocumentScanning`) | Camera scan, edge detection, crop, JPEG/PDF output | Free (Google Play services) | Ready-made "Scan to PDF" |
| Tesseract4Android | OCR alternative without Play services | Apache 2.0 | Larger APK |
| MuPDF | Rendering + editing | **AGPL** / commercial | Avoid unless the app is open-sourced under AGPL |
| iText 7/8 | Full manipulation | **AGPL** / commercial | Avoid (license) |
| Ghostscript | Compression | **AGPL** | Avoid |
| Apache POI | Read/write DOCX/XLSX/PPTX | Apache 2.0 | No PDF rendering on Android (needs `java.awt`). Use only as a parser/writer, or write OOXML directly |
| LibreOffice / Collabora Android core | High-fidelity Office to PDF | MPL 2.0 | Adds about 100+ MB. Large NDK build. Optional "high-fidelity" module |
| Commercial: Apryse, Nutrient (PSPDFKit), ComPDFKit, Aspose, Syncfusion | Everything, including Office to PDF on device | Paid | Fastest route to high-fidelity Office conversion, at a licence cost |
| UI helpers: `sh.calvin.reorderable` (Compose drag-to-reorder for grids), Coil (thumbnails), WorkManager (long jobs), Storage Access Framework | UI and infra | Apache 2.0 | — |

### How each "hard" feature works on device
- **Compress PDF:** PdfBox walks every image XObject, downsamples it (e.g. to 150/96/72 DPI) and re-encodes it as JPEG at the chosen quality. It also removes unused objects and metadata. qpdf can then optionally add object streams. Three presets are offered: Low / Recommended / Extreme.
- **PowerPoint to PDF:** unzip the PPTX and parse the slide XML (shapes, text, images, fills). Draw each slide onto a `PdfDocument` Canvas. Basic slides get good fidelity; SmartArt, charts and animations are approximated. LibreOffice core or a commercial SDK is the high-fidelity upgrade path.
- **PDF to PowerPoint:** render each page with `PdfRenderer` as a slide image. Optionally overlay text boxes extracted with PdfBox (with positions). Write the PPTX (OOXML zip) directly.
- **Word to PDF:** parse DOCX into HTML (Kotlin OOXML parser), then convert with `WebView.createPrintDocumentAdapter` to PDF, all offline. **PDF to Word:** use PdfBox text extraction with positions to build a DOCX of paragraphs and images.
- **Excel to PDF / PDF to Excel:** parse XLSX into a table, then HTML, then PDF. For PDF to Excel, detect tables heuristically from text positions.
- **Images to PDF:** use the photo picker or SAF to choose images. Reorder, rotate and crop them, then pick page size (A4/Letter/fit), margins and orientation, and write the file with `PdfDocument`.

---

## 3. Full tool list (iLovePDF parity, all offline)

### Organize
1. Merge PDF
2. Split PDF (by range, every N pages, or extract selected)
3. Remove pages
4. Extract pages
5. **Organize PDF**: drag-and-drop page grid to reorder, rotate, delete, duplicate, insert blank page, insert pages from another PDF or images
6. Add pages (blank / from PDF / from images)
7. Scan to PDF (ML Kit Document Scanner)

### Optimize
8. Compress PDF (3 levels, with before/after size)
9. Repair PDF (PdfBox lenient load + re-save / qpdf)
10. OCR PDF (ML Kit, adds an invisible text layer)

### Convert to PDF
11. JPG/PNG/WebP/HEIC (images) to PDF
12. Word to PDF
13. PowerPoint to PDF
14. Excel to PDF
15. HTML / web page to PDF (WebView print, page must be loaded on device)
16. Text to PDF

### Convert from PDF
17. PDF to JPG/PNG (per page or extract embedded images)
18. PDF to Word
19. PDF to PowerPoint
20. PDF to Excel
21. PDF to PDF/A (partial: embed fonts, add XMP and output intent. Full validation is hard)
22. PDF to Text / Markdown

### Edit
23. Edit PDF: add text, images, shapes, freehand ink, highlight (androidx.pdf ink + PdfBox content streams)
24. Rotate PDF
25. Add page numbers
26. Add watermark (text/image, opacity, position)
27. Crop PDF
28. Sign PDF (drawn/typed/image signature placed on the page. Optional PKCS#7 digital signature)
29. Fill forms (AcroForm)
30. Compare PDF (side-by-side render + text diff)
31. Redact PDF (true redaction: remove the text and paint a box)

### Security
32. Protect PDF (AES-256 password)
33. Unlock PDF (with known password)
34. Remove/edit metadata

### Viewer and app essentials
35. Fast viewer with search, thumbnails, night mode
36. Recent files, share sheet, "Open with" intent handling
37. Batch processing and simple workflows (chain tools)

Not feasible fully offline at iLovePDF quality: **AI Summarizer and Translate**. These would need an on-device model such as Gemini Nano (AICore) on supported phones, so they are optional and device-dependent.

---

## 4. Accessibility plan (TalkBack-first)
- Every page thumbnail has `contentDescription = "Page 3 of 12"` and a selected state.
- Drag-and-drop **always has an accessible equivalent**: semantics `customActions` "Move left/right", "Move to start/end", "Move to position…", "Rotate", "Delete". After a move, a live-region announcement says "Page 3 moved to position 1".
- Minimum 48dp touch targets, dynamic font scaling, WCAG AA contrast in light and dark themes, no meaning carried by color alone.
- Long operations show determinate progress with `LiveRegion` announcements ("Compressing, 40%" … "Done, saved 2.3 MB").
- Accessibility is checked in CI with Compose UI tests and the Accessibility Test Framework (Espresso `AccessibilityChecks` / Robolectric).

## 5. Proposed architecture
- Kotlin, Jetpack Compose, Material 3, single-activity app with Navigation, Hilt, coroutines and WorkManager.
- Modules: `core-pdf` (PdfBox wrapper, compress, merge…), `core-render` (PdfRenderer thumbnails cache), `core-office` (OOXML read/write), `feature-*` per tool, `app`.
- Files use SAF/MediaStore with no broad storage permission, and the app has **no INTERNET permission**, which guarantees on-device processing.
- minSdk 26, targetSdk 36.

## 6. What can be verified in this cloud environment
- Download the Android SDK, build a debug APK with Gradle, and run JVM unit tests on the PDF engine (merge/split/compress against real sample files).
- Run Robolectric + Compose UI tests, including accessibility checks.
- **Not possible here:** an emulator (no KVM). Real-device testing has to be done by you on a phone.

---

## 7. How text is extracted (digital vs scanned PDFs)

Decision: **native Kotlin + Jetpack Compose** (confirmed).

A PDF page can hold text in two very different ways. The app checks every page and picks the right path **per page**, so a mixed PDF (some typed pages, some scanned) still works.

### Step 1: Classify each page
- Use PdfBox `PDFTextStripper` to count the real characters on the page, and check whether one image covers most of the page.
- **Digital page:** it has real text (e.g. exported from Word). Go to path A.
- **Scanned page:** it has no or very little text, plus a full-page image. Go to path B (OCR).
- **Already-OCR'd page:** it has an invisible text layer over an image. Path A works, with an optional "re-OCR" setting.

### Path A: digital text (exact, fast)
- PdfBox reads every glyph with its **font, size, bold/italic, color and exact x/y position** (`TextPosition`).
- The layout analyser groups glyphs into words, then lines, then **paragraphs/columns** (by gaps and alignment), and finds headings (bigger or bold font), bullet lists and tables (aligned columns and ruling lines).
- Embedded images are pulled out as-is.
- The output text is character-exact, so no recognition errors are possible.

### Path B: scanned page (OCR on device)
1. Render the page with `PdfRenderer` at about 300 DPI.
2. Pre-process it: grayscale, deskew (straighten tilt), denoise, contrast/binarize. *(v0.1 relies on the OCR engines' built-in binarization; explicit deskew/denoise is on the roadmap.)*
3. Run OCR:
   - **ML Kit Text Recognition v2** (bundled model, fully offline, about 38 MB per script) covers **Latin, Chinese, Devanagari, Japanese and Korean**. It returns blocks, then lines, then words, each with a bounding box and confidence. It is very fast.
   - **ML Kit does not support Arabic script (Arabic/Urdu/Persian).** For those languages the app uses **Tesseract (Tesseract4Android, Apache 2.0)** with `ara`/`urd`/`fas` trained data. Language packs are bundled, or delivered via Play Asset Delivery, so the app still needs no INTERNET permission. The user picks the document language, or it is auto-detected.
4. Words and their boxes go into the **same layout analyser as path A**, so the rest of the pipeline is identical.
5. Low-confidence words are kept and flagged, and the user can review them.

Limits: OCR quality depends on scan quality. Handwriting, blurred or very low-res scans and complex tables will have errors. Fonts can't be read from an image, so OCR output uses a close standard font with approximate size and bold.

### Step 2: Write the target format (same for both paths)
| Target | How the extracted content is used |
|---|---|
| **Word (.docx)** | Paragraphs become `w:p` with runs (font, size, bold, italic, color), headings become Heading styles, lists become numbering, tables become `w:tbl`, and images are placed inline. Two modes: **Flowing** (editable, reflows: the default) or **Exact layout** (each block in a positioned frame, looks identical but harder to edit) |
| **PowerPoint (.pptx)** | Each PDF page becomes one slide (slide size = page aspect ratio). Modes: **Editable**: each text block becomes a positioned text box, and images become picture shapes. For scanned pages: page image as background + editable text boxes on top. **Image only**: page picture per slide (perfect look, not editable) |
| **Excel (.xlsx)** | The table detector (ruling lines from vector paths, or aligned text columns) produces a grid, and each cell is written to a sheet cell. Numbers and dates are typed. One sheet per table or per page |
| **Text / Markdown** | Paragraphs in reading order. Markdown also keeps headings, lists and tables |
| **Searchable PDF (OCR PDF)** | The original scan image stays untouched. OCR words are written **invisibly** (PDF text render mode 3) at their exact positions, so the PDF becomes searchable, selectable and readable by TalkBack |

### Accessibility bonus
OCR also makes scanned PDFs **readable by screen readers** (path B + "OCR PDF"). The app's own viewer reads pages aloud via TalkBack using the extracted text.
