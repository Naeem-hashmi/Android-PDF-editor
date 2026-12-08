# Google Play: declarations checklist

| Item | What to declare |
|---|---|
| **Data safety** | Declare the actual optional AI OCR transfers: document page images and OCR text are processed by the user-selected provider. Assess current Play definitions, user-initiated transfer exceptions, provider retention and dependency behavior before submitting; do not automatically declare no data collected/shared. Online HTML previews can contact third parties when enabled. Play builds omit the APK installer permission but retain internet for these optional features. |
| **Privacy policy URL** | Host `docs/PRIVACY_POLICY.md` (e.g. GitHub Pages) and link it. The same text is in the app under Settings › Privacy policy. |
| **Foreground service type** | `dataSync`. Justification: "Long-running, user-initiated local file processing (merging, compressing, converting and OCR of PDFs) that continues when the user leaves the app; progress is shown in a notification." Android lists local file processing under dataSync. Record a short video of a task running with its notification. |
| **All files access (`MANAGE_EXTERNAL_STORAGE`)** | Permitted use: *document management / file manager*. Justification: "Pagewell is a PDF and document manager; the Files tab lets users browse, open, rename and organise PDFs and Office documents anywhere on the device." It is optional, so the app works fully without it. If Play rejects it, remove the permission line from the manifest; the Files tab already falls back to the system picker and the app's own folder. |
| **Notifications** | Runtime permission on Android 13+, asked once; only task progress/results. |
| **Camera** | Requested at runtime when you first scan, for the built-in document camera. Offline scanning keeps photos on device; images selected for optional cloud OCR are sent to the configured provider. |
| **Target API** | targetSdk 36. |
| **App signing** | Copy `keystore.properties.example` to `keystore.properties` (git-ignored) and point it at your upload key, see [`INSTALL_WARNINGS.md`](INSTALL_WARNINGS.md); publish an Android App Bundle (`./gradlew bundleRelease`) so Play delivers per-device native libraries (smaller downloads). |
| **Content rating** | Utility/productivity, no user-generated content shared. |

## Distribution and compatibility validation

Build a Play bundle without `-PpagewellGithubUpdates=true`. Play must handle its own updates; do not include the direct-APK installer in that distribution. The release signing certificate must be planned before enrolling in Play App Signing: using a different Play signing certificate prevents a seamless upgrade from a GitHub APK.

The current project compiles and targets API 36. Android 13, 14, 15 and 16 correspond to APIs 33–36. Automated framework tests are useful but do not substitute for installation, TalkBack, storage-provider, camera, background-task and in-place-upgrade tests on those releases. Add Android 17 and later to the device test matrix when their SDKs and devices are available. No blanket guarantee of compatibility with unreleased Android versions is possible.

Play Console publishing still requires the owner's account, app registration, store listing, policy declarations, privacy URL and review. A successful APK workflow does not mean the app is published on Play. Never disable Play Protect to make a test pass. If Google identifies a release as harmful, investigate the exact verdict and use the official appeal process where appropriate.
