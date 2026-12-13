# Pagewell – PDF tools for Android

*The app name is set in one place (`app/src/main/res/values/strings.xml`) and the output folder follows it.*

A PDF and document toolkit as a **fully native Android app** (Kotlin, Jetpack Compose, Material 3).
Offline document tools run **on the phone**. Optional AI OCR sends selected page images to a provider you configure; online HTML resources require an explicit opt-in. It is designed to be
**screen-reader (TalkBack) friendly** throughout.

## Download Pagewell

[**Download the latest Android APK (ARM64)**](https://github.com/Naeem-hashmi/Android-PDF-editor/releases/latest/download/pagewell-arm64-v8a.apk) · [Older 32-bit phones (ARMv7)](https://github.com/Naeem-hashmi/Android-PDF-editor/releases/latest/download/pagewell-armeabi-v7a.apk) · [Universal APK](https://github.com/Naeem-hashmi/Android-PDF-editor/releases/latest/download/pagewell-universal.apk)

Free, Android 10 or later. ARM64 is the smaller download for most current phones; choose Universal if unsure. [Latest release and changes](https://github.com/Naeem-hashmi/Android-PDF-editor/releases/latest). Direct-install builds support verified in-app updates; Android confirms installation. Keep Play Protect enabled.

The public website source is in `website/`, including downloads, the last five release notes, Help, FAQs, Support, Privacy and Terms. Its links remain usable without JavaScript; optional live GitHub metadata refresh keeps download details current. The release workflow regenerates the saved download/history pages after publication. Vercel hosting still needs an available authorized deployment connection; no live domain is claimed here. GitHub downloads require a public release source if this code repository becomes private.

The upcoming 0.23 refinement covers deletion from partial selections, compact page/audio controls, saved reading positions, native DOCX table grids, clearer voice labels/testing and resumable audio-export retries. These changes are in development until the matching release is published and verified.

<!-- PAGEWELL_LATEST_START -->
### Latest published update

**Version 0.22.0** · 2026-12-13

- Read aloud with installed Android speech engines, actual languages and voices, sentence controls, speed and optional next-page playback. Export available text as WAV audio.
- Create searchable notes while reading; keep document/page links and access notes from the bottom navigation. Settings moves to main-screen headers.
- Choose OCR method and a tested AI model per document without changing the app default. AI processes scanned pages with digital footers; saved recognition and user edits are retained on resume.
- Simpler OCR setup: provider, current model discovery, image test and Apply. Batch/image options and provider usage have their own pages; model refresh is in the model-list header.
- Swipe pages and file/task tabs across the full content area, including blank space. Accessible next/previous controls remain available.
- Compact header search and aligned settings rows. Save as and PDF tools move to More; task-data deletion is separate from removing history.
- What&#x27;s new appears as readable points. Verified update downloads open Android’s installer automatically once; Android still asks you to confirm installation.
<!-- PAGEWELL_LATEST_END -->

## App structure

**Bottom navigation:** Tools · Files · **Scan** (centre button) · Tasks · Notes. Settings stays at the end of primary-screen headers; tablets use the same destinations in a navigation rail.

* **Tools**: 31 tools in six groups, three per row, with search inside the header, plus the tasks currently running. Every tool header has a **?** button with friendly step-by-step help.
* **Files** and **Tasks**: search lives in the header (a search icon that opens a field). Every filter and sort choice is in one filter menu in the header, so the list starts at the top of the screen.
  * Each row has a ⋮ menu: Open with another app, Share, Add or arrange pages, Use a tool, Rename, Delete from phone. Available actions are also TalkBack actions on the row.
  * Long-press (or the Select action) starts multi-select. The header then offers Select all, Share and Delete.
  * Tapping a finished task opens its PDF straight away. Deleting a task's file removes it from the phone, not just from the list.
* **PDF viewer**: an **Add pages** button is fixed at the bottom right.
* **Files**: a small file manager. It has four sources:
  * files this app saved;
  * recently opened files;
  * every document on the phone (needs optional *All files access*, Android 11+);
  * a folder you choose with Android’s folder picker.
  You can filter by type and folder, sort, search, open, share, rename, delete, or send a file to a tool.
* **Scan**: Pagewell's own document camera.
  * The shutter is manual by default. A gallery button beside it adds photos you already have. **Auto capture** is an optional switch (off by default) that takes the photo once the page holds steady.
  * A live green outline marks the detected page, and a spoken status line ("Page found…") guides TalkBack users. Torch included.
  * Each photo is flattened from its detected corners (perspective correction). You can adjust the corners in **Crop** at any time.
  * Filters: Original, Auto enhance, Clean color, Bright color, Clean grey, Grey paper, Bold text, Black & white. All but Original flatten shadows and creases.
  * Handwriting is never lost: faint pencil and light pen are found stroke by stroke and made darker in every text filter, while ruled lines and printed text stay as they are.
  * Every page gets **its own filter**, preset to the one recommended for it, so filters are never applied to the whole document unless you choose **Use for all pages**.
  * Pages open in the shared page editor (below). You save as a PDF or as images; text can be made searchable later with OCR PDF.
  * Google's scanner can be chosen in Settings instead; it always starts in auto capture.
* **Page editor** (shared by Scan and Organize):
  * a checkbox on every page, with Select all / Clear on top and page actions at the bottom (rotate, filter, copy, delete);
  * tap a page to open the full-screen viewer: swipe or use Previous / Next, pinch to zoom;
  * the viewer has per-page filters (with a *Recommended* mark), rotate, crop, retake, copy and delete;
  * filters also work on PDF pages: a scanned PDF can be cleaned to white paper and crisp text.
* **Tasks**: every job runs in the background (WorkManager + a progress notification) and keeps going if you leave the app.
  * Filter tasks by status or tool, and search them.
  * Retry failed tasks, cancel running ones.
  * Each finished task offers Open / Share for its files.
* **Notes**: create notes while reading, search saved note text, and reopen the linked source document or recognized PDF page. Notes are stored privately on the device.
* **Read aloud**: a compact sentence player uses installed Android speech engines and their available voices, with speed, seek and optional next-page playback. Export available text as WAV through Android’s save picker. Network voices follow the selected engine’s privacy policy.
* **Settings**:
  * theme and wallpaper colours;
  * default OCR language and Accurate mode;
  * storage location, All files access, notifications;
  * clearing the task history;
  * privacy policy and licences.

* **Add pages**: a **+** button in the PDF viewer, in Organize and on finished tasks adds pages to a saved PDF by scanning, from photos, from another PDF or as a blank page.

Results are saved automatically to **`Documents/Pagewell/<tool folder>`**, for example `Documents/Pagewell/Compressed`. They stay there if the app is uninstalled. Temporary working copies live in app-private storage and are cleaned up automatically.

## Tools

| Group | Tools |
|---|---|
| Organize | Organize PDF (tap page → full-screen preview, long-press drag, select button, rotate/duplicate/delete, add blank/PDF/photo pages) · Merge · Split · Remove pages · Extract pages · Compare PDF (visual + word diff report) |
| Optimize | Compress (3 levels) · OCR PDF (invisible text layer → searchable, TalkBack-readable) · Repair PDF |
| Convert to PDF | Scan to PDF · Images to PDF (photo picker, filters, reorder with drag or Up/Down/More) · Word to PDF · PowerPoint to PDF · Excel to PDF |
| Convert from PDF | Read & extract text (in-app reader, page by page, editable, save as TXT/DOCX/MD) · PDF to Word · PDF to PowerPoint (editable text boxes or exact pictures) · PDF to Excel (table detection) · PDF to JPG/PNG · PDF to PDF/A |
| Edit & sign | Edit PDF (text, images, pen, highlighter, box, oval, line, arrow, undo/redo) · Sign PDF (draw, type or reuse a signature) · Fill forms · Rotate · Page numbers (incl. Urdu numbering) · Watermark (English or Urdu) · Crop (with auto-detect) |
| Security | Protect (AES-256) · Unlock · Redact (true redaction, with find-text) · Document properties (edit or strip metadata) |

**PDF viewer**:
* continuous page-by-page scrolling, two-finger zoom, go to page and text search;
* rename, share, and open with another app;
* **Recognize text** with per-document offline/AI method selection; tools, inversion, search, sharing and navigation options in More.

**Open with / Share to**: choosing Pagewell for a supported document opens it directly. Reading, editing, sharing and format-specific tools are available from its header and More menu.

**Leaving with unsaved work** (back button, gesture or arrow) asks *Discard your changes?* first.

## Read documents

From Files or Android's **Open with** menu, Pagewell can open TXT, Markdown, HTML,
DOCX, PPTX, and XLSX. The reader exposes headings, paragraphs, slide titles and
spreadsheet cells as separate TalkBack targets. **Go to section** jumps between
headings, slides, or sheets. **Open another document** opens a new reader, and
Android Back returns to the previous one.

HTML is read offline and scripts and page resources are ignored. Office files
are presented as readable content. Complex visual layouts, charts, and
presentation animations can be viewed in a compatible Office app. Excel
formulas use saved results where available. Legacy DOC, PPT, and XLS files can
be opened with another app. Large documents are loaded with size limits and the
reader lays out only the visible portion of the document.

## Text extraction and OCR

* **Digital pages**: exact text with headings, paragraphs, positions (used for editable PowerPoint and Excel tables).
* **Scanned pages**: rendered at 300 DPI (400 DPI for Urdu in Accurate mode), straightened (deskew), then read.
  * **English**: the paper is also cleaned up, then Google ML Kit reads it.
  * **Urdu**: Tesseract `urd` reads it.
  * **English + Urdu**: Tesseract `urd` for the Urdu, with English lines taken from ML Kit.
* Words with low confidence are highlighted in the reader so you can fix them.
* Urdu accuracy is measured in [`docs/URDU_OCR.md`](docs/URDU_OCR.md): Naskh is under 1% character error, but Nastaliq is about 20%. That document includes the plan to fine-tune a Nastaliq model.

## Large scans

Pages are processed one at a time, and the PDF library spills to disk, so there is no fixed page limit. Measured with `LargeBatchTest` (30 photos of 2250 × 3000 px, JVM on a desktop; a phone is typically 1.5–3× slower):

| Saving as | Time per page | PDF size per page |
|---|---|---|
| No filter | 0.08 s | 1.2 MB |
| Clean color | 4.1 s | 0.95 MB |
| Black & white | 2.9 s | 0.48 MB |

* The built-in camera takes up to 500 pages per session; Google's scanner, up to 100. More can be added with "Scan more".
* Storage needed is roughly the photos plus one working copy plus the PDF.

## Accessibility
* The phone vibrates when a long-pressed page or row is ready to drag.
* Every drag has a TalkBack action: pages offer move, select, rotate, duplicate and delete; list rows offer move up/down/top/bottom, preview, rotate and remove. Moves are announced.
* Double-tapping a page with TalkBack opens its preview. Pages describe themselves ("Page 2 of 8, originally page 5, rotated 90 degrees, Selected").
* The editor lets you add, move and resize items with buttons, not only by drawing. Signatures can be typed.
* Option chips are radio buttons, headings are marked, and progress is announced through live regions.
* Touch targets are at least 48 dp. Colours meet AA contrast in light and dark themes.

## Build and test

Requirements: JDK 17+ and the Android SDK (platform 36). minSdk 29 (Android 10), targetSdk 36.

```bash
./gradlew assembleDebug            # per-ABI APKs in app/build/outputs/apk/debug/
./gradlew assembleRelease          # minified; signed with your key from keystore.properties, else the debug key
./gradlew bundleRelease            # .aab for Google Play
./gradlew testDebugUnitTest        # 82 Robolectric tests
./gradlew lintDebug
```

* Screenshots of key screens are written to `app/build/screenshots/`.
* Office files and page renders from the tests are written to `app/build/test-office-output/`.
* `tools/ocr-benchmark/` reproduces the Urdu OCR measurements.
* `tools/filter-benchmark/` measures the scan filters visually against the original page, using SSIM and CIEDE2000 colour difference on a page with a colour portrait, creases and a shadow, plus OCR. See its README.

To avoid install warnings, see [`docs/INSTALL_WARNINGS.md`](docs/INSTALL_WARNINGS.md). Before publishing, see [`docs/PLAY_STORE.md`](docs/PLAY_STORE.md) (signing, Data safety, foreground service and All files access declarations) and [`docs/PRIVACY_POLICY.md`](docs/PRIVACY_POLICY.md).

## Project layout

```
app/src/main/java/com/naeemhashmi/pdfeditor/
  core/pdf       PdfEngine, compressor, editor, forms, crop/redact/repair/PDF-A/metadata/compare, text layer, stamps
  core/office    DOCX/PPTX/XLSX/TXT writers; Word/PowerPoint/Excel → PDF renderers
  core/ocr       ML Kit, Tesseract and hybrid OCR engines
  core/image     Scan filters and deskew
  core/text      Text extraction with layout, table detection
  core/convert   PDF → text / Word / PowerPoint / Excel / images / searchable PDF
  core/tasks     Task specs, persistent task list, WorkManager worker, notifications, runner
  core/storage   MediaStore output (Documents/Pagewell), file import, recent files, settings
  core/reader    Page-by-page text store for the reader
  ui/            Compose screens: tools, files, viewer, reader, scan, tasks, settings, editor…
```

Libraries:
* PdfBox-Android (Apache 2.0)
* Google ML Kit Text Recognition and Document Scanner
* Tesseract4Android (Apache 2.0)
* Noto fonts (OFL)
* sh.calvin.reorderable (Apache 2.0)
* Jetpack Compose, WorkManager, kotlinx.serialization

There are no AGPL dependencies.
