# Privacy Policy

Effective date: 13 December 2026. Pagewell is developed by Naeem Hashmi. Contact: naeemuldeen99@gmail.com.

## What Pagewell does

Pagewell provides PDF and document tools, offline text recognition, optional cloud OCR, document notes and read-aloud/audio export. In versions with Community Library, browsing and saving books need no account. Google sign-in through Supabase provides an account identifier and email for publishing, rating and moderation. Supabase processes connection information, published text including corrections, book details, ratings, reports and moderation history in the United States. Text and metadata approved for publication are public. Library administrators can see account emails, reports, ratings and optional review comments to investigate issues. Review comments are only for moderators. Hiding a rating removes it from the public average. Library publication excludes source PDFs, private notes and API keys. Offline copies stay on your device until removed. Versions with persistent sign-in encrypt library session tokens with Android Keystore in backup-excluded app storage. Sign out to remove the saved session from this device.

## Documents and local storage

Offline document tools and Tesseract OCR process document content on your device. Pagewell stores working copies, recognition results, corrections, notes, recent-file information and preferences locally. When you read online, Pagewell stores opened Library pages, your place and any edits on this device. Save offline downloads the whole book. Task inputs/results remain available for recovery until you delete their task data or clear app storage. Temporary working/cache files may be cleaned automatically. Exported files are saved to the destination you choose and may remain after uninstalling the app.

## Google ML Kit and Play services

Pagewell includes Google ML Kit text recognition and an optional Google document scanner. Recognition/scanning of document content runs on the device. Google Play services may download scanner components or models. Google documents collection of device/app information, installation or device identifiers depending on the feature, performance, API configuration, input/output sizes, feature events and error codes for diagnostics and usage analytics. This technical SDK collection is distinct from Pagewell operating its own analytics service. Google states that ML Kit telemetry is encrypted in transit using HTTPS. See https://developers.google.com/ml-kit/android-data-disclosure and https://policies.google.com/privacy.

## Optional AI text recognition

If you configure and use AI OCR, selected document page images, the OCR prompt and authentication credentials are sent to the provider you choose: Google Gemini, OpenRouter or OpenAI. The provider returns recognized text; validated text and progress are stored locally. Requests use official HTTPS endpoints. Your provider account may be charged. Provider processing, retention, model routing and deletion rules apply; Pagewell does not promise that provider processing is ephemeral. OpenRouter may route requests to an underlying model provider. Pausing prevents further requests, but a request already sent may complete or be charged. Review sensitive documents before choosing cloud recognition. If you request a book summary and details in versions with PDF import in Library, Pagewell sends the prompt and corrected text of the first ten pages only (or all pages of a shorter book) to your selected AI provider. Version 0.24.2 uses excerpts of up to 1,600 characters each from the first five and last two pages instead. Review the suggestions before publishing.

## Provider privacy and keys

Provider policies: https://policies.google.com/privacy ; https://openrouter.ai/privacy ; https://openai.com/policies/privacy-policy/ . API keys are encrypted with Android Keystore and kept in backup-excluded app-private storage. They are sent to the selected provider for authentication. Remove keys in Settings → Text recognition (OCR) → AI OCR. Removing a key locally does not delete information already held by that provider; use its account controls or support.

## Read aloud and audio export

Read aloud and WAV export pass selected document text to the Android speech engine chosen on your device. On-device voices process locally. Network voices may send text and network metadata to their engine provider under its policies. Pagewell cannot set the retention rules of every installed speech engine. Playback is tied to the reading screen. Audio export uses temporary private files and the destination you select; controlled cancellation removes export intermediates.

## HTML previews and links

Local code previews block network resources by default. If you enable online resources, the page may contact third-party hosts and those hosts may receive request data, including network identifiers and information requested by that page. Links you explicitly open in another browser follow that browser and website’s policies. Pagewell does not control third-party pages.

## Permissions

Camera is used when scanning. Notifications show task progress/results and optional update alerts. Optional All files access lets the Files screen discover and manage supported documents across shared storage; it can be revoked in Android settings. Individual files/folders can also be selected with Android’s picker. Pagewell does not request microphone, contacts or location access for these features.

## Updates and distribution

Direct GitHub APK builds contact GitHub to check for and download releases and may open Android’s installer after a verified download. Android controls installation confirmation. The Google Play distribution is built without Pagewell’s direct-APK updater/installer permission and uses Play for updates. GitHub and Google apply their own service privacy policies.

## Diagnostics, sharing and support

Optional local OCR diagnostics can record request stages, status, timing and errors. Library diagnostics include import, page checks, AI suggestions and publication status codes. The Library stage logs omit book text, titles and credentials. API keys and request images are omitted. Provider response text has a separate opt-in because it can contain document content. Logs are bounded and backup-excluded. Nothing is automatically uploaded to a Pagewell support server. If you copy/share logs, documents, notes or audio, only send information you intend the recipient to receive. Email support receives the address and contents you choose to send; do not send API keys, signing keys or document passwords.

## Retention, deletion and backup

Delete notes from Notes; remove saved exports through Files or your chosen file manager; delete task data to remove its private inputs/results/corrections. Recent-file entries and cache/preferences can be cleared through applicable app or Android settings. Clearing app storage or uninstalling removes app-private data. Pagewell excludes its private data from Android cloud backup/device transfer. This does not remove separately exported files, files backed up by another app, emails you sent or provider-held data. Contact naeemuldeen99@gmail.com for support-data deletion requests; third-party data requests must also be directed to the relevant provider. In Library, open My books and select Delete library account to remove the account, uploaded books, ratings and associated reports. Alternatively, email naeemuldeen99@gmail.com from your sign-in address with the subject Delete library account. Previously downloaded copies may remain on other devices.

## Security and passwords

Pagewell uses Android sandboxing, Keystore protection for provider keys and HTTPS for its fixed AI endpoints. PDF protect/unlock passwords are held in memory for their task rather than intentionally saved as credentials. No system is guaranteed risk-free. Protect your device and provider accounts; encryption and transport rules of a separately chosen speech engine or website are governed by that service.

## Privacy concerns

If you believe a child has provided personal information through support, contact naeemuldeen99@gmail.com.

## Public website

The public Pagewell website provides help and release downloads without an account or support form. Its download pages may request public release information from GitHub; GitHub receives normal connection/request information under its policies. Website hosting providers also handle request metadata under their own policies. No Pagewell advertising or analytics script is embedded. If you choose Light or Dark, the website stores that preference in your browser when local storage is available. Choosing System removes the preference. Email links open your email application and send only what you choose to write.

## Changes and contact

This policy may change when features or service practices change. The effective date identifies the current version. Developer: Naeem Hashmi. Support and privacy contact: naeemuldeen99@gmail.com.
