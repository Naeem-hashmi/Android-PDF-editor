# Pagewell — Play Console submission pack

Prepared: **12 December 2026**. Developer: **Naeem Hashmi**. Public support/privacy email: **naeemuldeen99@gmail.com**. Intended audience: **13 and over**, as confirmed by the owner. Pricing: **Free**. Account: **personal, created after 13 November 2023**.

یہ فائل Play Console میں قدم بہ قدم معلومات بھرنے کے لیے ہے۔ `COPY` والے حصوں کا متن کاپی کریں۔ `OWNER` یا `REVIEW` والی جگہیں حقیقی اکاؤنٹ/پالیسی معلومات کے مطابق مکمل کریں۔ APK کی کامیاب build کا مطلب Play پر اشاعت نہیں؛ signed AAB، declarations، testing اور Google review الگ مراحل ہیں۔ موجودہ app validation کی اصل حالت `VALIDATION_0_22_0.md` میں ہے۔

## Current provider-age decision — required before submitting

The owner initially selected 13+. A later check of Gemini API Additional Terms (effective 23 March 2026) found an explicit 18+ requirement and a prohibition on API clients directed to or likely accessed by under-18s: https://ai.google.dev/gemini-api/terms#age-requirements . **The 13+ audience entries below are on hold, not ready to submit with the current Gemini integration.** The owner has retained the 13+ intended audience and will complete Play Console’s target-audience and content-rating questions personally. Content rating and API eligibility are separate; the current Gemini integration’s eligibility remains unresolved. No Pagewell age-verification workflow has been added. Removing age wording from the public legal pages does not change provider requirements. Parental permission alone does not override provider age restrictions. Target-audience declarations must match the actual chosen app behavior. Region, billing and other provider terms also need review; changing an audience checkbox is not a certification of provider compliance.

## 1. What you need before submission

- Play Console developer account with identity, contact and any device/organization verification completed. Public developer name: **Naeem Hashmi**. Legal identity/address must match your verified account; this pack does not invent them.
- Unique application ID: `com.naeemhashmi.pdfeditor`. Confirm no different app already owns this ID in your Play account.
- A **release-signed Android App Bundle (`.aab`) built for Play**, not the GitHub APK or a debug APK. Build without the GitHub updater flag. Do not upload an unsigned bundle.
- Hosted, publicly readable privacy policy and the support email above.
- Store icon, feature graphic and actual release screenshots. See section 8.
- Completed Data safety, content rating, target audience, app access and special-permission declarations.
- Required testing and production access, where applicable. Do not invent tester counts or review results.

## 2. Create the app

Play Console → **All apps → Create app**.

| Console field | Value |
| --- | --- |
| App name | `Pagewell: PDF & Document Tools` |
| Default language | English (United States), `en-US` |
| App or game | App |
| Free or paid | **Free**, confirmed by the owner. No in-app purchase/billing flow is implemented. Provider API charges are separate. |
| Developer Program Policies / US export declarations | Read and accept only the declarations that apply to your verified developer account and distribution. |

Keep the app in testing until the release checks and listing requirements are complete.

## 3. Main store listing — COPY

### App name — 30 characters

```text
Pagewell: PDF & Document Tools
```

### Short description — 74 characters, within the 80-character limit

```text
Read, edit and organize PDFs and documents with OCR, notes and read aloud.
```

### Full description — within the 4,000-character limit

```text
Pagewell brings PDF tools, document reading, text recognition, notes and read aloud into one Android app.

WORK WITH PDFs
Organize, merge, split, rotate and compress PDFs. Add pages, scan documents, annotate, sign, fill supported forms and export results. Choose scrolling or single-page reading and adjust page colors for a more comfortable view.

READ AND EDIT DOCUMENTS
Open TXT, Markdown, HTML, JSON, CSS and JavaScript files, plus DOCX, PPTX and XLSX documents. Read structured text, find words, select specific passages and copy what you need. Edit text, slide text or spreadsheet cells in supported Office files and save a copy. HTML and code previews have explicit controls for running content and enabling online resources.

RECOGNIZE TEXT
Use on-device English and Urdu OCR, or configure your own Gemini, OpenRouter or OpenAI API key for optional cloud recognition. Choose a tested model, process pages in batches and resume from saved results. Review recognized text against the original before relying on it.

LISTEN AND TAKE NOTES
Read document text with an installed Android text-to-speech engine. Choose available languages and voices, adjust speed, move between sentences and optionally continue to the next saved page. Export available text as WAV audio. Create searchable notes and keep links to source documents.

MANAGE YOUR FILES
Browse supported documents, recent files and selected folders. Search, filter, sort, share and manage saved results. Optional broad storage access supports a document-library view; Android’s file and folder pickers remain available.

ACCESSIBILITY AND APPEARANCE
Pagewell includes labeled controls, screen-reader actions, paragraph reading, selective copy and dark appearance options. Controls remain available for page navigation alongside touch gestures.

YOU CONTROL ONLINE FEATURES
Offline tools process document content on your device. Google ML Kit/Play services may send technical diagnostics and usage metrics. Cloud OCR sends selected page images to your configured provider and may incur provider charges. Network speech voices and online web resources follow their providers’ policies. Pagewell has no advertising network or Pagewell account requirement.

Document compatibility, formatting and recognition accuracy depend on the file and selected engine. Some complex Office layouts and embedded features may differ from the original authoring application. Keep original files and review edited or converted results.

Support: naeemuldeen99@gmail.com
```

Do not add “all formats,” “100% accurate,” “fully accessible,” a guaranteed content rating, rankings or guaranteed Play Protect approval. These are not established by the current evidence.

## 4. Store settings and contact details

| Field | Value |
| --- | --- |
| App category | Productivity |
| Contact email | `naeemuldeen99@gmail.com` |
| Developer display name | `Naeem Hashmi` — set in the developer-account profile where required |
| Website | `https://github.com/Naeem-hashmi/Android-PDF-editor` — public app repository. |
| Phone | OWNER: your real number if required by your account/region. No number has been supplied. |
| Tags | Choose only tags actually offered by Console and relevant to document/PDF productivity. Do not invent unavailable tags. |

## 5. Privacy policy and Terms

Copy-ready policy source: `PRIVACY_POLICY.md`. Terms source: `TERMS_OF_USE.md`. Standalone web pages: `privacy/index.html` and `terms/index.html`, under the repository’s `docs` publishing folder.

Hosting status and verified live links are recorded in **section 16**. Use the confirmed public privacy URL in **App content → Privacy policy** and, where requested, the store listing. The URL must work without sign-in and remain available after this Cloud session. Terms are an additional public document; they do not replace the privacy policy.

The policy identifies Naeem Hashmi and the app, gives a real contact, and covers local files, Google SDK metrics, optional AI OCR, speech engines, web resources, deletion, backup and support privacy concerns. Age/content-rating declarations are handled separately in Play Console; the public legal pages do not assign a store content rating.

## 6. App content — routine declarations

| Console section | Current app answer / action |
| --- | --- |
| Ads | **No.** No advertising SDK/network is implemented. Google technical SDK telemetry is not an ad placement. |
| App access | Core app functions do not require a Pagewell account/login. See reviewer instructions below for optional external API keys. |
| Target audience | Select **13–15**, **16–17**, and **18 and over**, according to the owner’s 13+ decision. Do not select under-13 groups. |
| Designed for children | The app is not directed to under-13 children. Do not claim Families certification. Follow Console’s actual questions and regional requirements for teens. |
| In-app purchases | None implemented. If monetization changes, reassess Play billing and listing declarations. |
| Account deletion | Pagewell has no account creation/login system. A Pagewell account-deletion website is therefore not an implemented feature. Local deletion and provider/support-data requests are explained in the policy. Do not claim a provider account is a Pagewell account. |
| News / government / health / financial services | The current app is a document utility, not one of these services. Answer the actual questionnaire; reading user-provided health/financial documents does not make the app a regulated service. |

### App-access reviewer instructions — COPY

```text
Pagewell does not require a Pagewell account or login. Its PDF tools, document reader, file picker, local notes and offline OCR can be reviewed without credentials.

Use the system file picker or Android “Open with” to open a sample PDF, TXT, MD, HTML, DOCX, PPTX or XLSX file. Start text recognition from a PDF or from the OCR tool. Offline recognition is available without a provider API key. Read aloud uses a speech engine and voice installed on the device; voice data may need to be installed in Android speech settings.

Cloud OCR is an optional integration with the user’s own Gemini, OpenRouter or OpenAI account. Settings → Text recognition (OCR) → AI OCR → Model setup and testing lets the user save a provider key, fetch candidates, select a model, run the image test and apply it. Provider charges may apply. No test key is embedded in the app. If credentials for this optional feature are required for review, contact naeemuldeen99@gmail.com so a restricted, temporary reviewer credential can be arranged through the appropriate secure review channel.

All files access is optional. Individual files/folders can be opened with Android’s picker. For broad document-library browsing, grant the optional permission in Settings → Storage and return to Files.
```

Do not claim that reviewers can skip an optional feature if Console specifically requires access to it. Arrange valid, restricted reviewer access if requested; never paste your private production API key, keystore or passwords into a public listing or this repository.

### Content rating

Open **App content → Content rating**, enter `naeemuldeen99@gmail.com`, choose the applicable non-game app category and answer the actual IARC questions. The app has no built-in public social feed, user-to-user chat, gambling, advertising or authored mature-content catalogue. Users can open their own documents and optionally load web resources. Disclose those capabilities where the questionnaire asks about internet access/user-controlled content. **Do not copy a guessed rating such as “Everyone” or “PEGI 3”; IARC assigns the result.**

## 7. Data safety — evidence-based worksheet

Google’s form covers your app and included SDKs. “No data collected” is not an accurate blanket answer for this build: ML Kit documents technical collection, and enabled AI OCR sends page images off device.

### Known data flows

| Data / feature | Off-device behavior | Collection / optionality / purpose to assess |
| --- | --- | --- |
| Google ML Kit/Play services technical data | Device/app information, installation or device identifiers depending on bundled/thin feature, timing/performance, API configuration, input/output size, feature events and error codes | Declare applicable **Device or other IDs**, **App info and performance → Diagnostics** and applicable **App activity/App interactions**. Google identifies diagnostics and usage analytics. There is no general in-app SDK-telemetry opt-out; do not label automatic SDK metrics optional just because document tools are optional. Review the exact bundled SDK disclosures. |
| AI OCR page images / documents | Images and prompt sent over official HTTPS to Gemini, OpenRouter or OpenAI; recognized text returned and saved locally | **Files and docs**, and **Photos** for uploaded scanned/image pages as applicable; optional; **App functionality**. Do not assume provider retention is ephemeral. |
| Provider API key/account identifier | Key sent for authentication to the provider selected by the user | Assess **Personal info → User IDs** if it identifies the user’s provider account; optional; app functionality/account authentication and security. No Pagewell account is created. |
| Read aloud with an on-device voice | Text passed to another installed Android engine; no app-operated speech server | Local on-device processing is not by itself off-device collection. |
| Read aloud with a network voice | Chosen engine may send document text/network metadata to its provider | Assess optional document/text transfers under the current service-provider/user-initiated definitions. Pagewell does not control every external engine’s retention or transport. |
| Online HTML resources | User-enabled preview may request third-party scripts, styles, images and other resources | Audit the actual WebView flow; Google distinguishes controlled WebViews from users navigating the open web. Do not automatically declare no network data because the original HTML file is local. |
| Local notes, corrections, recent files and WAV exports | Local storage; no automatic Pagewell upload | Not collected off-device by Pagewell merely because saved locally. Explicit user sharing/export and an external storage provider have their own data handling. |
| Optional local OCR logs | Kept locally; raw provider text requires a second opt-in | No automatic support upload. Data a user chooses to email/share is a separate support transfer; do not publish documents or keys in screenshots/logs. |
| Support email | Address/message/attachments the user sends to the developer | Assess optional **Email address**, **Other in-app messages** or applicable support-content types and **Developer communications** purpose if within the app’s reportable scope. Use actual support retention, not an invented deletion period. |

### Shared versus collected

“Collected” and “shared” are different questions. A third party receiving data does not automatically mean Play’s “shared” checkbox applies: service-provider, legal-purpose and specific user-initiated/consented transfer exceptions exist. Apply an exception only when its real contractual and product conditions are met. OpenRouter may use underlying providers. **REVIEW: final sharing answers depend on provider terms, routing and the implemented consent flow; this pack cannot establish those contracts.**

### Form decisions you can fill from the current implementation

- **Collects or shares reportable user data:** Yes to collection of applicable Google SDK technical data and enabled cloud processing. Complete individual data types rather than selecting a universal “none.”
- **Purposes:** App functionality for OCR; Analytics/diagnostics for Google SDK usage/performance metrics according to its disclosure. Do not select advertising or personalization for a feature that does not do those things.
- **Optional cloud OCR:** User-configured and optional. Offline tools remain available.
- **Ephemeral:** Do not select Yes for cloud OCR without provider evidence. Google says ephemeral transfers still belong in the form even when excluded from the public display under its rules.
- **Encryption in transit:** Fixed AI endpoints and Google ML Kit telemetry use HTTPS. **REVIEW** the scope of all enabled web resources, support and user-selected network speech engines before answering the universal encryption question; do not promise all third-party engines are encrypted without evidence.
- **Deletion requests:** Local notes/task/key deletion is available; contact `naeemuldeen99@gmail.com` for support-data requests. Provider-held data requires that provider’s process. Do not claim Pagewell can remotely delete another provider’s records.
- **Independent security review:** Do not select a certification/badge unless the app actually obtained it.

### ML Kit categories — why this matters

The app includes bundled text recognition and the Play-services document scanner. Google’s disclosure lists technical diagnostics and usage analytics, including per-installation identifiers; thin features may also use a device identifier. This is not the same as sending document pixels to Google for on-device recognition, and not the same as an advertising SDK. Re-check the exact dependency versions before each material update.

**Remaining owner review:** provider service-provider/sharing eligibility, retention and universal transport answers; actual support-data practices; any future billing/analytics/SDK changes. These cannot be truthfully auto-filled from source alone.

## 8. Required visual assets

| Asset | Requirement / preparation |
| --- | --- |
| Store icon | 512 × 512 PNG, 32-bit with alpha; maximum 1024 KB. Use the shipped Pagewell identity; an Android adaptive-icon XML is not an uploadable store PNG. |
| Feature graphic | 1024 × 500 JPEG or 24-bit PNG without alpha. Use actual Pagewell branding/features, no rankings, fake badges or unsupported claims. |
| Phone screenshots | 2–8 actual PNG/JPEG screenshots; up to 8 MB each; each side 320–3840 px per current guidance. 9:16 portrait and/or 16:9 landscape. |
| Tablet screenshots | Add actual tablet views in the applicable 7-inch/10-inch Console groups. Do not stretch a phone screenshot. Follow the currently displayed size/slot requirements. |
| Preview video | Optional store promo video; separate from special-permission demonstration videos. No fabricated usage or accessibility guarantees. |

Suggested screenshot sequence: document reader; PDF tools; offline/AI recognition; compact read-aloud controls; notes; Files. Use non-sensitive sample documents. Keep permission dialogs, API keys, failure messages and test-only fixture labels out of marketing screenshots. Native QA screenshots document tests; they are not automatically a polished store listing asset set.

## 9. All files access declaration — COPY after verifying the video

The current main manifest requests optional `MANAGE_EXTERNAL_STORAGE`. Google permits certain core document-management/file-management use cases, but approval is not automatic.

**Core function:**

```text
Pagewell is a PDF and document management app. Its Files screen lets users discover, browse, open, search, filter, sort, rename, share and delete supported documents across shared storage. Users can then read, edit, recognize text in or organize those documents inside the app.
```

**Why broad access is used:**

```text
Optional All files access supports a device-wide document library and folder navigation across shared-storage locations. A single document picker grant does not provide that cross-folder library view. Access is used for document discovery and user-directed file management, not advertising, profiling or access to other apps’ private data. Users can revoke the permission in Android settings. Users who do not grant it can still choose individual files or folders through Android’s system picker.
```

**Demonstration video:** show fresh app → Settings/Storage permission explanation → Android permission grant → return to Files → device document library → folder navigation → search/filter → open, rename/share and delete a sample document. Show the picker fallback with permission denied. Use an accessible-to-reviewers video URL and paste the actual URL requested by Console; no video URL has been fabricated here.

If Google rejects the use case, prepare a Play-specific variant that omits this permission and uses picker/selected-folder access. Rebuild and re-test it; do not claim the permission was removed from the current manifest.

## 10. Foreground service declaration — COPY

Current service type: **dataSync** (`FOREGROUND_SERVICE_DATA_SYNC`). There is no Pagewell camera or media-playback foreground service to declare just because the app has a foreground camera screen or delegates speech to an installed TTS engine.

```text
Pagewell uses a dataSync foreground service for long-running, user-initiated local document processing, including PDF merging, compression, conversion and text recognition. Optional cloud OCR may transfer selected page images as part of that user-initiated task. A progress notification keeps the work visible when the user leaves the app. Users can cancel or pause applicable work and resume saved OCR progress. The service is not started for advertising or unrelated background tracking.
```

Video: start a sample OCR/conversion task → show its progress notification → leave the app → return to saved progress → pause/cancel or finish. Use the actual video URL and select the matching use case in Console. Android background restrictions still apply; do not promise execution after force-stop.

## 11. Build and signing for Google Play

Current source: version **0.22.0**, code **23**, min SDK **29**, compile/target SDK **36**. Android 10+ is the declared minimum; the native test matrix checks Android 13–17. Do not claim untested future versions.

Build from the tested release source with your upload signing configuration securely installed:

```sh
./gradlew clean bundleRelease
```

Do **not** pass `-PpagewellGithubUpdates=true`. The optional unsigned validation mode is not an uploadable final AAB. The Play variant was assembled locally as an **unsigned validation AAB** on 12 December 2026. Its archive has no installer permission or signing certificate; bundled OCR hashes and ARM64 16KB ELF alignment pass. It is not upload-ready and does not replace a final signed bundle/device-APK check.

Expected output:

```text
app/build/outputs/bundle/release/app-release.aab
```

Before upload, verify:

- Release signing is configured explicitly. The project can fall back to a debug key without a configured release key; a successful Gradle build alone does not prove upload signing.
- The AAB is signed with the registered upload key and the package/version are correct. Version codes must increase; if code 23 has already been uploaded in your Play app, use a new code and rebuild.
- The Play manifest has **no `REQUEST_INSTALL_PACKAGES`** and Pagewell’s GitHub updater is disabled. Play handles updates. Internet remains for optional cloud features and SDK behavior.
- Bundled English/Urdu OCR survives shrinking; native libraries support 16 KB pages. Verify the final bundle’s generated device APKs with Play/bundletool, not just an unrelated APK.
- Resolve App bundle explorer/device exclusions/native-crash and pre-launch report findings.

### Keep GitHub-to-Play upgrades compatible

The installed GitHub APK and Play-delivered APK must have the same package and app-signing certificate for an in-place upgrade. **An upload key is not necessarily the Play app-signing key.** Plan Play App Signing enrollment before accepting a different Google-generated app-signing key. The public v0.21.0 APK signer SHA-256 is:

```text
2ef6c097b7147eef4449816b160602b336f4101efd209e103c8ab4ce85b37963
```

Use the appropriate secure existing-key enrollment/export procedure offered by Console if you need to preserve that signing identity. Do not email or commit the private keystore. If you choose a different Play signing identity, existing GitHub installs will not seamlessly upgrade to the Play build.

## 12. Testing tracks and production access

1. Upload the signed Play AAB to **Internal testing** and add real testers. Share the Console-generated opt-in URL.
2. Test installation, TalkBack focus/actions, large text, dark appearance, file/folder grants, offline English/Urdu OCR, optional AI errors/resume, notes, TTS voices/export, camera and background progress on real devices.
3. Test an upgrade from the previous installed build with notes, settings, recent files and task progress present. Confirm no data loss and the actual signing identity.
4. Review pre-launch reports and fix reproducible crashes, ANRs, accessibility and policy issues.
5. If your **personal developer account was created after 13 November 2023**, current Google guidance requires a closed test with at least **12 testers continuously opted in for 14 days** before applying for production access. Internal testing alone does not meet that requirement. Your Console determines the applicable requirement; do not invent opt-ins or days.
6. Complete the production-access application where required, including honest feedback/test evidence. Then create a production release and choose an appropriate rollout.

The owner confirms a new personal account created after 13 November 2023, so the 12-testers/14-continuous-days requirement applies under the currently checked guidance. Tester accounts, continuous opt-in evidence, feedback and permission videos have not been supplied. Those are real submission prerequisites, not text that can be fabricated.

## 13. Release name and notes — COPY

Internal release name:

```text
0.22.0 (23)
```

English release notes, kept within the usual 500-character locale limit:

```text
<en-US>
Read aloud with installed Android voices and export WAV audio. Create searchable notes linked to documents. Choose OCR methods and tested AI models per document. AI recognition handles scanned pages with digital footers. Improved model setup, full-area page/tab swipes, compact search and editing menus. Saved recognition progress and edits are retained on resume.
</en-US>
```

Use Play-compatible notes: do not advertise Pagewell’s direct APK updater in the Play release. Confirm this feature set is in the exact uploaded AAB and native verification has passed before submitting.

## 14. Review contact — COPY

```text
Developer: Naeem Hashmi
Support email: naeemuldeen99@gmail.com
App: Pagewell
Package: com.naeemhashmi.pdfeditor
Intended audience: 13+
Core access: No Pagewell login required
Optional external integration: User-provided AI OCR API key
```

## 15. Final submission check

- [ ] Verified developer identity/contact and app registration.
- [x] Pricing: Free, confirmed by owner.
- [ ] Countries and distribution settings chosen by owner.
- [ ] All listing fields and image assets valid; screenshots show shipped behavior.
- [ ] Public privacy URL opens without login; app and policy agree.
- [ ] Data safety completed with Google SDK and optional provider flows, not “no data” by default.
- [ ] IARC questionnaire completed; rating generated by the service.
- [ ] Audience set to 13–15, 16–17 and 18+; no invented Families status.
- [ ] App-access instructions and any required restricted reviewer credentials supplied securely.
- [ ] Broad-storage and foreground-service declarations/video evidence supplied or permissions removed in a tested Play variant.
- [ ] Signed Play AAB checked; direct APK updater omitted; native/OCR payload validated.
- [ ] Signing identity/upgrade strategy chosen before Play App Signing enrollment.
- [ ] Tests, device checks and pre-launch report reviewed; unresolved app issues fixed.
- [ ] Account-specific closed-testing/production-access requirements completed.
- [ ] Release notes, rollout and final Console warnings reviewed before submitting for Google review.

## 16. Hosting status and public URLs

The following publicly readable GitHub document pages were verified anonymously with HTTP200 and readable developer/contact text on 12 December 2026. They persist beyond the Cloud session.

**Privacy policy URL — COPY into Console:**

```text
https://github.com/Naeem-hashmi/Android-PDF-editor/blob/ccr-2611473b-xmdb4p/docs/PRIVACY_POLICY.md
```

**Terms URL:**

```text
https://github.com/Naeem-hashmi/Android-PDF-editor/blob/ccr-2611473b-xmdb4p/docs/TERMS_OF_USE.md
```

**Online submission pack:**

```text
https://github.com/Naeem-hashmi/Android-PDF-editor/blob/ccr-2611473b-xmdb4p/docs/PLAY_CONSOLE_SUBMISSION.md
```

These are hosted Markdown document pages with GitHub navigation, not a claim that GitHub Pages is active or that Google has approved the policy. The separate styled HTML pages have been tested but cannot be activated through the current integration: `POST /repos/Naeem-hashmi/Android-PDF-editor/pages` returns **403 Resource not accessible by integration**. No extra password is required for the existing public document URLs.

For the cleaner standalone website, the repository owner can do this one-time setup:

1. Repository **Settings → Pages**.
2. **Build and deployment → Source → Deploy from a branch**.
3. Branch: **ccr-2611473b-xmdb4p**. Folder: **/docs**. Save.
4. Wait for the Pages deployment to finish; open the URL that GitHub displays.
5. Verify its `/privacy/` and `/terms/` pages without signing in, then replace the Console policy URL if desired. Do not paste a predicted URL before it works.

Keep the repository/branch and policy paths available; changing or deleting them can break the Console URL.

## 17. Official references checked on 12 December 2026

- Create app and listing limits: https://support.google.com/googleplay/android-developer/answer/9859152
- Data safety definitions/SDK responsibility: https://support.google.com/googleplay/android-developer/answer/10787469
- ML Kit technical-data disclosure: https://developers.google.com/ml-kit/android-data-disclosure
- Document scanner implementation/model downloads: https://developers.google.com/ml-kit/vision/doc-scanner/android
- Broad storage access: https://support.google.com/googleplay/android-developer/answer/10467955
- Foreground service declarations: https://support.google.com/googleplay/android-developer/answer/13392821
- Personal-account closed testing: https://support.google.com/googleplay/android-developer/answer/14151465
- Store visual assets: https://support.google.com/googleplay/android-developer/answer/9866151
- App signing: https://support.google.com/googleplay/android-developer/answer/9842756
- Current target API rules: https://developer.android.com/google/play/requirements/target-sdk

The current target-API page states that submissions from 31 August 2026 must target Android 16/API 36 or higher, with platform-specific exceptions. Re-check Console and the linked policies at the actual submission date. This pack prepares a submission; it does not certify Google approval, legal compliance in every region, independent security certification or testing that has not occurred.
