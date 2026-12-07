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
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.naeemhashmi.pdfeditor.core.storage.OutputStore
import com.naeemhashmi.pdfeditor.core.storage.ThemeMode
import com.naeemhashmi.pdfeditor.core.tasks.TaskManager
import com.naeemhashmi.pdfeditor.ui.AppNavigation
import com.naeemhashmi.pdfeditor.ui.AppViewModel
import com.naeemhashmi.pdfeditor.ui.FileKind
import com.naeemhashmi.pdfeditor.ui.IncomingFiles
import com.naeemhashmi.pdfeditor.ui.theme.PdfEditorTheme
import com.naeemhashmi.pdfeditor.ui.update.ApkUpdateDialog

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
            PdfEditorTheme(darkTheme = dark, dynamicColor = dynamic) {
                AppNavigation(appViewModel)
                if (BuildConfig.GITHUB_APK_UPDATES) ApkUpdateDialog()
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
        if (uris.isEmpty()) {
            if (intent.action == Intent.ACTION_SEND) openSharedText(intent)
            return
        }
        val names = uris.map { displayName(it) }
        val type = intent.type?.takeIf { it != "*/*" } ?: contentResolver.getType(uris.first()) ?: OutputStore.guessMime(names.first())
        uris.zip(names).forEach { (uri, name) -> appViewModel.recentFiles.add(uri, name, contentResolver.getType(uri) ?: OutputStore.guessMime(name), 0) }
        appViewModel.receive(IncomingFiles(uris, FileKind.of(type, names.first()), names))
    }

    private fun openSharedText(intent: Intent) {
        val document = sharedTextDocument(intent) ?: return
        lifecycleScope.launch {
            val file = try {
                withContext(Dispatchers.IO) {
                    appViewModel.fileStore.newTempFile(".${document.extension}")
                        .apply { writeText(document.content) }
                }
            } catch (_: java.io.IOException) {
                android.widget.Toast.makeText(this@MainActivity, "Couldn't open the shared text.", android.widget.Toast.LENGTH_LONG).show()
                return@launch
            }
            val name = "Shared text.${document.extension}"
            val uri = Uri.fromFile(file)
            appViewModel.receive(IncomingFiles(listOf(uri), FileKind.of(document.mime, name), listOf(name)))
        }
    }

    private fun displayName(uri: Uri): String = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment ?: "Document"
}

internal data class SharedTextDocument(val content: String, val extension: String, val mime: String)

internal fun sharedTextDocument(intent: Intent): SharedTextDocument? {
    val mime = intent.type?.substringBefore(';')?.trim()?.lowercase()
    if (mime == "text/html") {
        intent.getStringExtra(Intent.EXTRA_HTML_TEXT)?.takeIf { it.isNotBlank() }?.let {
            return SharedTextDocument(it, "html", "text/html")
        }
    }
    val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.takeIf { it.isNotBlank() } ?: return null
    return when (mime) {
        "text/markdown" -> SharedTextDocument(text, "md", "text/markdown")
        "application/json" -> SharedTextDocument(text, "json", "application/json")
        "text/css" -> SharedTextDocument(text, "css", "text/css")
        "text/javascript", "application/javascript" -> SharedTextDocument(text, "js", "text/javascript")
        "text/plain", "text/html" -> SharedTextDocument(text, "txt", "text/plain")
        else -> null
    }
}
