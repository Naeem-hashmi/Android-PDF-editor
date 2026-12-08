package com.naeemhashmi.pdfeditor.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.naeemhashmi.pdfeditor.ui.update.ApkUpdateDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import com.naeemhashmi.pdfeditor.BuildConfig
import com.naeemhashmi.pdfeditor.core.storage.ReadingMode
import com.naeemhashmi.pdfeditor.core.ocr.OcrLanguage
import com.naeemhashmi.pdfeditor.core.storage.DeviceFiles
import com.naeemhashmi.pdfeditor.core.storage.ThemeMode
import com.naeemhashmi.pdfeditor.ui.AppViewModel
import com.naeemhashmi.pdfeditor.ui.files.requestAllFilesAccess
import com.naeemhashmi.pdfeditor.ui.components.ChoiceChips
import com.naeemhashmi.pdfeditor.ui.components.SectionTitle
import com.naeemhashmi.pdfeditor.ui.components.ToolScaffold
import com.naeemhashmi.pdfeditor.ui.tools.LabeledSwitch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(app: AppViewModel, onPrivacy: () -> Unit, onLicenses: () -> Unit) {
    var section by rememberSaveable { mutableStateOf<String?>(null) }
    var updateRequest by remember { mutableIntStateOf(0) }
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var showNotes by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    LaunchedEffect(section) { scroll.scrollTo(0) }
    BackHandler(enabled = section != null) { section = null }
    if (updateRequest > 0) ApkUpdateDialog(checkRequest = updateRequest, onCheckResult = { updateStatus = it })
    if (showNotes) com.naeemhashmi.pdfeditor.ui.common.ActionDialog("What's new in ${BuildConfig.VERSION_NAME}", onClose = { showNotes = false }) {
        Text(BuildConfig.WHATS_NEW)
    }
    val context = LocalContext.current
    val pageSounds by app.settings.pageSounds.collectAsStateWithLifecycle()
    val readingMode by app.settings.readingMode.collectAsStateWithLifecycle()
    val theme by app.settings.theme.collectAsStateWithLifecycle()
    val dynamic by app.settings.dynamicColor.collectAsStateWithLifecycle()
    val language by app.settings.ocrLanguage.collectAsStateWithLifecycle()
    val accurate by app.settings.accurateOcr.collectAsStateWithLifecycle()
    val googleScanner by app.settings.googleScanner.collectAsStateWithLifecycle()
    val autoCapture by app.settings.autoCapture.collectAsStateWithLifecycle()
    val tasks by app.taskList.collectAsStateWithLifecycle()
    var refresh by remember { mutableIntStateOf(0) }
    var storageAllowed by remember { mutableStateOf(DeviceFiles.hasAllFilesAccess) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refresh++
        storageAllowed = DeviceFiles.hasAllFilesAccess
    }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val notificationsAllowed = remember(refresh) {
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(section) { scroll.scrollTo(0) }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(section ?: "Settings", Modifier.semantics { heading() }) },
            navigationIcon = {
                if (section != null) IconButton(onClick = { section = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to settings") }
            },
        )
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(scroll).padding(horizontal = 16.dp)) {
            if (section == null) {
                listOf(
                    "General" to "Theme and appearance",
                    "Documents" to "Reading, viewing and page navigation",
                    "Text recognition (OCR)" to "Languages and recognition quality",
                    "Scanning" to "Camera and automatic capture",
                    "Storage" to "File access, saved files and task history",
                    "Notifications" to "Background task alerts",
                    "Updates and about" to "Check for updates, release notes and app information",
                ).forEach { (name, description) ->
                    ListItem(
                        headlineContent = { Text(name) },
                        supportingContent = { Text(description) },
                        modifier = Modifier.clickable(role = Role.Button) { section = name },
                    )
                }
            }
            if (section == "General") {
                SectionTitle("Appearance")
                ChoiceChips("Theme", ThemeMode.entries, theme, app.settings::setTheme) {
                    when (it) { ThemeMode.SYSTEM -> "Follow phone"; ThemeMode.LIGHT -> "Light"; ThemeMode.DARK -> "Dark" }
                }
                if (Build.VERSION.SDK_INT >= 31) LabeledSwitch("Use wallpaper colors", dynamic, app.settings::setDynamicColor, "Material You colors from your wallpaper")

            }
            if (section == "Documents") {
                LabeledSwitch("Page change sound", pageSounds, app.settings::setPageSounds, "Soft feedback when changing pages or slides")
                ChoiceChips("Default reading mode", ReadingMode.entries, readingMode, app.settings::setReadingMode) { it.label }
                Text(
                    "Read one heading or paragraph at a time, or focus the whole page to hear it together. You can change the mode while reading.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 8.dp),
                )

            }
            if (section == "Scanning") {
                LabeledSwitch(
                    "Auto capture", autoCapture, app.settings::setAutoCapture,
                    "Takes the photo by itself once the page is steady. Off: you press the shutter.",
                )
                LabeledSwitch(
                    "Use Google's scanner", googleScanner, app.settings::setGoogleScanner,
                    "Google's camera screen instead of Pagewell's. It always starts with auto capture on.",
                )

            }
            if (section == "Text recognition (OCR)") {
                ChoiceChips("Default document language", OcrLanguage.entries, language, app.settings::setOcrLanguage) { it.label }
                LabeledSwitch(
                    "Accurate mode", accurate, app.settings::setAccurateOcr,
                    "Reads Urdu pages at higher resolution (400 DPI). Slower, but recognises Nastaliq dots and joins better.",
                )

            }
            if (section == "Storage") {
                ListItem(
                    headlineContent = { Text("Saved files") },
                    supportingContent = { Text("Internal storage › ${app.outputStore.rootRelativePath.trimEnd('/')} (one folder per tool). Files stay if you uninstall the app.") },
                )
                if (DeviceFiles.canRequestAllFilesAccess) ListItem(
                    headlineContent = { Text("All files access") },
                    supportingContent = { Text(if (storageAllowed) "Allowed: browse indexed documents on your phone. Browse a folder also shows files outside the media index." else "Not allowed: the Files tab shows this app's files and files you open.") },
                    trailingContent = {
                        TextButton(onClick = { requestAllFilesAccess(context) }) {
                            Text(if (storageAllowed) "Change" else "Allow")
                        }
                    },
                )
                val finished = tasks.count { !it.status.isActive }
                ListItem(
                    headlineContent = { Text("Task history") },
                    supportingContent = { Text("$finished finished tasks. Clearing the list keeps the saved files.") },
                    trailingContent = {
                        TextButton(enabled = finished > 0, onClick = { tasks.filter { !it.status.isActive }.forEach { app.tasks.delete(it.id) } }) { Text("Clear") }
                    },
                )

            }
            if (section == "Notifications") {
                ListItem(
                    headlineContent = { Text("Task notifications") },
                    supportingContent = { Text(if (notificationsAllowed) "On: you are told when a background task finishes." else "Off: tasks still run, but you won't be told when they finish.") },
                    trailingContent = {
                        if (!notificationsAllowed && Build.VERSION.SDK_INT >= 33) TextButton(onClick = { notifications.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Turn on") }
                    },
                )

            }
            if (section == "Updates and about") {
                SectionTitle("Updates")
                TextButton(onClick = { updateRequest++; updateStatus = "Checking for updates…" }) { Text("Check for updates") }
                updateStatus?.let { Text(it, Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }) }
                TextButton(onClick = { showNotes = true }) { Text("What's new") }
                SectionTitle("About")
                ListItem(headlineContent = { Text("Privacy policy") }, supportingContent = { Text("No data collection. Everything stays on your phone.") }, trailingContent = { TextButton(onClick = onPrivacy) { Text("Read") } })
                ListItem(headlineContent = { Text("Open-source licenses") }, trailingContent = { TextButton(onClick = onLicenses) { Text("View") } })
                ListItem(headlineContent = { Text("Version") }, supportingContent = { Text(BuildConfig.VERSION_NAME) })
                HorizontalDivider()
                Text(
                    if (BuildConfig.GITHUB_APK_UPDATES) {
                        "Document tools run offline. This build checks GitHub for app updates."
                    } else {
                        "Pagewell works fully offline. It has no internet permission, so documents can never be uploaded."
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                )
            }
        }
    }
}

private const val PRIVACY = """Pagewell – Privacy Policy

Last updated: October 2026

Summary: Pagewell does not collect, store on any server, share or sell any personal data. All processing of your documents happens on your device.

1. Data we collect
None. Pagewell has no user accounts, no analytics, no advertising and no crash reporting service. Standard builds omit internet permission. Direct APK builds with updates enabled contact the release server to check for and download app updates.

2. Files you open
When you choose a file, Android gives Pagewell access to that file only. The app copies it into its private storage to process it. Temporary copies are deleted automatically within a day. Files that tools create are saved to Documents/Pagewell on your device, where you control them.

3. Optional permissions
• All files access (optional): lets the Files tab list documents stored anywhere on your phone. It is only used to show and open documents you choose. You can withdraw it in Android settings at any time.
• Notifications (optional): to tell you when a background task finishes.
• Camera: used only by Google's on-device document scanner (part of Google Play services) when you choose to scan. Images stay on your device.

4. Text recognition (OCR)
Text recognition uses Google ML Kit's on-device model and Tesseract, both running entirely on your phone. Google Play services' document scanner and ML Kit may collect anonymous usage statistics under Google's own policies; standard builds omit internet permission. Direct APK builds with GitHub updates enabled contact GitHub to check for and download app updates. Document tools process your files on your phone.

5. Passwords
Passwords you enter to protect or unlock PDFs are kept in memory only while the task runs and are never written to storage.

6. Backups
Pagewell excludes its private data from Android cloud backup and device transfer.

7. Children
Pagewell does not knowingly collect any information from anyone, including children.

8. Contact
Questions about this policy: contact the developer through the app's store listing."""

@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    ToolScaffold(title = "Privacy policy", onBack = onBack) { padding ->
        Text(PRIVACY.trimIndent(), Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), style = MaterialTheme.typography.bodyLarge)
    }
}

private val LICENSES = listOf(
    "PdfBox-Android" to "Apache License 2.0 – PDF reading and writing",
    "Tesseract OCR / Tesseract4Android" to "Apache License 2.0 – Urdu text recognition",
    "Tesseract language data (urd, eng)" to "Apache License 2.0",
    "Google ML Kit Text Recognition & Document Scanner" to "Google APIs Terms of Service – on-device OCR and scanning",
    "Noto Sans, Noto Naskh Arabic fonts" to "SIL Open Font License 1.1 – invisible OCR text layer",
    "Jetpack Compose, AndroidX, WorkManager" to "Apache License 2.0",
    "sh.calvin.reorderable" to "Apache License 2.0 – drag and drop lists",
    "Kotlin, kotlinx.coroutines, kotlinx.serialization" to "Apache License 2.0",
)

@Composable
fun LicensesScreen(onBack: () -> Unit) {
    ToolScaffold(title = "Open-source licenses", onBack = onBack) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            LICENSES.forEach { (name, license) -> ListItem(headlineContent = { Text(name) }, supportingContent = { Text(license) }) }
        }
    }
}
