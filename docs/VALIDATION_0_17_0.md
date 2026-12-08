# Pagewell 0.17.0 validation

Version code: 18. Compile/target SDK: 36. Minimum SDK: 29.

## Completed checks

- Full unit/Robolectric suite: 170 cases, zero failures/errors, four deliberately skipped benchmarks (166 passed).
- After the final reader font/spacing adjustment, all 64 UI/framework cases passed, including 200% text-size navigation geometry, modal actions, selective copy, granular editing, multi-file grants and APIs 33–36 checks. The full suite also covers direct folder-provider listing and save-failure recovery.
- Debug APK assembly passed for arm64-v8a, armeabi-v7a, x86_64 and universal.
- Android lint passed with zero errors after correcting zoom-handler indentation. Warnings remain in the report.
- UI screenshots were generated and inspected for the extracted reader, document text view and single-slide presentation layout. These are simulated framework renders, not physical-device screenshots.
- Payload verification also passed on the previously published, signed 0.16.1 arm64 APK: full English/Urdu OCR models, compressed assets/native libraries and 16 KB ARM64 ELF load-segment alignment.

The local Cloud commands use its Gradle/JDK wrapper and pinned OCR-source substitution because of the earlier JitPack proxy issue. GitHub Actions resolves the repository's original dependency. The workflow repeats the debug build, full suite and lint, saves verification reports/screenshots, then checks release payloads before requesting protected signing approval.

## Release and additional checks

- All four updater-enabled, unsigned release APKs assembled successfully, including R8/resource shrinking and release vital lint. Payload checks passed for the final APKs: English/Urdu models are intact and compressed; native libraries are compressed; ARM64 load segments are 16 KB aligned.
- Approximate unsigned download sizes: arm64 26.79 MB, armeabi-v7a 25.59 MB, x86_64 27.13 MB, universal 50.02 MB. Signing adds a small overhead.
- Six final PDF-navigation/landscape-fit and Markdown/Web-preview cases passed. The landscape check verifies that the bottom of a simulated tall page remains visible.
- The instrumentation test APK compiled locally. GitHub's API 33, 34, 35 and 36 emulator jobs run real PDFium rendering/navigation, English Tesseract recognition, Urdu model initialization and local WebView execution. Release preparation requires all four jobs and the full unit/lint job. Their uploaded reports are the execution evidence; local compilation is not reported as emulator execution.

## Scope of the automated tests

Android 13–16 local framework checks use Robolectric APIs 33–36. Local PDF navigation uses a simulated two-page native renderer: Android PDFium's FileDescriptor methods are unavailable in the host JDK. Local WebView tests verify generated HTML, source quoting and restrictions. The separate GitHub instrumentation matrix exercises Android's real PDFium, OCR and WebView implementations. Neither suite certifies TalkBack gestures on a physical phone.

## Device checks still required

No Android device or accelerated emulator is connected to this Cloud instance. TalkBack gestures/focus restoration, actual PDFium rendering, camera/OCR recognition on a phone, device security prompts, Android installer completion, and a signed old/new in-place upgrade retaining user data have not been certified here. Android 17 and later need their own platform/device checks.

Office text view follows document order; it does not promise Microsoft Word's printed page count. Print preview uses Pagewell's Office-to-PDF layout, so complex Office formatting can differ. The user's particular failing PPTX was not supplied; package-main-part and escaped-relationship cases have automated regression coverage. Legacy binary DOC/PPT/XLS formats are outside the built-in modern Office editor's supported scope.

For the per-request implementation mapping and the remaining manual checks, see [REQUESTED_FEATURES.md](REQUESTED_FEATURES.md).
