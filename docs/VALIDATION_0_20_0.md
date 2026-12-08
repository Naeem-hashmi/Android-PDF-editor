# Pagewell 0.20.0 validation

Version code 21; compile/target SDK 36; minimum SDK 29. Existing package and protected release signing remain unchanged.

## Local baseline

The complete local unit/Robolectric run exercised 215 cases: 211 passed, no failures/errors, four intentional benchmark skips. Lint, debug APK assembly and instrumentation APK assembly passed. This run covers continuous selected-size OCR requests and checkpointed resume, invalid-batch pause without single-page fallback, directory recognition, result filters, persisted PDF defaults, compact progress labels, UI selectors/menu popup behavior and asymmetric Word page margins. A subsequent focused run passed 25 cases with zero failures/errors, plus lint (zero errors, 83 warnings) and instrumentation APK assembly. It covers the final small UI/semantics changes and section/zoom/system-bar cases. An experimental Compose test API annotation was corrected before the successful rerun.

An independent read-only review found two behavior defects in the initial draft: an Off-looking AI switch could leave old configuration active, and untracked FAB/text triggers could reuse stale menu coordinates. Both were corrected with regression coverage. Provider/model changes disable the old default until a verified selection is enabled; menus record/consume their own origin, direct Tasks results preserve their trigger, and Reader results replace More rather than stacking a child popup.

## Local release payload

R8/resource-shrunk release assembly passed. All four APKs passed `verify_apk_payload.py`: bundled English/Urdu OCR intact, native/model ZIP compression and ARM64 16 KB ELF alignment verified. Release BuildConfig enables GitHub APK updates; metadata is version 0.20.0 / code 21. These local artifacts are unsigned, not installation downloads. Sizes in decimal MB:

- app-arm64-v8a-release-unsigned.apk: 26.97 MB
- app-armeabi-v7a-release-unsigned.apk: 25.77 MB
- app-universal-release-unsigned.apk: 50.19 MB
- app-x86_64-release-unsigned.apk: 27.31 MB

## GitHub baseline

Commit e7a337b passed the exact-commit full unit/Robolectric suite: 218 cases, 214 passed, four intentional benchmark skips, zero failures/errors. Debug APK assembly and lint passed. The first native run passed PDFium navigation, real bundled English OCR/Urdu initialization, actual JPEG 10/10/5 batching and Android Keystore before the permission-cleanup issue below interrupted instrumentation.

## Native and release gates

The first native run exposed a test-harness issue: restoring all-files access to default inside the folder test killed the instrumented process. The test now leaves revocation to Gradle's final uninstall; the folder and recent entry are still cleaned up. The second run completed all eight tests and exposed overlong Files tab labels (corrected to Saved/Recent/On phone/Folder, with regression coverage) and an unsupported text-search API in the accessibility test. The accessibility check now walks the actual active-window virtual-node tree, preserving its background-focus exclusion assertion. A fresh complete matrix is required.

Required emulator matrix: Android 13–17 phones and an Android 17 dark-mode tablet at 130% font scale. Native tests include real PDF rendering, bundled OCR, Keystore, WebView, actual JPEG image batching (injected provider, no real network/key), recent generic-MIME folder navigation under all-files permission, and accessible reader/settings/menu flows. Seventeen captures per device cover menu/reading/editing states, retry, page filters, tasks and files. At commit 3c3aed0, all six devices passed all eight native tests (48 passes, zero failures), with 96 valid captures collected. The full unit suite passed 219 cases (215 passes, four intentional benchmark skips), while lint caught the new test fixture constructing its ViewModel inside composition; the fixture was moved outside composition. Independent review of the 32 phone/tablet captures found one remaining behavior gap: expanded settings selectors needed the same accessible outside-close target as action menus. That correction passed 11 focused tests and instrumentation assembly locally; the final matrix now also requires an expanded-selector accessibility assertion and a seventeenth capture per device. Final lint/release checks and corrected native/visual evidence remain pending.

Local Gradle uses the pinned OCR source substitution because of the historical Cloud JitPack proxy denial; GitHub uses the original pinned AAR. Release checks include R8/resource shrinking, complete English/Urdu model checksums, compressed native/models, ARM64 16 KB ELF alignment and actual APK size.

## Practical limits

No real provider key was supplied: automated transports return controlled responses, while production uses official provider endpoints and user keys. Configured batch count is retained except for a shorter final/explicit single-page retry batch. Images may be reduced to fit request limits; invalid batches pause for user recovery. Interrupted in-flight requests may already be charged and may be charged again on resume. Digital text is retained in automatic OCR mode.

Word preview honors supported page size/margins, page sections and explicit paragraph spacing; exact Microsoft Office pagination, floating shapes, advanced layout and arbitrary fonts are not guaranteed. Physical TalkBack/IME, actual authenticated providers and OEM installation/camera/storage behavior still need device/account checks.

The supplied Play Protect image says App scan recommended / has not seen this app before. It is not a harmful-app verdict. Code cannot suppress it; Scan app, stable signing and reviewed Google Play distribution are the appropriate path. Android retains installation confirmation. Protected human approval remains required for signing/publication.
