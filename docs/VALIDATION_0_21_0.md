# Pagewell 0.21.0 validation

Status: requested 0.21 changes implemented and verified. Final code `730847369ad6c994dc014fb15b92cbb855943e13` passed [GitHub run 48944081962](https://github.com/Naeem-hashmi/Android-PDF-editor/actions/runs/48944081962). The independent reviewer scored its single feedback fix resolved (`ship` at that fix scope). Protected release signing still requires the repository owner's existing approval. Live Gemini testing remains optional and unrun without a bound key.

## Automated checks

On 2026-12-12 the final GitHub run passed debug assembly, lint and the full unit/Robolectric suite: **236 cases, zero failures/errors, five intentional skips** (four opt-in benchmark checks and one opt-in live Gemini check). All six native jobs also passed: **48 cases, zero failures/errors/skips**. These are separate layers of coverage, not unique-test totals.

Local baseline full suite/lint/debug/instrumentation assembly passed in 7m27s using the documented Cloud source fallback; the final Apply-state functional regressions and instrumentation assembly passed in 3m06s. The final paired-color source was compiled/linted in the release check and covered by the complete final GitHub suite. The native runner regression script passed, including its intentional missing-capture failure cases. Gradle invocations were serialized.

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

The final updater-enabled unsigned 0.21.0 release assembled with R8/resource shrinking and debug lint in 6m17s. `verify_apk_payload.py` passed for all four APKs, including OCR/native presence, lossless DEFLATE packaging and ARM64 16 KB alignment. Both bundled English/Urdu model SHA-256 hashes match source assets in every APK. Version metadata is 0.21.0 / code 22.

| APK | Bytes | Decimal MB | MiB |
| --- | ---: | ---: | ---: |
| arm64-v8a | 27,081,084 | 27.08 | 25.83 |
| armeabi-v7a | 25,877,548 | 25.88 | 24.68 |
| x86_64 | 27,417,684 | 27.42 | 26.15 |
| universal | 50,304,050 | 50.30 | 47.97 |

These are local unsigned Cloud-fallback sizes; signed GitHub artifacts may differ slightly. The release workflow repeats payload verification using the pinned upstream dependency before protected signing. The ABI-aware updater selects the device APK; universal is larger because it includes all three native architectures.

## Native Android matrix

Final run [48944081962](https://github.com/Naeem-hashmi/Android-PDF-editor/actions/runs/48944081962) produced 8 passing tests and 22 PNG captures on each of API 33, 34, 35, 36 and 37.0 phones plus the API 37.0 tablet: **132 captures**. Phones are 1440×2560 light/portrait; tablet is 2560×1600 dark/landscape at font scale 1.3. The 37.0 images exercise 16 KB page-size native compatibility. All PNGs decode.

The initial full visual review used all six device contact sheets and full-size phone/tablet editing, menus, settings, model discovery and test/apply captures from [baseline run 48942139088](https://github.com/Naeem-hashmi/Android-PDF-editor/actions/runs/48942139088). It requested one fix: visible Apply completion feedback in a scrolled form. A single correction added Applied state, readable paired tonal colors, redundant-apply prevention and polite active-state semantics; changing the draft restores Apply. Root inspected replacement Applied captures across all six devices and full-size phone/tablet views. The independent reviewer scored that P1 **resolved** with disposition **ship**, limited to the scored fix. No further UI changes followed the verdict. DESIGN.md and its sidecar persist the finished source patterns.

Native checks include actual bundled OCR/model loading, PDFium rendering, Android Keystore, offline local HTML/styles/images and JavaScript isolation; actual tab swipes, per-source folder navigation and active-window accessibility node confinement; normal 10/10/5-page JPEG batches and a rejected group recovered individually before returning to 10/5. The provider transport remains a controlled fixture, not live Gemini recognition.

## Tagged release run

[Release run 48945007317](https://github.com/Naeem-hashmi/Android-PDF-editor/actions/runs/48945007317) targets immutable tag `v0.21.0` at `7a526561cef97d10d5777f6808a7554f45dd7549`; production source is identical to the passing final refinement commit (only validation/plan documentation differs). Its first attempt passed central verification and five native jobs. API 33 timed out waiting for the active accessibility menu at instrumentation line 127; capture 09 visibly showed Android’s **System UI isn’t responding** dialog over Pagewell, explaining why the active window was the system dialog. The failed job alone was rerun on a fresh emulator with unchanged code and assertions. The rerun passed all 8 cases with zero failures/errors/skips and 22 captures. Root inspected the replacement menu capture without the system dialog. The passing rerun artifact is ID `16604029496` (created 07:20:51 UTC); the initial failed artifact is ID `16604533445` (07:11:28 UTC). Both share the same artifact name, so select by attempt/creation time rather than assuming the first name match is current. All tag verification/native requirements and unsigned release preparation passed. The tag unit report contains 236 cases, zero failures/errors and five intentional skips. The workflow is now waiting solely for the owner review required by the existing `pagewell-release` environment; signing and publication have not run. No v0.21.0 public release or in-app update manifest is published yet.


The prepared GitHub artifacts were downloaded and independently checked: version **0.21.0 / code 22**, updater installation permission present, all four native/OCR payload checks passed, ARM64 16 KB alignment checked, and both bundled model SHA-256 hashes match source. These unsigned artifacts are review inputs, not phone-installable downloads.

| Prepared GitHub APK | Bytes | Decimal MB |
| --- | ---: | ---: |
| arm64-v8a | 27,076,864 | 27.08 |
| armeabi-v7a | 25,873,444 | 25.87 |
| x86_64 | 27,412,892 | 27.41 |
| universal | 50,296,502 | 50.30 |

The owner can open the release run, choose **Review deployments → pagewell-release → Approve and deploy**. The existing protected job then signs using the saved key, verifies the expected signer certificate, generates ABI-specific update manifests and publishes the GitHub release automatically. Physical in-place installation and live Gemini recognition remain unverified; no Gemini key is bound to this Cloud instance. Existing OCR tasks retain their original configuration: enable **Recover failed batches** and use **Resume using current AI settings** to opt an older task into recovery.

### Publication observed after approval

On 2026-12-12 at 12:29:32 UTC, the protected release job completed successfully and [v0.21.0](https://github.com/Naeem-hashmi/Android-PDF-editor/releases/tag/v0.21.0) became a public, non-draft release. All four signed APKs and the ABI-specific/universal update manifests are attached. This supersedes the waiting-for-approval status recorded above. The agent did not submit the protected-environment approval.
