# Installing Pagewell without scary warnings

When the APK is installed straight from a file, Android shows up to three separate warnings:

| Warning | Who shows it | Why |
|---|---|---|
| "For your security, your phone is not allowed to install unknown apps from this source" | Android | Any APK that does not come from an app store. It is asked once for each app that opens APKs (Files, Chrome, WhatsApp…). |
| "Unsafe app blocked" / "Scan app?" | Google Play Protect | Play Protect has never seen this app. It is more suspicious when the app is **signed with the public debug key** (which is how test builds are signed) and when it asks for **All files access**. |
| "App not installed: developer not verified" (or an extra confirmation flow) | Android developer verification | Since 30 Sept 2026, certified phones in Brazil, Indonesia, Singapore and Thailand only install apps from registered developers. Google plans to roll this out worldwide during 2027. |

## What code can fix

Already done in this project:

- No internet permission, no ads, no trackers, and up-to-date `targetSdk` (36). Old target SDKs trigger Play Protect warnings on their own.
- **Release signing with a real key.** `app/build.gradle.kts` signs release builds with your own key when `keystore.properties` exists (copy `keystore.properties.example`), or when `PAGEWELL_STORE_FILE`, `PAGEWELL_STORE_PASSWORD`, `PAGEWELL_KEY_ALIAS` and `PAGEWELL_KEY_PASSWORD` are set. Without them it falls back to the debug key. Both files are ignored by git, so **never commit a keystore or its passwords**.
- `./gradlew bundleRelease` builds the `.aab` that Google Play needs.

What code cannot do is remove the warnings by itself. Android shows them for anything installed outside a store from a developer Google does not know. The fix is distribution, not code.

## Will my existing Play Store key remove the warnings?

Not by itself.

- Trust is given **per app** (package name plus signing certificate), not per key. Signing Pagewell with the key of your other app does not make Play Protect or Android treat Pagewell as that app.
- With Play App Signing, Google holds the real app signing key; what you hold is the **upload key**. Reusing an upload key across apps is allowed, but it gives no extra trust.

What your existing **Play Console developer account** does give you is far more useful:

1. **Publish Pagewell in that same account**, even just on the **Internal testing** track. Add each user's Google account as a tester and send them the opt-in link. They install and updates from the Play Store, so:
   - there is no unknown-sources prompt;
   - there is no Play Protect warning;
   - verification is already satisfied, because Play developer accounts are registered developers.

   Internal testing allows up to 100 testers and is usually available within minutes.
2. Create a **new upload key** for Pagewell, or reuse your existing one, and keep it outside the repo. Upload the `.aab`.
3. If you still want to share the APK directly: register the package name `com.naeemhashmi.pdfeditor` and its signing certificate under Android developer verification in the same account. If Play Protect still flags it, submit it through the Play Protect appeals form.

Please do not send the keystore file or passwords in chat or commit them. Put them in `keystore.properties` on your own computer and build there, or store them as CI secrets.

## Recommended order

1. Make a release key (`keytool -genkeypair -v -keystore pagewell-upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000`) and fill in `keystore.properties`.
2. Run `./gradlew bundleRelease` and upload the `.aab` to a new app in your Play Console, on Internal testing.
3. Complete the declarations in [`PLAY_STORE.md`](PLAY_STORE.md), including Data safety, the foreground service, and All files access. You can remove All files access for an even smoother review; the app works without it, through the system file picker.

References: [Android developer verification](https://developer.android.com/developer-verification), [Play Console: set up an open, closed or internal test](https://support.google.com/googleplay/android-developer/answer/9845334).

## In-place updates for direct APK installs

GitHub Actions checks the debug build, runs unit tests and lint, and uploads the
debug APKs as the **Pagewell-debug-APKs** artifact after those checks pass. Debug
artifacts are test builds. Their signing key can differ from an installed copy.

To prepare an in-place update, configure the Actions secrets
`PAGEWELL_KEYSTORE_BASE64`, `PAGEWELL_STORE_PASSWORD`, `PAGEWELL_KEY_ALIAS`,
and `PAGEWELL_KEY_PASSWORD` using the existing installation's signing key. Set
the repository variable `PAGEWELL_SIGNER_SHA256` to the certificate digest from
`apksigner verify --print-certs` on the existing APK. Keep the package ID
`com.naeemhashmi.pdfeditor` and increase the version code for every release.

Update `docs/RELEASE_NOTES.md` for each release. A `v<versionName>` tag triggers
the verified release build and prepares a GitHub release draft with
`pagewell-universal.apk` and `pagewell-update.json`. The workflow checks the
signer, package and tag, and verifies that the APK contains the OCR libraries and
models before it creates the draft. Review the draft and publish it when ready.
The updater requires a public release endpoint. People signed into a private
repository can download its release assets manually.

For a separate public GitHub release repository, build with
`-PpagewellGithubUpdates=true -PpagewellUpdatesRepository=owner/repo` and place
the APK and matching JSON manifest there. Build Google Play bundles without the
GitHub updates flag. Devices running an older APK need the first updater-enabled
version installed from a file. Test the next update on a phone with TalkBack,
including Later, download cancellation, corrupted files, unknown-source
permission, and preserved documents, settings, recent files and task history.
Android presents the installation confirmation and the option to open Pagewell.
