# Optional AI OCR

Offline English/Urdu OCR remains available and bundled. Cloud OCR is off until you configure and enable it. It sends document page images to the provider you choose; that provider's privacy and billing rules apply.

## Set up

1. Open Settings → Text recognition (OCR) → AI provider and model and choose Gemini, OpenRouter or OpenAI.
2. Use Get API key to open the provider's official site. Create a key in your own account. Enter it in the app and choose Save key. Do not put keys in chat, issues, screenshots or git.
3. Choose Refresh models. The default list shows successfully OCR-tested models for your current key. Use Find a model to test to see current API candidates. OpenRouter reports image-input/text-output capability and expiration metadata; Gemini/OpenAI do not expose full OCR capability metadata. Select a candidate and choose Test OCR. This sends a generated PAGEWELL 123 image and checks the actual response; provider charges may apply. A successful test is required before enabling a newly selected model. It does not guarantee accuracy for every document.
4. Open Advanced options to choose pages per request (1, 5, 10 or 20) and image resolution. Smaller batches are safer for long pages and models with limited output. The selected page count is retained for each request except a shorter final/explicit-retry batch. Images may be reduced to fit request limits; the configured resolution is a maximum. An oversized batch that cannot fit fails clearly instead of silently shrinking to one page.
5. Enable Use AI for PDF text extraction. The verified choice applies immediately; no separate Save settings button is needed. Changing provider/model turns the prior AI default off until you test and enable the new choice. Active batch/resolution changes save automatically. New OCR text-extraction tasks use this configuration. Existing tasks retain their saved configuration until you explicitly resume using current settings.

Automatic OCR keeps existing digital text and sends only pages needing recognition. Force-OCR mode sends all unfinished pages. Never-OCR mode does not use AI. Searchable PDF creation continues using offline OCR because AI text responses do not provide reliable word coordinates.

## Progress and recovery

OCR tasks open their reader directly. Reader options offers saved-page results/retry, Pause AI OCR and Resume unfinished pages. An unfinished page shows its error and a Retry action; pause active processing before retrying it. Page results has All, Saved, Failed, Pending and No text filters. Successful empty results remain checkpointed. Completed, validated pages are checkpointed separately and are not uploaded again when resuming. A specific unfinished page can be retried while the task is paused. You can change the provider/model in Settings and choose Resume using current AI settings.

Rate/server failures receive bounded retries. Invalid multi-page responses pause that batch with page errors; requests never silently switch to individual pages. Use a smaller selected batch/model and Resume using current AI settings when necessary. Explicit Retry page still sends only that requested page. Authentication or connection failures retain completed results. An interrupted in-flight request may already have been charged and can be charged again when retried. Review AI transcription against the original, especially handwriting, tables and mathematical notation.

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

Direct GitHub builds display the download size when available, plus downloaded/remaining MB and estimated time. Downloads run as foreground work and notify when the verified file is ready. Return to Pagewell and select Install update; Android requires installation confirmation. Update notifications can be enabled in Settings → Updates and about. Checks run periodically when Android allows, rather than as instant server push.

Play Protect's unfamiliar-app/reputation prompt and Android's unknown-source installation confirmation cannot be disabled by Pagewell. Keep Play Protect enabled. A stable release signing identity and eventual reviewed Play Store distribution are the appropriate distribution path.
