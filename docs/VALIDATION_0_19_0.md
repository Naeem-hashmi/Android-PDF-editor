# Pagewell 0.19.0 validation

Version code 20; compile/target SDK 36; minimum SDK 29.

## Local checks

The final full unit/Robolectric suite exercised 205 cases: 201 passed, zero failures/errors, and four intentionally skipped benchmark cases. Subsequent targeted regression runs cover system-Back persistence, page-specific OCR errors/retry, mutually exclusive export choices, Save as preserving the original file, adaptive navigation and model verification.

The latest Open with regression run passed nine cases with zero failures/errors. It verifies direct opening on a cold navigation start, multi-file selection and unsupported-file dismissal, alongside reader recovery, export, Save as and adaptive navigation. Metadata resolution runs off the UI thread. Multiple shared images retain batch scan review.

Independent read-only code review identified three defects, which were fixed with regression tests: reader system Back bypassing save, page-specific OCR errors hidden behind a generic message, and searchable-PDF selection persisting after choosing a text export. Follow-up review confirmed these fixes and found no material issue in the Open with changes.

Debug and instrumentation APK assembly passed. Debug lint completed with zero errors and 78 warnings.

Local builds use the Cloud Gradle wrapper and pinned OCR source substitution because the proxy blocks the historical JitPack artifact. GitHub uses the original pinned dependency. Release builds retain R8/resource shrinking, compressed native libraries and complete English/Urdu OCR models.

Updater-enabled unsigned release assembly and release vital lint passed. All four packaged APKs passed OCR-model checksum/compression and native compression checks; ARM64 load segments passed 16 KB alignment checks. Unsigned sizes: arm64 26.90 MB, armeabi-v7a 25.70 MB, x86_64 27.24 MB, universal 50.13 MB (decimal MB). Packaged metadata confirms 0.19.0 / version code 20; the release BuildConfig enables GitHub APK updates. Signing adds small overhead.

## Native and release gates

Run 48072766699 passed all six native jobs. Downloaded XML reports confirm six tests each on Android 13, 14, 15, 16 and 17 phones plus the Android 17 dark/130%-font tablet: 36 passed, zero failures/errors/skips. This includes direct incoming-file opening, multi-file selection and native reader/editor/settings semantics. The native screenshot archive did not survive connected-test app cleanup; test captures now use shell-owned emulator Download files and the runner requires eight regular PNG files with valid signatures. Android executeShellCommand runs one executable, so directory creation and screencap are separate calls. A regression test ensures .png directories cannot satisfy the capture count.

The first workflow attempt exposed emulator-runner executing multi-line script input independently. The script is now one Bash invocation. A portable regression harness verifies tablet setup, preservation of Gradle failures, and failure on missing/incomplete captures. A second helper-test attempt found rg unavailable on GitHub; its fixed-string checks now use standard grep. The first full GitHub suite found an obsolete chooser-button test assertion; it was updated to assert the new file chooser while retaining heading/body accessibility checks. The final local full suite above includes that correction.


The required GitHub emulator matrix covers Android 13–17 phones and an Android 17 tablet in dark mode at 130% font scale. Tests exercise PDFium, bundled OCR, Android Keystore, WebView and the redesigned reader/editor/settings/navigation/Open with flows. Native screen captures are uploaded for a bounded independent visual review. These external results must be checked before claiming release readiness.

Signing/publication requires the existing protected human approval. Signing keys remain in the protected GitHub environment; no key material is committed. The update-enabled release uses the same signing identity and existing package/signature checks.

## Practical limits

No real provider API key was supplied. Automated tests verify request/response behavior with injected HTTP transport; the real sample-image Test OCR action in Settings is required before enabling a newly selected model. API discovery does not prove OCR quality or universal model compatibility. No dummy models, balances or OCR responses are shown in production.

Physical TalkBack, OEM installers/cameras/storage providers and authenticated account behavior still need device/account checks. Native automated semantics and screenshots do not replace physical TalkBack testing. Office print layout remains approximate, and unsupported/encrypted/damaged document features are not universally supported.

The supplied Play Protect screenshot says App scan recommended / has not seen this app before. It is not an observed harmful-app detection. The app cannot suppress Google reputation/scan prompts; use Scan app and reviewed distribution, without disabling device protection. Periodic update checks are not instant push notifications, and Android retains control of installation confirmation.

## Final external confirmation

Run 48080112855 on application/test commit ab0f4d9 completed successfully. Downloaded reports confirm 205 unit/Robolectric cases (201 passed, four intentional benchmark skips, zero failures/errors) and 36 native cases across all six required devices (all passed). Every native artifact contains eight real PNG captures, 48 in total. Earlier fully green run 48076866101 also passed the same suite and matrix.

The independent ShapeUI reviewer inspected the phone and dark/130%-font tablet captures, then completed one bounded confirmation. A title concern from the initial combined-image view was resolved through individual-file inspection, matching-file checksum, pixel/crop inspection and confirmation captures. Android 14 and 16 visibly show the ellipsized editor title and all four actions; the tablet shows its complete title. No material clipping/overlap or unreadable enabled control required a production change. The capture fixture mirrors MainActivity's edge-to-edge setup on the UI thread, asserts visible/nonzero title bounds and waits for a committed frame before recording.

The intermediate confirmation run exposed an off-main-thread call in the new test fixture and one corrupt Google emulator-image download; neither was an application test failure. The corrected full fresh run above passed Android 15 as well. Native captures verify static rendering and automated semantics; physical TalkBack/IME and live-account checks remain outside this certification.

## Tagged release preparation

Tag v0.19.0 points to the exact verified commit ab0f4d9. Release workflow 48081953533 passed its full verification and all six native jobs, then successfully built all four update-enabled unsigned APKs. Its actual packaged checks passed complete English/Urdu model checksums, model/native compression and ARM64 16 KB alignment. GitHub-reported sizes are arm64 25.7 MiB, armeabi-v7a 24.5 MiB, x86_64 26.0 MiB and universal 47.8 MiB (rounded, unsigned).

The unsigned release artifact is ready. Publication/signing is waiting for the human required-reviewer approval on the protected pagewell-release environment. No approval was bypassed or submitted by the agent. Approval will allow the existing workflow to sign, verify and publish the release and update manifests automatically. This document is a status snapshot; check the live workflow for later approval/publication.
