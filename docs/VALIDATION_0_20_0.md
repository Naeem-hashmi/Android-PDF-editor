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

## Final GitHub verification

Run [48150420075](https://github.com/Naeem-hashmi/Android-PDF-editor/actions/runs/48150420075) succeeded for commit `1a43b55`:

- Full unit/Robolectric suite: 220 cases, 216 passed, four intentional benchmark skips, zero failures/errors.
- Debug APK assembly and lint passed. Local final lint reports zero errors, 83 warnings and ten hints.
- Android 13–17 phones and an Android 17 dark-mode tablet at 130% font scale: eight native tests on each device, 48 passes, zero failures/errors/skips.
- Seventeen captures per device: 102 native PNGs collected. Native checks exercise actual PDF rendering, bundled OCR, Keystore, WebView, JPEG 10/10/5 batching with injected provider transport, generic-MIME recent-folder routing, and actual active accessibility-window exclusion for action menus and expanded settings selectors.
- Final selector correction passed eleven focused local tests, instrumentation assembly, lint and an updater-enabled R8 release build. All four release payloads passed OCR checksum/compression and ARM64 alignment verification.

## Review and release gates

The initial native test cleanup revoked all-files permission during instrumentation, which Android handles by killing that process. Cleanup now relies on Gradle's final uninstall. Later checks corrected overlong source-tab labels, replaced unsupported accessibility text-search with traversal of actual virtual nodes, and moved a test ViewModel fixture outside composition to satisfy lint. The final complete run above passed after these corrections.

Independent review of 32 phone/tablet captures found one remaining selector behavior gap: expanded settings selectors lacked the accessible outside-close target provided by action menus. The Material field/anchor and native radio choice rows now use the same compact focusable popup, with an X at the trailing arrow, a Close row and actionable outside dismissal. Native tests confirm exclusion of underlying settings and successful accessible outside dismissal. The fresh bounded verdict is **ship**: the selector finding was scored **resolved** after inspection of the corrected light-phone and dark/130%-font tablet captures and native accessibility assertions. This verdict covers that correction; it does not claim physical TalkBack verification. Design documentation and sidecar have been rechecked against the corrected source.

Release tag `v0.20.0` is prepared from the verified production source plus this validation record. Its workflow repeats verification, builds unsigned release inputs, then waits for protected human signing approval before publishing APKs and ABI-specific in-app update manifests.

Local Gradle uses the pinned OCR source substitution because of the historical Cloud JitPack proxy denial; GitHub uses the original pinned AAR. Release checks include R8/resource shrinking, complete English/Urdu model checksums, compressed native/models, ARM64 16 KB ELF alignment and actual APK size.

## Practical limits

No real provider key was supplied: automated transports return controlled responses, while production uses official provider endpoints and user keys. Configured batch count is retained except for a shorter final/explicit single-page retry batch. Images may be reduced to fit request limits; invalid batches pause for user recovery. Interrupted in-flight requests may already be charged and may be charged again on resume. Digital text is retained in automatic OCR mode.

Word preview honors supported page size/margins, page sections and explicit paragraph spacing; exact Microsoft Office pagination, floating shapes, advanced layout and arbitrary fonts are not guaranteed. Physical TalkBack/IME, actual authenticated providers and OEM installation/camera/storage behavior still need device/account checks.

The supplied Play Protect image says App scan recommended / has not seen this app before. It is not a harmful-app verdict. Code cannot suppress it; Scan app, stable signing and reviewed Google Play distribution are the appropriate path. Android retains installation confirmation. Protected human approval remains required for signing/publication.
