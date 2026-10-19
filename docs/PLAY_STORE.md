# Google Play: declarations checklist

| Item | What to declare |
|---|---|
| **Data safety** | "No data collected", "No data shared". Data is processed only on the device. (Note in the form that Google Play services' document scanner/ML Kit are Google components; Pagewell has no internet permission.) |
| **Privacy policy URL** | Host `docs/PRIVACY_POLICY.md` (e.g. GitHub Pages) and link it. The same text is in the app under Settings › Privacy policy. |
| **Foreground service type** | `dataSync`. Justification: "Long-running, user-initiated local file processing (merging, compressing, converting and OCR of PDFs) that continues when the user leaves the app; progress is shown in a notification." Android lists local file processing under dataSync. Record a short video of a task running with its notification. |
| **All files access (`MANAGE_EXTERNAL_STORAGE`)** | Permitted use: *document management / file manager*. Justification: "Pagewell is a PDF and document manager; the Files tab lets users browse, open, rename and organise PDFs and Office documents anywhere on the device." It is optional, so the app works fully without it. If Play rejects it, remove the permission line from the manifest; the Files tab already falls back to the system picker and the app's own folder. |
| **Notifications** | Runtime permission on Android 13+, asked once; only task progress/results. |
| **Camera** | Requested at runtime when you first scan, for the built-in document camera. Photos stay on the device; declare no data collected. |
| **Target API** | targetSdk 36. |
| **App signing** | Copy `keystore.properties.example` to `keystore.properties` (git-ignored) and point it at your upload key, see [`INSTALL_WARNINGS.md`](INSTALL_WARNINGS.md); publish an Android App Bundle (`./gradlew bundleRelease`) so Play delivers per-device native libraries (smaller downloads). |
| **Content rating** | Utility/productivity, no user-generated content shared. |
