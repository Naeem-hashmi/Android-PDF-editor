# Installing Pagewell without scary warnings

When the APK is installed straight from a file, Android shows up to three separate warnings:

| Warning | Who shows it | Why |
|---|---|---|
| "For your security, your phone is not allowed to install unknown apps from this source" | Android | Any APK that does not come from an app store. It is asked once for each app that opens APKs (Files, Chrome, WhatsApp…). |
| "Scan app?" / "Install anyway" | Google Play Protect | A scan or reputation check for a sideloaded APK. This alone does not establish that the APK is harmful. Record the exact wording to distinguish a scan request from a harmful-app verdict. |
| Developer verification message | Android/device policy | Requirements depend on region, device and current rollout. Check Google's current developer-verification guidance. |

## What code can fix

Already done in this project:

- No ads or trackers; targetSdk 36. Standard Play builds omit the APK installer permission. Optional cloud OCR and online previews use internet access. GitHub APK builds use internet access to fetch releases and request Android's installer confirmation.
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
   - installation uses the Play distribution and scanning flow; no implementation can guarantee the absence of a security verdict;
   - verification is already satisfied, because Play developer accounts are registered developers.

   Internal testing supports up to 100 testers. Availability depends on account setup, declarations and Google's review.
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

### Set up the release key once

1. In **Settings → Environments**, create `pagewell-release`. Set a trusted
   required reviewer, disable administrator bypass, and add one deployment
   policy for **Tag** `v*`. Restrict creation and changes of release tags to
   trusted maintainers in **Settings → Rules → Rulesets**.
2. For the first direct-APK release, generate a dedicated Pagewell signing
   keystore on a trusted machine and keep an encrypted backup. For an in-place
   update, use the key that signed the existing installation. Use GitHub's
   **environment secrets** in `pagewell-release` to set
   `PAGEWELL_RELEASE_KEYSTORE_BASE64`, `PAGEWELL_RELEASE_STORE_PASSWORD`,
   `PAGEWELL_RELEASE_KEY_ALIAS`, and `PAGEWELL_RELEASE_KEY_PASSWORD`. Keep these
   values out of chat, logs, source control, and repository-level secrets.
3. Set the environment variable `PAGEWELL_SIGNER_SHA256` to the public
   certificate's SHA-256 digest as 64 hex digits without colons. You can get it
   from `keytool -list -v -keystore pagewell-release.jks` for a new key or
   `apksigner verify --print-certs` on an existing signed APK.

### Publish a version

Keep the package ID `com.naeemhashmi.pdfeditor` and increase the version code for
every release. Update `docs/RELEASE_NOTES.md`, then tag the tested commit
`v<versionName>`. GitHub Actions checks the protection settings and compiles
an unsigned, updater-enabled APK in a job that has no release key. After the
reviewer verifies the tagged commit and approves the signing job, Actions signs
that APK using the saved environment secrets. It verifies the signing
certificate, package, tag, and bundled OCR, then publishes the GitHub release
with `pagewell-universal.apk` and `pagewell-update.json` attached. The signing job
approval authorizes publishing that version. Later release jobs reuse the saved
key. Restrict changes to the release workflow and protect the account of the
reviewer.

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
