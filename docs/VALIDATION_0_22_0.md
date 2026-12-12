# Pagewell 0.22.0 validation

Status: implementation and verification in progress. Version 0.22.0 / code 23 is not yet published. Public v0.21.0 is the preceding release, not this feature set.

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
