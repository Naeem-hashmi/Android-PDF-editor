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

## Android 17 test-harness follow-up

The first API 37.0 attempt failed before app tests ran because the transitive Espresso version reflected `InputManager.getInstance`, removed on Android 17. The official AndroidX Test release notes identify stable Espresso 3.7.0 as replacing that reflection with getSystemService. The follow-up explicitly pins Espresso 3.7.0 for both host and device tests; it does not change production runtime dependencies.

The same follow-up exposed a selective-copy test that asserted a callback immediately after asynchronous clipboard preparation. The test now waits for the actual callback result, retaining its content assertions. The original v0.18.0 tag passed all 191 cases; the follow-up must also pass after the test-harness fixes.

Reference: https://developer.android.com/jetpack/androidx/releases/test#espresso-3.7.0

Local verification after pinning Espresso 3.7.0 passed the selective-copy/reader tests and assembled the instrumentation APK. The Android 13–17 matrix is rerun on the follow-up; production app sources and release runtime dependencies are unchanged.

## Final GitHub results

[Final verification run](https://github.com/Naeem-hashmi/Android-PDF-editor/actions/runs/48025646969) completed successfully. Downloaded XML reports confirm 191 unit/Robolectric cases, zero failures/errors, four intentionally skipped benchmarks, and 25 native cases across Android 13–17 with zero failures/errors/skips. The API 37.0 job uses Google's 16 KB system image. Debug lint/build also passed.

[Release workflow](https://github.com/Naeem-hashmi/Android-PDF-editor/actions/runs/48021412614) completed verification and unsigned APK preparation and is waiting for the existing required reviewer on pagewell-release. No signing approval was performed by the agent. Approval triggers signing/publication automatically. Follow-up changes concern the test harness, CI matrix and documentation only; production app sources and release runtime dependencies are unchanged from the v0.18.0 tag.
