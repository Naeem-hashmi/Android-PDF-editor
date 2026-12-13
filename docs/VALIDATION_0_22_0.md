# Pagewell 0.22.0 validation

Status: full central and six-device native CI verification passed. Independent native visual review passed; the Play audience/provider eligibility decision remains pending. Version 0.22.0 / code 23 was published on 13 December 2026; the final publication check below supersedes preparation checkpoints.

## Scope and evidence

| Change | Coverage |
| --- | --- |
| Per-document OCR method and tested model, independent of app default | AiOcrSettingsTest, TaskGenerationTest; native method chooser |
| AI recognizes digital-footer scans; edited text stays intact | ContinuousBatchTest with 25 digital pages, 10/10/4 image groups and an edited saved page |
| Offline resume retains saved recognition rather than re-running it | ConversionTest; ReaderStore corrections remain separate and exports use corrected text |
| Provider/model/test flow, header refresh and dedicated batch/usage pages | AiOcrSettingsTest, settings navigation tests; native setup/model/batch captures |
| Full-viewport page/tab gestures and distance/velocity thresholds | WorkspaceCoreTest; native empty-body reader and task/file tab drags |
| Persistent searchable notes with source links | WorkspaceCoreTest, NotesUiTest; native Notes/editor/navigation captures |
| Installed speech engine/voice selection, bounded sentences, pause/seek/next page | SpeechTest; real Android TTS Binder test-only service in NativeDocumentSmokeTest |
| WAV export, bounded engine input, cancellation and invalid audio handling | SpeechTest; native voice/rate/chunk output verification |
| Save as only in More; compact search and task deletion | OfficeEditorUiTest, SourceSaveAsTest, TextActionsTest, TaskSharingTest; native header/search captures |
| Bullet notes and one automatic installer handoff per verified download | WorkspaceCoreTest; existing package/signature/hash verification retained |

## Checks so far

The initial full unit/Robolectric run executed 252 cases: four failures and five intentional skips. Its failures were obsolete navigation/header expectations and an offscreen landscape-menu click; the corrected focused UI regressions pass. New WorkManager tests were explicitly initialized, and asynchronous note opening is awaited before interacting with the editor. The latest selected run passes 16 cases (AI model setup, speech, reader header and notes), with zero failures/errors/skips. Explicit offline submission and confirmed task-data deletion pass in a separate selected run. Latest local results per test class across the full and focused runs cover **256 cases, zero failures/errors, five intentional skips**; this is an aggregate, not a claim that one complete final-source run has finished. A single complete final-source run is still required in GitHub CI.

Lint found three issues: one indentation ambiguity and two unobserved StateFlow reads in audio-export settings. The source now uses consistent indentation and lifecycle-aware collection; final debug lint passes with zero errors; the updater-enabled unsigned release assembles successfully with R8 and resource shrinking (6m34s). No lint rules were disabled. Native Android test APK assembly has passed; device execution remains pending in GitHub CI.
The native capture runner regression script passes its success, missing-capture, invalid-directory and nonzero-Gradle-exit scenarios. Its fixture produces 27 valid PNG signatures, matching the new capture inventory.

## Limits

No live provider key is bound to this Cloud instance. Controlled HTTP fixtures test protocol handling; they are not live Gemini accuracy/quota results. Native TTS integration uses a deterministic test-only installed engine and checks Android Binder APIs, languages, selected voice/rate, input bounds and WAV output; it does not certify every vendor engine or voice quality. Physical TalkBack and OEM installation behavior require phone verification. Android's installer confirmation and Play Protect scan/reputation prompts cannot be suppressed. Notes and audio export behavior and online-voice privacy are documented in the privacy policy. No new audio library or bundled speech model is added.

## Compressed release payload

All four final local APKs pass the packaged English/Urdu model SHA-256 checks, native/model DEFLATE checks and ARM64 16 KB ELF alignment checks. AAPT2 confirms package `com.naeemhashmi.pdfeditor`, version 0.22.0 / code 23 and the installer permission in the updater-enabled build. No new speech dependency/model is bundled. These are unsigned Cloud source-fallback artifacts; GitHub repeats preparation and uses the protected release key only after owner approval.

| Architecture | Bytes | Decimal MB |
| --- | ---: | ---: |
| arm64-v8a | 27,188,884 | 27.19 |
| armeabi-v7a | 25,985,348 | 25.99 |
| x86_64 | 27,525,484 | 27.53 |
| universal | 50,411,850 | 50.41 |

The ABI-aware updater selects the device-specific APK; universal contains all native architectures. Signed upstream CI artifacts can differ slightly. The final native-runner regression checks also pass.

## Upgrade identity check

Downloaded the actual published v0.21.0 ARM64 APK. Its SHA-256 matches `pagewell-update-arm64-v8a.json`; AAPT2 confirms the same package and code 22, preceding code 23 in the new local build. `apksigner verify --print-certs` reports signer SHA-256 `2ef6c097b7147eef4449816b160602b336f4101efd209e103c8ab4ce85b37963`. Reading the protected environment's public signer variable through the current integration returns HTTP 403; its value was not read or changed. The protected release job can use the existing configuration, as demonstrated by the successful 0.21 release. Compare the eventual signed 0.22 APK against the published signer before claiming an actual signed in-place upgrade. A physical device update has not been performed here.

## First complete CI run and native diagnosis

[Run 48985796773](https://github.com/Naeem-hashmi/Android-PDF-editor/actions/runs/48985796773) at source `8a6869616e9d3f19a8812dbcb99db609dc71a582` passed central verification: **256 cases, zero failures/errors, five intentional skips**, debug assembly and lint. All six native jobs executed nine cases each, with the same two failures per device. Release jobs were skipped; no 0.22 release was started.

- The reader test tag described the outer Scaffold area including the footer. Its 85%-height swipe landed on page controls rather than empty document space. The tag now describes the inset content area, and gestures cover the content's horizontal padding too. The actual page-change assertion is retained.
- The test TTS service lacked `android.intent.category.DEFAULT`. Android's `TtsEngines` queries services with `MATCH_DEFAULT_ONLY`, so the requested fixture was not discovered and TextToSpeech silently fell back to Google TTS; its network synthesis failed. The fixture now has the category, the native test explicitly asserts discovery and selects that installed test engine before UI captures. Production discovery uses the same flag, rejects unavailable explicit engines and restricts service binding to the selected engine so a fallback provider cannot receive text. A new binding regression test covers this contract.

Reference: https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/speech/tts/TtsEngines.java (engine discovery and `MATCH_DEFAULT_ONLY`). Corrections require local checks and another full native run; the failed native run is not a pass and produced no complete UI review evidence.

The native-fix local run passes SpeechTest (10), ReaderHeaderTest (1) and WorkspaceCoreTest (5), with no failures/skips, plus debug lint and updater-enabled compressed release assembly (6m28s). All four regenerated APK payload checks pass. Test-APK DEX inspection showed that its Kotlin runtime is deliberately supplied by the target app and is not packaged in the test APK. The separately launched test service is therefore implemented in Java using platform/Java classes only; its own process cannot rely on the instrumented target app's class loader. Java test-APK assembly and final debug lint also pass (46s and 2m56s). This service remains test-only. Corrected native device execution is still required.

## Second native run and submission-pack work

[Run 49004427521](https://github.com/Naeem-hashmi/Android-PDF-editor/actions/runs/49004427521) verifies `5b039e9effc6456a8f49f0da8f86ebbe16a2169f`. All six native jobs now pass actual TTS export and empty-content reader swipes: eight of nine cases pass per device. The remaining UI method stops at the same ambiguous “Gemini” text selector (provider field and usage summary). It now targets the Provider field. Central verification executes 257 cases with one timing failure: the Apply test observed the stored preference before the Applied control's next rendered frame. It now waits for that same visible Applied state, retaining the visibility and disabled assertions, rather than weakening them or scrolling to hidden feedback.

The owner requested a downloadable Play submission pack and public Privacy/Terms pages, confirmed Naeem Hashmi / naeemuldeen99@gmail.com / age13+ / Free / a new personal account. Official Play and ML Kit guidance was fetched on 2026-12-12. The policy and in-app text now disclose Google SDK technical diagnostics/usage metrics instead of a blanket no-analytics claim. The submission pack states the applicable12-testers/14-continuous-days closed-test prerequisite and does not invent account verification, tester evidence, IARC rating, videos or provider contracts.

The privacy-copy updater-enabled release assembly and lint tasks pass; its initially selected Settings test used the wrong updater-enabled unit-test variant and attempted WorkManager startup, so that command correctly failed overall. The correct default test variant then passes SettingsNavigationTest (1) and AiOcrSettingsTest (5), debug lint and instrumentation assembly in3m20s. All four latest APK payload checks pass. Legal pages pass Chromium heading/contact/overflow/keyboard checks on1440px light desktop and390px dark mobile, including200% root text. The independent legal-page reviewer requested only selection-color theming; after its correction and the same four recaptures plus two selection captures, it scored the sole finding resolved with ship at legal visual/content-presentation scope. This does not certify legal compliance or public hosting. Native review and hosting remain pending.

Public GitHub Markdown pages for Privacy, Terms and the submission pack were fetched anonymously with HTTP200 and verified developer/contact text in the rendered HTML, not only embedded script data. These are durable public document URLs. Enabling standalone GitHub Pages through the integration is blocked by HTTP403 (Resource not accessible by integration); no Pages deployment or predicted Pages URL is claimed. The pack records the verified fallback URLs and the owner's exact one-time Settings → Pages branch/docs setup. The independent HTML-page verdict does not certify GitHub’s surrounding Markdown UI or Play acceptance.

The Play-specific bundle also assembles with the GitHub updater disabled, using explicit unsigned validation mode (4m10s). Archive inspection confirms no `REQUEST_INSTALL_PACKAGES`, no signing certificate, matching bundled English/Urdu model hashes and16KB-aligned ARM64 native load segments. Size:50,979,749 bytes. This is not an upload-ready signed AAB or a claim that bundletool/Play-generated device APKs have been installed. The Play pack clearly distinguishes validation from signing/enrollment and review.


## Final complete CI verification

[Run 49006053990](https://github.com/Naeem-hashmi/Android-PDF-editor/actions/runs/49006053990), production source `1e4ccd441fc99d6dfa6540542dc178f534349fa9`, finished with overall **success**. Central verification reports **257 cases, zero failures/errors and five intentional skips**. Each of six native device configurations passes **9 cases**, for **54 native cases with no failures/errors/skips**: API 33, 34, 35, 36 and 37 phones, plus an API 37 dark tablet at font scale 1.3. All six produce 27 readable PNG captures, 162 total.

Two infrastructure problems required unchanged-source reruns: Robolectric SDK downloads initially received Maven HTTP 429, and the first API 37 tablet emulator displayed Android's “Process system isn't responding” overlay. The fresh verification and tablet reruns passed without weakening assertions or changing production code. The successful central artifact is `16631106418`; the successful tablet artifact is `16630474687` (selected by creation time, not numeric ID). Failed-attempt artifacts remain historical failure evidence.

The primary visual pass inspected current captures across all six configurations, with detailed phone and dark-tablet workspace montages. No material visual defect was identified in that bounded pass; the fresh independent native review also returned **SHIP for the scoped native UI finish**, with no material P0/P1/P2 findings and no correction, recapture or rebuild requested. The reviewer inspected all six contact sheets, detailed phone/tablet montages, targeted component source and the six native XML results. The stale failed tablet artifact was excluded. These results do not replace physical TalkBack, real provider requests, signed upgrade installation or Play review.

The latest privacy-source APK payload checks pass at 27,193,628 bytes (arm64), 25,990,092 (armv7), 27,530,228 (x86_64) and 50,416,594 (universal). These supersede the earlier local-size table above and remain unsigned validation artifacts.

## Play eligibility hold

The owner confirmed Free pricing and a personal Play account created after 13 November 2023. A subsequent review of [Gemini API Additional Terms](https://ai.google.dev/gemini-api/terms), effective 23 March 2026, identified an explicit 18+ requirement and restrictions on clients directed to or likely accessed by under-18s. The initially requested 13+ audience is therefore **not ready to submit with the current Gemini integration**. The owner must choose between an 18+ release retaining AI and a 13+ Play variant without cloud AI; associated policy and product changes have not been applied while that choice is pending. Regional, billing and other provider obligations still require review. No Play eligibility certification is claimed.


## Tagged release preparation — 13 December 2026

The owner requested the Android update. Tag `v0.22.0` points to `ae68a3f78abe89c84c99210752193b498b8dc143`. [Release run 49056304069](https://github.com/Naeem-hashmi/Android-PDF-editor/actions/runs/49056304069) passes central verification and all six native configurations. Downloaded XML reports confirm **257 unit/Robolectric cases, zero failures/errors and five intentional skips**, plus **54 native cases, zero failures/errors/skips**. Native production source remains unchanged from the previously reviewed 0.22 implementation; intervening commits add policy, validation and public-site files.

The intervening branch run 49054450958 failed two native jobs: API35's capture shows “Pixel Launcher isn't responding” over the menu, and API34 reported a Compose SlotWriter exception while destroying an Activity. The fresh tagged run passes both configurations without disabling assertions or changing application code. This is fresh-run evidence, not a claimed permanent framework/emulator fix.

`prepare_release` passes. Four unsigned APKs pass actual packaged English/Urdu model hashes, native/model DEFLATE and ARM64 16KB ELF checks. All four have package `com.naeemhashmi.pdfeditor`, version0.22.0/code23, minimum SDK29 and the direct-install updater permission. Release notes match the checked source. Prepared sizes: arm64 27,187,936 bytes; armv7 25,984,516; x86_64 27,523,964; universal 50,407,574.

At this checkpoint, `release` is waiting for the existing `pagewell-release` required reviewer, Naeem-hashmi. The agent has not approved deployment or changed protection. These unsigned preparation artifacts are not the final install/download deliverable. Signing, public assets, updater hashes and certificate continuity must be checked after owner approval. Play submission remains separate; no Play publication or provider-eligibility certification is claimed.


## Final publication check

v0.22.0 was published at 2026-12-13T02:41:34Z after owner approval; release run 49056304069 succeeded. The actual public ARM64 APK is 27,245,999 bytes, has version 0.22.0/code23, and matches its public updater JSON SHA-256. Its signing-certificate SHA-256 is `2ef6c097b7147eef4449816b160602b336f4101efd209e103c8ab4ce85b37963`, matching the actual public 0.21 APK. This verifies artifact continuity; physical in-place installation was not performed. Earlier waiting-for-approval text records a historical checkpoint.
