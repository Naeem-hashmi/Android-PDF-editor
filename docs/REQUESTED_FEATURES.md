# Requested features and validation scope

This file tracks the user's reading, editing, accessibility, update and file-management requests. A compiled build is not a physical-device accessibility certification.

| Request | Implementation / validation |
|---|---|
| Offline OCR bundled in smaller APKs | Full English/Urdu models; lossless compression of assets/native libraries; ABI-specific updater selection; `BundledModelTest`, `verify_apk_payload.py` checks the actual APK. |
| Download size before update; downloaded/remaining MB, percentage, ETA | Size lookup before download with explicit unavailable-size fallback; throttled progress; `ApkUpdateTest`. ETA is an estimate, not a promised finish time. |
| Safe in-place update | Same package, higher version code, checksum and matching signing certificate checks; installer confirmation remains Android-controlled. Protected release signing remains unchanged. |
| Continuous versus one-page PDF viewing | Continuous view has no footer; single-page horizontal pager has one Previous / counter and Go to / Next row; `PdfNavigationTest`, `ReaderAccessibilityTest`. |
| Low-vision PDF/scanned-image reading | Color inversion applies to the rendered page bitmap, including scanned content; `PageContrastTest`. |
| Page-change cue and announcements | Original soft synthetic cue with Documents setting; explicit page/slide changes use it; continuous scrolling does not. No ElevenLabs tool was available. |
| Compact headers and navigation | Document find/edit/options in header; section navigation, copy and Save as within header options. Footer only for real pages/slides; safe insets. |
| Selective copy with clear/search/feedback | Character/word/line/paragraph selection, header Clear, persistent selections during filtering, feedback and announcements; `TextSelectionTest`, `TextActionsTest`. |
| Granular editing | Normal text field or character/word/line/paragraph targets in source and extracted-text editing; Office text fields can open unit editing; `GranularEditingTest`. Whitespace outside the edited unit is preserved. Large flow documents retain lazy paragraph rendering rather than laying out the entire document in one enormous text node; single-focus flow reading is bounded to 64,000 characters. |
| Text/Web/Edit document modes | HTML/Markdown text reading; HTML local Web preview; HTML/JSON/CSS/JS/TXT/Markdown source editing; JavaScript execution and CSS sample preview; `DocumentReaderTest`, `LocalCodePreviewTest`. Local Web preview blocks network/file access by default; HTTPS resources and a scoped local asset folder require explicit selection. |
| DOCX/PPTX/XLSX editing and saving | Paragraph/slide text/existing cells, same-format Save a copy; Save original when write grant exists, with public recovery backup before truncation; `OfficeEditorTest`, `OfficeEditorUiTest`, `SafeDocumentSaveTest`. Existing formulas remain read only. |
| Word structured reading | Headings, paragraphs, list markers, image descriptions and table cells. Table collection/cell semantics; `OfficeDocumentReaderTest`, `DocumentViewerAccessibilityTest`. |
| Office print layout | Generated PDF preview of Word/slides/sheets. Complex fonts, layout and pagination can differ from Microsoft Office; exact Office fidelity is not claimed. |
| One slide at a time | Actual presentation order, horizontal pager, Previous / slide counter and Go to / Next. Current-slide editor; package main-part and encoded-relationship fixes; Office reader/UI tests. User's specific failing PPTX still needs its original file to reproduce. |
| Files and sharing | Media-index folders, recents, type/search/sort; direct provider-folder browsing for unindexed files. Multiple sharing uses ACTION_SEND_MULTIPLE plus ClipData/read grants. Tasks without saved output have no Share action; `FileSharingTest`, `DeviceFolderTest`. |
| Permissions and settings | Storage state refreshes on resume; ordered settings sections with summaries and update/release-note access; `SettingsNavigationTest`, Android compatibility tests. |
| Accessible menus | Close actions, modal focus boundaries and an actionable outside scrim for action menus; `TextActionsTest`. Android Back dismisses dialogs. |
| AI OCR | Gemini/OpenRouter/OpenAI model discovery, encrypted provider keys, interactive page batches, checkpoints and page retry. Real key-usage values only where exposed; no authenticated live-provider test without an account key. |
| Background updates | Foreground WorkManager downloads with progress; opt-in periodic availability checks. Android controls scheduling and installer confirmation. |
| Android 13–16 | Robolectric framework tests for APIs 33–36, plus required GitHub emulator jobs for native PDFium, Tesseract and WebView checks on APIs 33–36. Actual physical-device/TalkBack/installer/camera/provider checks remain required. |
| Android 17 | The current SDK catalog exposes API 37.0. Added its 16 KB Google APIs emulator to the required native matrix; see Actions for the actual result. |
| Future platforms | Add available SDK/device checks as they arrive. No blanket guarantee for future platform behavior. |
| Play Store / Play Protect | Standard build excludes GitHub installer permissions; Play Console setup/review and actual security verdict are outside code control. See PLAY_STORE.md and INSTALL_WARNINGS.md. |

## Physical-device release checks

On Android 13–16, verify TalkBack focus order and modal dismissal, large-font controls, bottom gesture/three-button insets, PDF swipe versus zoom, page-cue preference, keyboard editing, cloud/local provider save failure, large mixed-language OCR, multi-file sharing, and update installation preserving settings/documents/history. Check the same cases with an actual signed old/new APK pair. This Cloud instance has no connected Android device or accelerated emulator, so those checks must not be reported as completed here.

## 0.19.0 refinement

Reading headers now keep Find and More; editing mode, Save and Save as appear only while editing. Documents settings save opening/reading/editing defaults. OCR has one tool and direct reader routing with inline page errors/retry. AI setup defaults to key-specific OCR-tested models and requires a real sample-image test for new candidates. Open with opens supported files directly, with a concise multi-file chooser and explicit unsupported-file Close action. See MINIMAL_READER_PLAN.md and VALIDATION_0_19_0.md for scope, evidence and remaining real-device/account checks.

## 0.20.0 compact workflows

See COMPACT_UX_PLAN.md and VALIDATION_0_20_0.md. This batch replaces centered action menus with compact focusable popups and origin-positioned X/outside-close controls; adds semantic icons, full-width selectors, separate offline OCR settings, near-black surfaces and a new generated launcher mark. Tasks/files/page-result filters are directly reachable. OCR requests retain configured batch count and checkpointed resume without silent single-page fallback. Word print geometry and flow spacing, direct HTML web preview, accessible zoom without toolbar clutter, and compact visual update progress are covered. Exact Office fidelity and physical-device/account checks remain explicitly limited.

## Reader workspace 0.22

Latest requested work is tracked in [the implementation plan](READER_WORKSPACE_0_22_PLAN.md) and [validation record](VALIDATION_0_22_0.md). It adds per-document OCR selection, recognition of digital-footer scans, structured model setup, full-area gestures, local notes, Android TTS reading/audio export, compact headers and automatic verified-installer handoff. This record does not declare the release complete: use the validation status for actual test/release results. Live Gemini, physical TalkBack, third-party voice quality and exact Office print fidelity remain separate checks.
