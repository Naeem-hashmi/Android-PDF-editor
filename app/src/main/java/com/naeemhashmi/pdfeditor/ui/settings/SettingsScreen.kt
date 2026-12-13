package com.naeemhashmi.pdfeditor.ui.settings

import kotlinx.coroutines.launch

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import com.naeemhashmi.pdfeditor.ui.common.MenuIconButton as IconButton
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
import com.naeemhashmi.pdfeditor.ui.common.MenuTextButton as TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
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
internal fun SettingsScreen(app: AppViewModel, onPrivacy: () -> Unit, onLicenses: () -> Unit, aiClient: com.naeemhashmi.pdfeditor.core.ai.AiOcrClient? = null,initialSection: String? = null,onBack: () -> Unit = {}) {
    var sections by rememberSaveable { mutableStateOf(when(initialSection) { "AI model setup" -> listOf("Text recognition (OCR)","AI OCR","AI model setup"); "AI OCR" -> listOf("Text recognition (OCR)","AI OCR");null -> emptyList();else -> listOf(initialSection) }) }
    val section = sections.lastOrNull()
    val settingsScope = androidx.compose.runtime.rememberCoroutineScope()
    var childTitle by remember { mutableStateOf<String?>(null) }
    var childRefresh by remember { mutableStateOf<(() -> Unit)?>(null) }
    var childBack by remember { mutableStateOf<(() -> Boolean)?>(null) }
    fun openSection(value: String) { childTitle = null;childRefresh = null;childBack = null; sections = sections + value }
    fun backSection() { if (childBack?.invoke() != true) { childBack = null; sections = sections.dropLast(1) } }
    var updateRequest by remember { mutableIntStateOf(0) }
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var showNotes by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    LaunchedEffect(section,childBack) { scroll.scrollTo(0) }
    BackHandler(enabled = section != null) { backSection() }
    if (updateRequest > 0) ApkUpdateDialog(checkRequest = updateRequest, onCheckResult = { updateStatus = it })
    if (showNotes) com.naeemhashmi.pdfeditor.ui.common.ActionDialog("What's new in ${BuildConfig.VERSION_NAME}", onClose = { showNotes = false }) {
        com.naeemhashmi.pdfeditor.ui.update.ReleaseNotesList(BuildConfig.WHATS_NEW)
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



    Scaffold(topBar = {
        TopAppBar(
            title = { Text(childTitle ?: section ?: "Settings", Modifier.semantics { heading() }) },
            actions = { childRefresh?.let { refresh -> IconButton(onClick = refresh) { Icon(androidx.compose.material.icons.Icons.Outlined.Refresh,"Refresh models") } } },
            navigationIcon = {
                if (section == null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack,"Back") }
                if (section != null) IconButton(onClick = { backSection() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, if (childBack != null) "Back to model setup" else "Back to ${sections.dropLast(1).lastOrNull() ?: "settings"}") }
            },
        )
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(scroll).padding(horizontal = 16.dp)) {
            if (section == null) {
                listOf(
                    "General" to "Theme and appearance",
                    "Documents" to "Reading, viewing and page navigation",
                    "Read aloud" to "Speech engine, language, speed and autoplay",
                    "Text recognition (OCR)" to "Default engine, AI models and recognition quality",
                    "Scanning" to "Camera and automatic capture",
                    "Storage" to "File access, saved files and task history",
                    "Notifications" to "Background task alerts",
                    "Updates and about" to "Check for updates, release notes and app information",
                ).forEach { (name, description) ->
                    com.naeemhashmi.pdfeditor.ui.components.SettingActionRow(name,description) { openSection(name) }
                }
            }
            if (section == "General") {
                SectionTitle("Appearance")
                com.naeemhashmi.pdfeditor.ui.components.SettingSelect("Theme",theme,ThemeMode.entries,app.settings::setTheme) {
                    when (it) { ThemeMode.SYSTEM -> "Follow phone"; ThemeMode.LIGHT -> "Light"; ThemeMode.DARK -> "Dark" }
                }
                if (Build.VERSION.SDK_INT >= 31) LabeledSwitch("Use wallpaper colors", dynamic, app.settings::setDynamicColor, "Material You colors from your wallpaper")

            }
            if (section == "Documents") {
                val opening by app.settings.openingMode.collectAsStateWithLifecycle()
                val editingUnit by app.settings.editingUnit.collectAsStateWithLifecycle()
                com.naeemhashmi.pdfeditor.ui.components.SettingSelect("Open document text in",opening,com.naeemhashmi.pdfeditor.core.storage.DocumentOpeningMode.entries,app.settings::setOpeningMode) { it.label }
                com.naeemhashmi.pdfeditor.ui.components.SettingSelect("Default editing mode",editingUnit,listOf<com.naeemhashmi.pdfeditor.core.text.CopyUnit?>(null) + com.naeemhashmi.pdfeditor.core.text.CopyUnit.entries,app.settings::setEditingUnit) { it?.label ?: "Normal" }

                LabeledSwitch("Page change sound", pageSounds, app.settings::setPageSounds, "Soft feedback when changing pages or slides")
                com.naeemhashmi.pdfeditor.ui.components.SettingSelect("Default reading mode",readingMode,ReadingMode.entries,app.settings::setReadingMode) { it.label }
                val pdfSingle by app.settings.pdfSinglePage.collectAsStateWithLifecycle()
                val pdfInverted by app.settings.pdfInverted.collectAsStateWithLifecycle()
                LabeledSwitch("One PDF page at a time",pdfSingle,app.settings::setPdfSinglePage,"Off: continuous scrolling")
                LabeledSwitch("Invert PDF colors",pdfInverted,app.settings::setPdfInverted,"Black pages and light text, including scans")

            }
            if (section == "AI OCR") AiOcrOverview({ openSection("AI model setup") },{ openSection("OCR diagnostics") })
            if (section == "AI model setup") AiOcrSettings(client = aiClient ?: remember { com.naeemhashmi.pdfeditor.core.ai.AiOcrClient() },onChildBackChanged = { childBack = it },onChildPageChanged = { title,refresh -> childTitle = title;childRefresh = refresh })
            if (section == "OCR diagnostics") OcrDiagnosticsSettings()
            if (section == "Scanning") {
                LabeledSwitch(
                    "Auto capture", autoCapture, app.settings::setAutoCapture,
                    "Capture automatically when the page is steady",
                )
                LabeledSwitch(
                    "Use Google's scanner", googleScanner, app.settings::setGoogleScanner,
                    "Alternative scanner with automatic capture",
                )

            }
            if (section == "Text recognition (OCR)") {
                val preferences = remember { com.naeemhashmi.pdfeditor.core.ai.AiPreferences(context) }
                var aiConfig by remember { mutableStateOf(preferences.activeConfig()) }
                com.naeemhashmi.pdfeditor.ui.components.SettingSelect("Recognition engine",if (aiConfig == null) "Offline OCR" else "AI OCR",listOf("Offline OCR","AI OCR"),{ choice ->
                    if (choice == "Offline OCR") { preferences.disable(); aiConfig = null } else { val saved = preferences.savedConfig();if (saved != null) { settingsScope.launch { val usable = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.naeemhashmi.pdfeditor.core.ai.RecognitionModels.usable(context,saved) };if (usable) { preferences.save(saved,true);aiConfig = saved } else openSection("AI model setup") } } else openSection("AI model setup") }
                }) { it }
                com.naeemhashmi.pdfeditor.ui.components.SettingActionRow("AI provider and model",aiConfig?.let { "${it.provider.label} · ${it.model}" } ?: "Optional cloud recognition") { openSection("AI OCR") }
                com.naeemhashmi.pdfeditor.ui.components.SettingActionRow("Offline OCR (Tesseract)","Language and recognition quality") { openSection("Offline OCR") }
            }
            if (section == "Read aloud") { com.naeemhashmi.pdfeditor.ui.speech.SpeechSettingsContent(com.naeemhashmi.pdfeditor.ui.speech.rememberSpeechController("settings")) }
            if (section == "Offline OCR") {
                com.naeemhashmi.pdfeditor.ui.components.SettingSelect("Default document language",language,OcrLanguage.entries,app.settings::setOcrLanguage) { it.label }
                LabeledSwitch("Accurate mode",accurate,app.settings::setAccurateOcr,"Higher resolution for small text and Urdu")
            }
            if (section == "Storage") {
                ListItem(
                    headlineContent = { Text("Saved files") },
                    supportingContent = { Text("Internal storage › ${app.outputStore.rootRelativePath.trimEnd('/')}") },
                )
                if (DeviceFiles.canRequestAllFilesAccess) ListItem(
                    headlineContent = { Text("All files access") },
                    supportingContent = { Text(if (storageAllowed) "Allowed — browse device documents and folders" else "Not allowed — use the system file picker") },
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
                if (BuildConfig.GITHUB_APK_UPDATES) {
                    var alerts by remember { mutableStateOf(com.naeemhashmi.pdfeditor.core.update.updateAlertsEnabled(context)) }
                    LabeledSwitch("Update notifications", alerts, { value ->
                        try {
                            com.naeemhashmi.pdfeditor.core.update.scheduleUpdateAlerts(context,value)
                            alerts = value
                            if (value && !notificationsAllowed) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } catch (_: Exception) { updateStatus = "Couldn't save update notification settings. Try again." }
                    })
                    Text("Checks about twice a day when Android permits background work. Open Pagewell for an immediate check.", style = MaterialTheme.typography.bodySmall)
                }
                com.naeemhashmi.pdfeditor.ui.components.SettingActionRow("Check for updates") { updateRequest++; updateStatus = "Checking for updates…" }
                updateStatus?.let { Text(it, Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }) }
                com.naeemhashmi.pdfeditor.ui.components.SettingActionRow("What's new",recordOrigin = true) { showNotes = true }
                SectionTitle("About")
                ListItem(headlineContent = { Text("Privacy policy") }, supportingContent = { Text("Offline tools, optional cloud OCR and update connections.") }, trailingContent = { TextButton(onClick = onPrivacy) { Text("Read") } })
                ListItem(headlineContent = { Text("Open-source licenses") }, trailingContent = { TextButton(onClick = onLicenses) { Text("View") } })
                ListItem(headlineContent = { Text("Version") }, supportingContent = { Text(BuildConfig.VERSION_NAME) })
                HorizontalDivider()
                Text(
                    if (BuildConfig.GITHUB_APK_UPDATES) {
                        "Offline tools stay on your device. Optional AI OCR sends selected page images to your chosen provider. This build also checks GitHub for updates."
                    } else {
                        "Offline tools stay on your device. Optional AI OCR sends selected page images to your chosen provider only after you configure and enable it."
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                )
            }
        }
    }
}

private const val PRIVACY = """Pagewell — Privacy Policy
Effective date: 12 December 2026. Pagewell is developed by Naeem Hashmi. Contact: naeemuldeen99@gmail.com.

What Pagewell does
Pagewell provides PDF and document tools, offline text recognition, optional cloud OCR, document notes and read-aloud/audio export. It is intended for users aged 13 and over. Pagewell has no user account system, advertising network or developer-operated document-processing server.

Documents and local storage
Offline document tools and Tesseract OCR process document content on your device. Pagewell stores working copies, recognition results, corrections, notes, recent-file information and preferences locally. When you read online, Pagewell stores opened Library pages, your place and any edits on this device. Save offline downloads the whole book. Task inputs/results remain available for recovery until you delete their task data or clear app storage. Temporary working/cache files may be cleaned automatically. Exported files are saved to the destination you choose and may remain after uninstalling the app.

Google ML Kit and Play services
Pagewell includes Google ML Kit text recognition and an optional Google document scanner. Recognition/scanning of document content runs on the device. Google Play services may download scanner components or models. Google documents collection of device/app information, installation or device identifiers depending on the feature, performance, API configuration, input/output sizes, feature events and error codes for diagnostics and usage analytics. This technical SDK collection is distinct from Pagewell operating its own analytics service. Google states that ML Kit telemetry is encrypted in transit using HTTPS. See https://developers.google.com/ml-kit/android-data-disclosure and https://policies.google.com/privacy.

Optional AI text recognition
If you configure and use AI OCR, selected document page images, the OCR prompt and authentication credentials are sent to the provider you choose: Google Gemini, OpenRouter or OpenAI. The provider returns recognized text; validated text and progress are stored locally. Requests use official HTTPS endpoints. Your provider account may be charged. Provider processing, retention, model routing and deletion rules apply; Pagewell does not promise that provider processing is ephemeral. OpenRouter may route requests to an underlying model provider. Pausing prevents further requests, but a request already sent may complete or be charged. Review sensitive documents before choosing cloud recognition.

Provider privacy and keys
Provider policies: https://policies.google.com/privacy ; https://openrouter.ai/privacy ; https://openai.com/policies/privacy-policy/ . API keys are encrypted with Android Keystore and kept in backup-excluded app-private storage. They are sent to the selected provider for authentication. Remove keys in Settings → Text recognition (OCR) → AI OCR. Removing a key locally does not delete information already held by that provider; use its account controls or support.

Read aloud and audio export
Read aloud and WAV export pass selected document text to the Android speech engine chosen on your device. On-device voices process locally. Network voices may send text and network metadata to their engine provider under its policies. Pagewell cannot set the retention rules of every installed speech engine. Playback is tied to the reading screen. Audio export uses temporary private files and the destination you select; controlled cancellation removes export intermediates.

HTML previews and links
Local code previews block network resources by default. If you enable online resources, the page may contact third-party hosts and those hosts may receive request data, including network identifiers and information requested by that page. Links you explicitly open in another browser follow that browser and website’s policies. Pagewell does not control third-party pages.

Permissions
Camera is used when scanning. Notifications show task progress/results and optional update alerts. Optional All files access lets the Files screen discover and manage supported documents across shared storage; it can be revoked in Android settings. Individual files/folders can also be selected with Android’s picker. Pagewell does not request microphone, contacts or location access for these features.

Updates and distribution
Direct GitHub APK builds contact GitHub to check for and download releases and may open Android’s installer after a verified download. Android controls installation confirmation. The Google Play distribution is built without Pagewell’s direct-APK updater/installer permission and uses Play for updates. GitHub and Google apply their own service privacy policies.

Diagnostics, sharing and support
Optional local OCR diagnostics can record request stages, status, timing and errors. API keys and request images are omitted. Provider response text has a separate opt-in because it can contain document content. Logs are bounded and backup-excluded. Nothing is automatically uploaded to a Pagewell support server. If you copy/share logs, documents, notes or audio, only send information you intend the recipient to receive. Email support receives the address and contents you choose to send; do not send API keys, signing keys or document passwords.

Retention, deletion and backup
Delete notes from Notes; remove saved exports through Files or your chosen file manager; delete task data to remove its private inputs/results/corrections. Recent-file entries and cache/preferences can be cleared through applicable app or Android settings. Clearing app storage or uninstalling removes app-private data. Pagewell excludes its private data from Android cloud backup/device transfer. This does not remove separately exported files, files backed up by another app, emails you sent or provider-held data. Contact naeemuldeen99@gmail.com for support-data deletion requests; third-party data requests must also be directed to the relevant provider. No Pagewell account exists to delete.

Security and passwords
Pagewell uses Android sandboxing, Keystore protection for provider keys and HTTPS for its fixed AI endpoints. PDF protect/unlock passwords are held in memory for their task rather than intentionally saved as credentials. No system is guaranteed risk-free. Protect your device and provider accounts; encryption and transport rules of a separately chosen speech engine or website are governed by that service.

Young users
Pagewell is intended for ages 13 and over and is not directed to children under 13. Where required, minors should obtain a parent or guardian’s permission, particularly before sending documents to an online provider. Pagewell does not ask for a date of birth. If you believe a child has provided personal information through support, contact naeemuldeen99@gmail.com.

Changes and contact
This policy may change when features or service practices change. The effective date identifies the current version. Developer: Naeem Hashmi. Support and privacy contact: naeemuldeen99@gmail.com."""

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
