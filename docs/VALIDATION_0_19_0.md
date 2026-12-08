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
