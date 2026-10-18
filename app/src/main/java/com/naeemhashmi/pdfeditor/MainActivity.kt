package com.naeemhashmi.pdfeditor

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naeemhashmi.pdfeditor.core.storage.OutputStore
import com.naeemhashmi.pdfeditor.core.storage.ThemeMode
import com.naeemhashmi.pdfeditor.core.tasks.TaskManager
import com.naeemhashmi.pdfeditor.ui.AppNavigation
import com.naeemhashmi.pdfeditor.ui.AppViewModel
import com.naeemhashmi.pdfeditor.ui.FileKind
import com.naeemhashmi.pdfeditor.ui.IncomingFiles
import com.naeemhashmi.pdfeditor.ui.WelcomeScreen
import com.naeemhashmi.pdfeditor.ui.theme.PdfEditorTheme

class MainActivity : ComponentActivity() {

    private val appViewModel: AppViewModel by viewModels()
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)
        askForNotificationsOnce()
        setContent {
            val theme by appViewModel.settings.theme.collectAsStateWithLifecycle()
            val dynamic by appViewModel.settings.dynamicColor.collectAsStateWithLifecycle()
            val dark = when (theme) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
            val welcomeSeen by appViewModel.settings.welcomeSeen.collectAsStateWithLifecycle()
            PdfEditorTheme(darkTheme = dark, dynamicColor = dynamic) {
                if (welcomeSeen) AppNavigation(appViewModel) else WelcomeScreen { appViewModel.settings.setWelcomeSeen(true) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Background tasks report completion through notifications; ask once (Android 13+). */
    private fun askForNotificationsOnce() {
        if (Build.VERSION.SDK_INT < 33) return
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        if (prefs.getBoolean("asked_notifications", false)) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        prefs.edit { putBoolean("asked_notifications", true) }
    }

    /** Notification taps open a task; "Open with" / "Share" offer the file to a tool or the reader. */
    private fun handleIntent(intent: Intent?) {
        intent ?: return
        intent.getStringExtra(TaskManager.EXTRA_OPEN_TASK)?.let { appViewModel.requestOpenTask(it); return }
        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> emptyList()
        }
        if (uris.isEmpty()) return
        val names = uris.map { displayName(it) }
        val type = intent.type?.takeIf { it != "*/*" } ?: contentResolver.getType(uris.first()) ?: OutputStore.guessMime(names.first())
        uris.zip(names).forEach { (uri, name) -> appViewModel.recentFiles.add(uri, name, contentResolver.getType(uri) ?: OutputStore.guessMime(name), 0) }
        appViewModel.receive(IncomingFiles(uris, FileKind.of(type, names.first()), names))
    }

    private fun displayName(uri: Uri): String = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment ?: "Document"
}
