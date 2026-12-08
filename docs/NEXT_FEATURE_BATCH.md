# Pagewell 0.18.0 development and validation status

## Implemented

- Directory MIME aliases, selected-subfolder URI handling and direct in-app folder routing. Primary-storage directory browsing uses granted all-files access; scoped provider folders remain supported. Folder errors offer Choose folder access.
- Reader Read/Edit and editing-unit selection moved into the header menu. Editing hides reading/font controls. Text-size changes are announced. Source-document mode controls are in the toolbar; Office unit selection is in its editor header. Document options include Share. Markdown no longer offers Web view.
- HTML preview permits inline data images, explicitly selected local asset folders and opt-in HTTPS resources. Network resources start disabled; file/content URL access, popups and WebView permissions stay blocked. Progress/errors are surfaced.
- Office related styles/shared strings and percent-containing slide-part targets. Missing slide relationships produce an error rather than silently skipping slides. Generated Office print layout remains approximate.
- Gemini, OpenRouter and OpenAI clients use real model endpoints and provider responses. No seeded model list or fabricated balance. Keys use Android Keystore AES/GCM in noBackupFilesDir.
- AI settings: provider key/dashboard links, fetched model picker, 1/5/10/20-page requests, image resolution and explicit default-cloud selection. OpenRouter key budget/usage is fetched; unsupported remaining balances display unknown with dashboard access.
- PDF text extraction renders page images with bounded interactive requests, strict page mapping, atomic page checkpoints, rate/server retries and individual fallback for invalid batches. Three consecutive invalid responses pause processing to limit further charges. Network/auth failures retain progress. Tasks offer pause/resume, saved-page reading and specific-page retry.
- Work-generation guards prevent old canceled workers from overwriting a newer retry. Task index and page results use atomic persistence, with actual storage errors surfaced.
- APK downloading uses foreground WorkManager work with MB/remaining/ETA notification progress. Installation is handed back to the app and Android's confirmation UI. Opt-in periodic release checks run when Android allows; this is not instant push delivery.
- Privacy policy, README and Play declarations describe optional cloud uploads and online preview resources. Installer permission remains GitHub-build-only.

## Verification

The first full local run exercised 186 cases: one settings regression failed, four benchmark cases were intentionally skipped. The regression was fixed: builds with the updater disabled must not initialize its WorkManager observer.

An expanded focused run then passed 36 of 37 cases, including encrypted-key tamper detection, real-response model discovery, OCR resume without reuploading a completed page, stale-worker guards and settings. The remaining reader-header test found an ambiguous test selector (title and button both named Read); the header now has an explicit accessible Reader view label and the selector was corrected. The final reader/settings/stale-worker/screenshot rerun passed. Debug and instrumentation APK assembly and debug lint passed (zero errors). Final AI/error/resume/stale-worker/folder checks passed (10 cases). Updater-enabled R8 release assembly and all four payload/compression checks passed; arm64 is about 26.87 MB. GitHub device verification and protected human signing approval remain required.

Native instrumentation tests were expanded to check real Android Keystore storage and offline HTML CSS/inline images, in addition to PDFium, bundled English/Urdu Tesseract and WebView. They must run on the required GitHub Android 13–16 matrix. The Cloud machine has no KVM/emulator available; an instrumentation APK build alone is not a device test.

## Known limits / evidence still needed

- No provider account key was supplied. Authenticated live OCR/usage with a real account has not been claimed as tested. Enter keys inside the app, never in chat or git.
- The exact ipdf repository URL is still pending; no project has been guessed or copied.
- The original failing PPTX/PDF and Play Protect screenshot have not been supplied. Full Microsoft Office layout fidelity and arbitrary damaged/encrypted Office files are not claimed. Play Protect reputation prompts cannot be suppressed by app code.
- Interactive multi-image requests are not Google's asynchronous Batch API. Interrupted in-flight requests may be charged again. No fabricated word boxes/confidence are used for searchable PDF; offline OCR remains bundled for that tool.
- Normal recents dismissal is supported by foreground work. Android force-stop, OEM restrictions, network availability and background-service limits remain platform constraints.
- Physical TalkBack, OEM installer, camera and real storage-provider checks remain required; no guarantee is made for unreleased Android platforms.

## Official research references

https://ai.google.dev/api/models
https://ai.google.dev/gemini-api/docs/image-understanding
https://ai.google.dev/gemini-api/docs/batch-api
https://openrouter.ai/docs/api-reference/models/get-models
https://openrouter.ai/docs/api-reference/api-keys/get-current-key
https://platform.openai.com/docs/api-reference/models/list

## Final status

The batch is committed and pushed as v0.18.0. Final verification run 48025646969 passed all five native API jobs (33, 34, 35, 36, 37.0) and the 191-case host suite; 25 native cases passed and four host benchmark cases were intentionally skipped. Test-only Espresso 3.7.0 and callback-wait fixes resolved the Android 17 harness/async-test failures. Release run 48021412614 is waiting for the owner’s required signing approval. Do not approve on the owner’s behalf. See VALIDATION_0_18_0.md for results and AI_OCR.md for setup and practical limits.
