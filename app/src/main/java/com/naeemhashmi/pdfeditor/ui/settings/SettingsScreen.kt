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

private const val PRIVACY = """Pagewell – Privacy Policy

Last updated: December 2026

Summary: Offline document tools process files on your device. Read aloud uses your selected installed Android speech engine; network voices follow that engine’s connection and privacy settings. Notes are stored in app-private storage. Optional AI OCR sends selected page images and an OCR prompt to the provider you configure. Optional online HTML previews contact the resources in the page. Pagewell has no advertising or analytics.

1. Data we collect
Pagewell has no user accounts, analytics, advertising or own data-collection server. Optional provider transfers are described below. Internet access supports optional AI OCR and online HTML previews. Direct APK builds with updates enabled contact the release server to check for and download app updates.

2. Files you open
When you choose a file, Android gives Pagewell access to that file only. The app copies it into its private storage to process it. Temporary copies are deleted automatically within a day. Files that tools create are saved to Documents/Pagewell on your device, where you control them.

3. Optional permissions
• All files access (optional): lets the Files tab list documents stored anywhere on your phone. It is only used to show and open documents you choose. You can withdraw it in Android settings at any time.
• Notifications (optional): to tell you when a background task finishes.
• Camera: used by the built-in document camera or Google’s on-device document scanner when you choose to scan. Images stay on your device unless you explicitly choose cloud OCR.

4. Text recognition (OCR)
Text recognition uses Google ML Kit's on-device model and Tesseract, both running entirely on your phone. Google Play services and ML Kit follow Google’s own policies. AI OCR is optional: Gemini, OpenRouter or OpenAI receives page images, the OCR prompt and your authentication key. The provider may charge for requests and applies its own retention policy. Provider privacy: policies.google.com/privacy, openrouter.ai/privacy, openai.com/policies/privacy-policy. Keys are encrypted using Android Keystore, excluded from backups and can be removed in Settings. Completed AI text is saved locally. Pause stops further requests; an interrupted request may already be charged. Online HTML resources are disabled until explicitly enabled. Direct APK builds with GitHub updates enabled contact GitHub to check for and download app updates. Offline document tools process your files on your phone.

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
