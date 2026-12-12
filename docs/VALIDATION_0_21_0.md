# Pagewell 0.21.0 validation

Status: local implementation checks passed; compressed release payload passed; native matrix is in progress. This file must be updated with actual results before release.

## Local checks

On 2026-12-12, the current source passed `testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest` in 7m27s using the documented Cloud source fallback. JUnit reports contain 236 cases, zero failures/errors and five intentional skips (four opt-in benchmark checks and one opt-in live Gemini check). Both debug and instrumentation APKs assembled. The native runner regression script passed, including intentional missing-capture failure cases. The earlier native compile mismatch occurred when the test fixture was edited during an already-running build; the clean sequential rerun above compiled both current source and tests successfully. No Gradle invocations run concurrently in the final checks.

## Requested changes and evidence

| Request | Implementation | Regression coverage |
| --- | --- | --- |
| Header Edit and mode replacement | Reader/document Edit becomes Text view during editing; More follows current mode; Office temporary preview retains edits | ReaderHeaderTest, TextActionsTest, OfficeEditorUiTest; native header captures |
| Separate AI workflow and one-level Back | OCR → AI overview → model setup → discovery; diagnostics separate | RefinementNavigationTest, AiOcrSettingsTest; native settings captures |
| Relevant real model candidates and batch test | Live discovery, retired/non-OCR filters, metadata output limits, actual selected-size synthetic image test before Apply | RefinementProtocolTest, AiOcrSettingsTest; native synthetic discovery/apply fixture |
| Batch resume/page mapping | Attachment IDs start at 1 per request and map back to original document indices, including gaps | RefinementProtocolTest, ContinuousBatchTest, CloudOcrRunnerTest; native JPEG runner |
| Optional automatic failed-group recovery | Persist failed group, process only that group individually, return to configured batches, skip saved pages | ContinuousBatchTest: repeated failed groups, cancellation/resume, edited saved pages, invalid retry marker and no auth fan-out |
| Copyable private diagnostic logs | Explicit metadata/raw-response opt-ins, redaction, bounded private no-backup JSONL, Copy/Clear | RefinementProtocolTest; native diagnostics surface |
| Stable folders and tab swipes | Per-source directory stacks; async folder resolution remains attached to original source | FolderTabRaceTest; native Tasks/Files gestures and per-source folder navigation |
| Dark surfaces, bright icons, compact menus | Near-black role overrides, differentiated icons, bounded action panel and retained focus isolation | RefinementNavigationTest contrast assertions; native phone/tablet captures and active-window accessibility nodes |
| Unique non-red launcher mark | Ivory/cyan document-cursor mark plus transparent adaptive monochrome mask | Packaged-image inspection and provenance; release payload inspection |

## Failure diagnosis and limits

The reported production Gemini error cannot be proven without its provider response or a live reproduction. The old protocol sent original document page IDs in each request. The new protocol uses local attachment IDs and validates the whole response before saving; this removes ambiguity on offset/non-contiguous resumed batches. Explicit finish reasons/output limits improve truncation diagnosis. Controlled tests reproduce invalid-batch and recovery paths; they do not establish the exact original provider cause or guarantee that all batches succeed.

Recovery is optional and may incur extra provider charges. It applies to invalid responses and request-size/validation HTTP 400/413/422 failures, not auth, credit, missing-model, quota, server or connection failures. A single-page failure pauses rather than looping indefinitely. Storage errors never trigger another paid recognition call. Older task settings remain unchanged until explicitly resumed with current settings.

No Gemini key is currently bound to this Cloud instance. The live-key test is intentionally skipped; see [live test instructions](LIVE_GEMINI_TESTING.md). Instrumentation model responses are explicitly synthetic and isolated to androidTest, never production data.

Native accessibility semantics/focus confinement checks complement, but do not replace, physical-device TalkBack validation by the user. Future Android versions and every Office layout cannot be guaranteed from this matrix.

Play Protect's “hasn’t seen this app before / scan recommended” prompt is a reputation/scan prompt, not a finding that this APK is harmful. Pagewell cannot suppress it. Keep scanning enabled, retain the stable signing key, and use reviewed Play Store distribution for the store installation path.

## Compressed release payload

The updater-enabled unsigned 0.21.0 release assembled with R8/resource shrinking in 4m54s. `verify_apk_payload.py` passed for all four APKs, including OCR/native presence, lossless DEFLATE packaging and ARM64 16 KB alignment. Both bundled English/Urdu model SHA-256 hashes match source assets in every APK. Version metadata is 0.21.0 / code 22.

| APK | Bytes | Decimal MB | MiB |
| --- | ---: | ---: | ---: |
| arm64-v8a | 27,081,828 | 27.08 | 25.83 |
| armeabi-v7a | 25,878,292 | 25.88 | 24.68 |
| x86_64 | 27,418,428 | 27.42 | 26.15 |
| universal | 50,304,794 | 50.30 | 47.97 |

These are local unsigned Cloud-fallback sizes; signed GitHub artifacts may differ slightly. The release workflow repeats payload verification using the pinned upstream dependency before protected signing. The ABI-aware updater selects the device APK; universal is larger because it includes all three native architectures.
