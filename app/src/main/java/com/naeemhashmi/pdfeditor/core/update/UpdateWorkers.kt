package com.naeemhashmi.pdfeditor.core.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.*
import com.naeemhashmi.pdfeditor.BuildConfig
import com.naeemhashmi.pdfeditor.MainActivity
import com.naeemhashmi.pdfeditor.R
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit

internal const val DOWNLOAD_WORK = "pagewell-apk-download"
internal const val RELEASE_CHECK_WORK = "pagewell-release-check"
internal const val UPDATE_CHANNEL = "pagewell_updates"
internal const val UPDATE_NOTIFICATION = 70131

internal fun updateNotification(context: Context, title: String, text: String): NotificationCompat.Builder {
    context.getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(UPDATE_CHANNEL, "App updates", NotificationManager.IMPORTANCE_LOW))
    val open = PendingIntent.getActivity(context, UPDATE_NOTIFICATION, Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    return NotificationCompat.Builder(context, UPDATE_CHANNEL).setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(title).setContentText(text).setContentIntent(open).setOnlyAlertOnce(true)
}

internal fun notifyUpdate(context: Context, title: String, text: String) {
    if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED)
        NotificationManagerCompat.from(context).notify(UPDATE_NOTIFICATION + 1, updateNotification(context,title,text).setAutoCancel(true).build())
}

internal fun queueApkDownload(context: Context, release: ApkRelease): java.util.UUID {
    require(BuildConfig.GITHUB_APK_UPDATES) { "Direct updates are unavailable in this build." }
    val request = OneTimeWorkRequestBuilder<ApkDownloadWorker>()
        .setInputData(workDataOf("release" to Json.encodeToString(release.copy(notes = ""))))
        .addTag("pagewell-update-${release.versionCode}")
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    WorkManager.getInstance(context).enqueueUniqueWork(DOWNLOAD_WORK, ExistingWorkPolicy.KEEP, request)
    return request.id
}

internal class ApkDownloadWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context,parameters) {
    override suspend fun getForegroundInfo(): ForegroundInfo = foreground(null)
    private fun foreground(progress: DownloadProgress?): ForegroundInfo {
        val text = progress?.let {
            "${updateMegabytes(it.downloadedBytes)} downloaded" + (it.remainingBytes?.let { left -> "; ${updateMegabytes(left)} remaining" } ?: "") +
                (it.etaSeconds?.let { seconds -> "; about ${seconds / 60} min ${seconds % 60} sec" } ?: "")
        } ?: "Waiting for download progress"
        val notification = updateNotification(applicationContext,"Downloading Pagewell update",text)
            .setOngoing(true).setProgress(100,progress?.percent ?: 0,progress?.percent == null)
            .addAction(0,"Cancel download",WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)).build()
        return ForegroundInfo(UPDATE_NOTIFICATION,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }
    override suspend fun doWork(): Result {
        if (!BuildConfig.GITHUB_APK_UPDATES) return Result.failure()
        return try {
            val release = Json.decodeFromString<ApkRelease>(inputData.getString("release") ?: return Result.failure())
            setForeground(getForegroundInfo())
            var last = 0L
            val file = downloadVerifiedApk(applicationContext,release) { p ->
                val now = android.os.SystemClock.elapsedRealtime()
                if (now - last >= 1000) {
                    last = now
                    setProgressAsync(workDataOf("bytes" to p.downloadedBytes,"total" to (p.totalBytes ?: -1),"elapsed" to p.elapsedMillis,"version" to release.versionCode))
                    setForegroundAsync(foreground(p))
                }
            }
            notifyUpdate(applicationContext,"Pagewell update ready","Open Pagewell to confirm installation.")
            Result.success(workDataOf("path" to file.absolutePath,"version" to release.versionCode))
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { Result.failure(workDataOf("error" to (if (failure is IllegalArgumentException) failure.message else "Couldn't download or verify the update. Check your connection and try again."))) }
    }
}

internal fun updateAlertsEnabled(context: Context): Boolean = context.getSharedPreferences("updates",Context.MODE_PRIVATE).getBoolean("alerts",false)
internal fun scheduleUpdateAlerts(context: Context, enabled: Boolean) {
    check(context.getSharedPreferences("updates",Context.MODE_PRIVATE).edit().putBoolean("alerts",enabled).commit())
    val manager = WorkManager.getInstance(context)
    if (!enabled || !BuildConfig.GITHUB_APK_UPDATES) manager.cancelUniqueWork(RELEASE_CHECK_WORK)
    else manager.enqueueUniquePeriodicWork(RELEASE_CHECK_WORK,ExistingPeriodicWorkPolicy.KEEP,
        PeriodicWorkRequestBuilder<ReleaseCheckWorker>(12,TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
}
internal class ReleaseCheckWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context,parameters) {
    override suspend fun doWork(): Result {
        if (!BuildConfig.GITHUB_APK_UPDATES || !updateAlertsEnabled(applicationContext)) return Result.success()
        return try {
            val release = checkForApkUpdate(BuildConfig.VERSION_CODE.toLong()) ?: return Result.success()
            val prefs = applicationContext.getSharedPreferences("updates",Context.MODE_PRIVATE)
            if (prefs.getLong("notified",0) != release.versionCode) {
                notifyUpdate(applicationContext,"Pagewell ${release.versionName} is available","Open Pagewell to read what's new and download the update.")
                if (androidx.core.content.ContextCompat.checkSelfPermission(applicationContext,android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED)
                    prefs.edit().putLong("notified",release.versionCode).apply()
            }
            Result.success()
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { Result.retry() }
    }
}
