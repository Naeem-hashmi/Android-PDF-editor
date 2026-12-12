package com.naeemhashmi.pdfeditor.ui.update

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import com.naeemhashmi.pdfeditor.core.update.compactAmount
import com.naeemhashmi.pdfeditor.core.update.compactEta
import com.naeemhashmi.pdfeditor.core.update.accessibleSummary
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.naeemhashmi.pdfeditor.BuildConfig
import com.naeemhashmi.pdfeditor.core.update.DownloadProgress
import com.naeemhashmi.pdfeditor.core.update.updateMegabytes
import com.naeemhashmi.pdfeditor.core.update.ApkRelease
import com.naeemhashmi.pdfeditor.core.update.checkForApkUpdate
import com.naeemhashmi.pdfeditor.core.update.downloadVerifiedApk
import com.naeemhashmi.pdfeditor.core.update.cleanApkUpdateCache
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun ApkUpdateDialog(checkRequest: Int = 0, onCheckResult: (String) -> Unit = {}) {
    if (!BuildConfig.GITHUB_APK_UPDATES) {
        LaunchedEffect(checkRequest) {
            if (checkRequest > 0) onCheckResult("Update checks are available in the signed GitHub release.")
        }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var release by remember { mutableStateOf<ApkRelease?>(null) }
    var apk by remember { mutableStateOf<File?>(null) }
    val workManager = remember { androidx.work.WorkManager.getInstance(context) }
    val work by workManager.getWorkInfosForUniqueWorkFlow(com.naeemhashmi.pdfeditor.core.update.DOWNLOAD_WORK).collectAsStateWithLifecycle(emptyList())
    val activeWork = work.firstOrNull { !it.state.isFinished }

    val progressState = remember { MutableStateFlow<DownloadProgress?>(null) }
    val downloadProgress by progressState.collectAsStateWithLifecycle()
    val downloading = activeWork != null
    var error by remember { mutableStateOf<String?>(null) }

    var dismissedVersion by rememberSaveable { mutableStateOf(0L) }

    fun launchInstaller(file: File) {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
            // Keep the verified file and Install button available if Android's dialog is cancelled.
        } catch (_: ActivityNotFoundException) {
            error = "Android could not open the package installer."
        } catch (_: SecurityException) {
            error = "Android blocked the installer. Check your device's installation settings."
        }
    }

    val allowInstall = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (context.packageManager.canRequestPackageInstalls()) apk?.let(::launchInstaller)
    }

    fun openInstaller(file: File) {
        if (context.packageManager.canRequestPackageInstalls()) {
            launchInstaller(file)
        } else {
            try {
                allowInstall.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            } catch (_: ActivityNotFoundException) {
                error = "Android could not open the installation settings."
            }
        }
    }

    var resumes by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { resumes++ }
    LaunchedEffect(checkRequest, resumes) {
        if (!BuildConfig.GITHUB_APK_UPDATES) {
            if (checkRequest > 0) onCheckResult("Update checks are available in the signed GitHub release.")
            return@LaunchedEffect
        }
        try {
            if (checkRequest > 0) dismissedVersion = 0L
            cleanApkUpdateCache(context, BuildConfig.VERSION_CODE.toLong())
            release = checkForApkUpdate(BuildConfig.VERSION_CODE.toLong())
            if (checkRequest > 0) onCheckResult(
                if (!BuildConfig.GITHUB_APK_UPDATES) "Update checks are available in the signed GitHub release."
                else if (release == null) "You're using the latest available version."
                else "A new version is available.",
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (checkRequest > 0) onCheckResult("Couldn't check for updates. Check your connection and try again.")
        }
    }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val handoff = remember { com.naeemhashmi.pdfeditor.core.update.InstallHandoff(context) }
    LaunchedEffect(work, release,resumes) {
        val current = activeWork ?: work.firstOrNull { "pagewell-update-${release?.versionCode}" in it.tags } ?: return@LaunchedEffect
        val data = current.progress
        if (!current.state.isFinished && data.getLong("bytes",-1) >= 0) progressState.value = DownloadProgress(
            data.getLong("bytes",0),data.getLong("total",-1).takeIf { it > 0 },data.getLong("elapsed",0))
        if (current.state == androidx.work.WorkInfo.State.SUCCEEDED && current.outputData.getLong("version",0) == release?.versionCode) {
            val path = current.outputData.getString("path")
            apk = path?.let(::File)?.takeIf { it.isFile }
            val verified = apk
            if (verified != null && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                try { if (handoff.claim(current.id.toString())) openInstaller(verified) }
                catch (_: Exception) { error = "The update is ready. Tap Install update to open Android’s installer." }
            }
        }
        if (current.state == androidx.work.WorkInfo.State.FAILED) error = current.outputData.getString("error") ?: "Update download failed. Try again."
    }
    val available = release?.takeUnless { it.versionCode == dismissedVersion } ?: return

    AlertDialog(
        onDismissRequest = { if (!downloading) dismissedVersion = available.versionCode },
        title = { Text("Update Pagewell to ${available.versionName}") },
        text = {
            val message = error ?: when {
                downloading -> "Downloading update…"
                apk != null -> "Update verified. Continue to Android’s installer."
                else -> "Hello! A new version of Pagewell is ready. Download it now and confirm the installation when Android asks."
            }
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                if (!downloading) Text(available.sizeBytes?.let { "Download size: ${updateMegabytes(it)}" } ?: "Download size unavailable. Progress will show downloaded MB.")
                if (downloading) {
                    val progress = downloadProgress
                    val current = progress?.percent
                    if (current == null) LinearProgressIndicator()
                    else {
                        LinearProgressIndicator(progress = { current / 100f })
                    }
                    progress?.let {
                        Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = it.accessibleSummary() },horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(it.compactAmount(),Modifier.weight(1f))
                            Text(it.compactEta())
                        }
                    }
                } else if (available.notes.isNotBlank()) {
                    Text("What's new", Modifier.semantics { heading() })
                    ReleaseNotesList(available.notes)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !downloading,
                onClick = {
                    error = null
                    val ready = apk
                    if (ready != null) {
                        openInstaller(ready)
                    } else {
                        try { com.naeemhashmi.pdfeditor.core.update.queueApkDownload(context,available) }
                        catch (_: Exception) { error = "Couldn't start the download. Try again." }
                    }
                },
            ) { Text(if (apk == null) "Download update" else "Install update") }
        },
        dismissButton = {
            TextButton(onClick = {
                if (downloading) activeWork?.let { workManager.cancelWorkById(it.id) } else dismissedVersion = available.versionCode
            }) { Text(if (downloading) "Cancel download" else "Later") }
        },
    )
}
