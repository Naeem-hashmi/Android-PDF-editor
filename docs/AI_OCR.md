# Optional AI OCR

Offline English/Urdu OCR remains available and bundled. Cloud OCR is off until you configure and enable it. It sends document page images to the provider you choose; that provider's privacy and billing rules apply.

## Set up

1. Open Settings → Text recognition (OCR) → AI OCR → Model setup and testing and choose Gemini, OpenRouter or OpenAI.
2. Use Get API key to open the provider's official site. Create a key in your own account. Enter it in the app and choose Save key. Do not put keys in chat, issues, screenshots or git.
3. Choose OCR model to open model discovery and fetch current choices; Refresh is in that screen’s header. This lists current provider-returned candidates after excluding known retired and irrelevant models; listing alone does not prove access. Select a model and continue to model testing. OpenRouter reports image-input/text-output capability and expiration metadata; Gemini/OpenAI do not expose full OCR capability metadata. Select a candidate and choose Test OCR. This sends generated PAGEWELL 123 images using the selected pages-per-request size and checks the actual response; provider charges may apply. Verification is specific to the provider, model, key and batch size. A successful test is required before enabling a newly selected model. It does not guarantee accuracy for every document.
4. Open Batch and images to choose pages per request (1, 5, 10 or 20) and image resolution. Smaller batches are safer for long pages and models with limited output. The selected page count is retained for each request except a shorter final/explicit-retry batch. Images may be reduced to fit request limits; the configured resolution is a maximum. An oversized batch that cannot fit fails clearly instead of silently shrinking to one page.
5. Choose Apply for new tasks. The verified choice applies immediately; no separate Save settings button is needed. Changing provider/model turns the prior AI default off until you test and enable the new choice. A changed batch size needs another successful batch test before Apply. Resolution changes retain the tested batch identity. New OCR text-extraction tasks use this configuration. Existing tasks retain their saved configuration until you explicitly resume using current settings.

Choosing AI sends every unfinished page image for recognition, including scanned pages with digital footers. Unedited digital extraction results are replaced; user corrections and validated recognition results are retained. Never-OCR mode does not use AI. Searchable PDF creation continues using offline OCR because AI text responses do not provide reliable word coordinates.

## Progress and recovery

OCR tasks open their reader directly. Reader options offers saved-page results/retry, Pause AI OCR and Resume unfinished pages. An unfinished page shows its error and a Retry action; pause active processing before retrying it. Page results has All, Saved, Failed, Pending and No text filters. Successful empty results remain checkpointed. Completed, validated pages are checkpointed separately and are not uploaded again when resuming. A specific unfinished page can be retried while the task is paused. Recognition method in the reader’s More menu switches a paused task to offline OCR or a verified provider/model. Choose AI model opens task-specific setup and testing without changing the app default. PDF and recognition-tool menus also let you choose a method before starting.

Rate/server failures receive bounded retries. The optional Recover failed batches switch retries a rejected or invalid multi-page response one page at a time for that group, then returns to the selected batch size. Its recovery queue is checkpointed across pause/resume, and saved pages are skipped. New model setup enables this option; older saved tasks retain their prior configuration until Resume using current AI settings. Individual recovery may incur extra charges. Authentication, credit, missing-model, quota, connection and server errors pause without individual fan-out. With recovery off, invalid batches pause with page errors. Explicit Retry page still sends only that requested page. Every request uses attachment IDs 1–N and maps validated responses back to the original document page numbers, including offset/non-contiguous retry groups. Authentication or connection failures retain completed results. An interrupted in-flight request may already have been charged and can be charged again when retried. Review AI transcription against the original, especially handwriting, tables and mathematical notation.

These are interactive multi-image requests, not Gemini's asynchronous Batch API. No remote batch-job identifier or discounted asynchronous billing is implied.

Foreground work supports ordinary recents dismissal. Allow notifications to see progress outside the app. Android force-stop, OEM battery restrictions, background-service limits and network loss can interrupt work; reopen the app and resume saved progress. No application can guarantee execution after force-stop.

## Usage and keys

OpenRouter's Refresh usage reads actual key budget/usage from `/key` and displays a timestamp. This is not a guarantee of account credit or model rate limits. Gemini/OpenAI do not expose a universal remaining balance through these normal API keys; the app reports that limit and links to the real dashboard. Unknown is never displayed as a fabricated zero balance.

Keys are encrypted using Android Keystore AES/GCM and stored in backup-excluded app-private storage. They are transmitted only in authentication headers to fixed official HTTPS provider hosts. Remove a key from Settings at any time. Provider keys are separate from Pagewell's protected APK release-signing key.

Official key/dashboard links:

- Gemini: https://aistudio.google.com/api-keys and https://aistudio.google.com/usage
- OpenRouter: https://openrouter.ai/settings/keys and https://openrouter.ai/activity
- OpenAI: https://platform.openai.com/api-keys and https://platform.openai.com/usage

## Updates

Direct GitHub builds display the download size when available, with a compact downloaded/total MB line and estimated time. Screen-reader descriptions include remaining MB. Downloads run as foreground work and notify when the verified file is ready. A verified foreground download opens Android’s installer automatically once. If the download finishes in the background, return to Pagewell to continue. Install update remains available if the installer is cancelled; Android requires installation confirmation. Update notifications can be enabled in Settings → Updates and about. Checks run periodically when Android allows, rather than as instant server push.

Play Protect's unfamiliar-app/reputation prompt and Android's unknown-source installation confirmation cannot be disabled by Pagewell. Keep Play Protect enabled. A stable release signing identity and eventual reviewed Play Store distribution are the appropriate distribution path.

## Diagnostics

Settings → Text recognition (OCR) → AI OCR → OCR diagnostics provides opt-in local logs with Copy/Clear. Metadata contains stages, model, page counts, HTTP status and timing, without API keys, request images or document request bodies. Provider response text has a separate opt-in because it can contain document text; review it before sharing. Entries are bounded and kept in backup-excluded private storage. Turn logging off to stop capture. Logs are diagnostic evidence, not a guarantee that any model or batch will succeed.
