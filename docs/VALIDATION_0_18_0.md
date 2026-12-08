# Pagewell 0.18.0 validation

Version code 19; compile/target SDK 36; minimum SDK 29.

## Local automated checks

- The full unit/Robolectric run exercised 186 cases. One settings regression failed and four benchmark cases were intentionally skipped. The disabled-updater WorkManager initialization bug was fixed and its settings test passed on subsequent runs.
- The expanded focused run exercised 37 AI, Office, folder, editor and settings cases. Only a new reader-header test selector failed; its ambiguity was fixed with an explicit Reader view accessibility label. The final four-case rerun (reader header, stale-worker protection, settings and reader screenshot) passed.
- Coverage includes strict OCR page mapping, live-endpoint response parsing/model filtering and pagination, unknown balances, request shape, encrypted-key round trip/tamper rejection, OCR checkpoints and resume without reuploading a completed page, noncontiguous reader pages, custom Office relationships and literal-percent slide paths.
- Debug APKs and instrumentation APK assembled. Debug lint passed with zero errors and 73 warnings. The latest reader screenshot was inspected.
- The debug arm64 payload check passed: full English/Urdu OCR models, compressed model/native payload and ARM64 ELF 16 KB load-segment alignment.

Local commands use the Cloud Gradle wrapper and pinned OCR-source substitution for the historical JitPack proxy restriction. GitHub Actions uses the original dependency and repeats the full suite.

- Final AI/error/resume/stale-worker/folder tests: 10 cases passed, including the shared-storage traversal/link boundary test and direct AI error messages.
- Final updater-enabled, unsigned release assembly passed with R8/resource shrinking and release vital lint. All four actual APK payload checks passed. WorkManager updater classes retain their required constructors/names in the R8 mapping.
- Approximate unsigned APK sizes: arm64 26.87 MB, armeabi-v7a 25.67 MB, x86_64 27.21 MB, universal 50.10 MB. Signing adds a small overhead. Version/package metadata was read back from the packaged APK: 0.18.0 / 19.

## External release checks

- The v0.18.0 tag's Android 13–16 native jobs passed. Downloaded XML reports confirm five cases per version, 20 passed with zero failures/errors. These include real Keystore storage, offline CSS/inline images, PDFium, bundled OCR and WebView.
- A fresh SDK catalog check showed Android 17/API 37.0 is now available. A CI-only follow-up adds its 16 KB Google APIs emulator to the required matrix for future tags. The current release's app source is unchanged; its additional Android 17 result is tracked in the default-branch workflow.


- Required GitHub emulator matrix on Android 13, 14, 15 and 16. Native checks now include Android Keystore and offline CSS/inline images, along with PDFium, English recognition/Urdu model initialization and WebView.
- Protected human approval before release signing/publication. The existing signing identity and update-verification rules are unchanged.

## Practical limits

No real provider key was supplied, so authenticated cloud OCR/usage on a live account has not been tested. Tests use supplied HTTP responses; production code calls the fixed official provider endpoints with the key entered in the app. No dummy model list or balance is displayed.

Specific failing Office/PDF files and the Play Protect screenshot remain unavailable. Complex Office print layout is approximate; malformed, encrypted and unsupported document features are not universally supported. Play Protect reputation prompts cannot be disabled by app code.

Physical TalkBack, OEM installer/camera and actual storage-provider checks remain necessary. Background work supports ordinary recents dismissal, subject to Android/OEM force-stop, service, permission, quota and network constraints. Periodic update checks are not instant push notifications. AI requests are interactive multi-image requests, not Gemini's asynchronous Batch API; interrupted in-flight requests may be charged again.
