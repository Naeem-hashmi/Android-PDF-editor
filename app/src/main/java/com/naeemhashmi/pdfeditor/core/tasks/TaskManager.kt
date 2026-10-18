package com.naeemhashmi.pdfeditor.core.tasks

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.naeemhashmi.pdfeditor.MainActivity
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.R
import com.naeemhashmi.pdfeditor.core.storage.FileStore
import com.naeemhashmi.pdfeditor.ui.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Hands back task-private copies of input files while a [TaskSpec] is being built. */
fun interface InputStager {
    /** Copies [file] into the task folder and returns the new path. */
    fun stage(file: File, name: String): String
}

/**
 * Submits, cancels and retries tasks. Each task runs in a WorkManager worker with a foreground
 * notification, so it keeps going when the user leaves the app; one task runs at a time to keep
 * memory use predictable on phones.
 */
class TaskManager(private val context: Context, val repo: TaskRepository) {

    private val workManager get() = WorkManager.getInstance(context)

    suspend fun submit(secret: String? = null, build: suspend (InputStager) -> TaskSpec): String = withContext(Dispatchers.IO) {
        val id = repo.newId()
        val inputs = File(repo.dir(id), "inputs").apply { mkdirs() }
        var n = 0
        val spec = build { file, name ->
            val target = File(inputs, "${n++}_${FileStore.sanitize(name)}")
            file.copyTo(target, overwrite = true)
            target.absolutePath
        }
        if (secret != null) TaskSecrets.put(id, secret)
        repo.add(TaskRecord(id, spec))
        enqueue(id)
        id
    }

    fun cancel(id: String) {
        workManager.cancelUniqueWork(workName(id))
        repo.updateNow(id) {
            if (it.status.isActive) it.copy(status = TaskStatus.CANCELLED, message = "Cancelled", finishedMillis = System.currentTimeMillis()) else it
        }
    }

    fun retry(id: String) {
        repo.updateNow(id) { it.copy(status = TaskStatus.QUEUED, progress = null, message = "Waiting to start", error = null, finishedMillis = null) }
        enqueue(id)
    }

    fun delete(id: String) {
        workManager.cancelUniqueWork(workName(id))
        repo.remove(id)
    }

    /** After a restart, marks tasks whose work vanished (e.g. force-stop) as interrupted. */
    suspend fun reconcile() = withContext(Dispatchers.IO) {
        for (record in repo.tasks.value.filter { it.status.isActive }) {
            val infos = runCatching { workManager.getWorkInfosForUniqueWork(workName(record.id)).get() }.getOrDefault(emptyList())
            val alive = infos.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.BLOCKED }
            if (!alive) {
                repo.updateNow(record.id) {
                    it.copy(status = TaskStatus.FAILED, error = "Interrupted before finishing. Tap Retry to run it again.", message = "Interrupted")
                }
            }
        }
    }

    private fun enqueue(id: String) {
        val request = OneTimeWorkRequestBuilder<TaskWorker>()
            .setInputData(workDataOf(KEY_ID to id))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .addTag(TAG)
            .build()
        workManager.enqueueUniqueWork(workName(id), ExistingWorkPolicy.REPLACE, request)
    }

    companion object {
        const val KEY_ID = "task_id"
        const val TAG = "pagewell-task"
        const val EXTRA_OPEN_TASK = "open_task"
        fun workName(id: String) = "task-$id"
    }
}

/** Runs one task. A process-wide lock keeps heavy jobs sequential. */
class TaskWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val app = context.applicationContext as PdfEditorApp
    private val taskId = inputData.getString(TaskManager.KEY_ID).orEmpty()
    private var lastNotified = 0L

    override suspend fun getForegroundInfo(): ForegroundInfo =
        TaskNotifications.foreground(applicationContext, taskId, app.tasks.repo.get(taskId), id)

    override suspend fun doWork(): Result {
        val repo = app.tasks.repo
        val record = repo.get(taskId) ?: return Result.success()
        if (!record.status.isActive) return Result.success()
        runCatching { setForeground(getForegroundInfo()) }

        return lock.withLock {
            repo.updateNow(taskId) { it.copy(status = TaskStatus.RUNNING, attempts = it.attempts + 1, message = "Starting", progress = null) }
            try {
                val result = TaskRunner(applicationContext, app.outputStore).run(taskId, record.spec, repo.dir(taskId)) { fraction, message ->
                    repo.update(taskId) { it.copy(progress = fraction, message = message) }
                    val now = System.currentTimeMillis()
                    if (now - lastNotified > 700) {
                        lastNotified = now
                        runCatching { setForegroundAsync(TaskNotifications.foreground(applicationContext, taskId, repo.get(taskId), id)) }
                    }
                }
                repo.updateNow(taskId) {
                    it.copy(
                        status = TaskStatus.DONE, progress = 1f, message = "Done", summary = result.summary,
                        outputs = result.outputs, finishedMillis = System.currentTimeMillis(), error = null,
                    )
                }
                TaskSecrets.remove(taskId)
                File(repo.dir(taskId), "work").deleteRecursively()
                TaskNotifications.finished(applicationContext, repo.get(taskId))
                Result.success()
            } catch (e: CancellationException) {
                repo.updateNow(taskId) { it.copy(status = TaskStatus.CANCELLED, message = "Cancelled", finishedMillis = System.currentTimeMillis()) }
                throw e
            } catch (e: Throwable) {
                repo.updateNow(taskId) {
                    it.copy(status = TaskStatus.FAILED, message = "Failed", error = e.toUserMessage(), finishedMillis = System.currentTimeMillis())
                }
                TaskNotifications.finished(applicationContext, repo.get(taskId))
                // The failure is recorded on the task; the user retries from the task list.
                Result.success()
            }
        }
    }

    companion object {
        private val lock = Mutex()
    }
}

object TaskNotifications {
    private const val CHANNEL_PROGRESS = "tasks_progress"
    private const val CHANNEL_RESULTS = "tasks_results"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_PROGRESS, "Running tasks", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Progress of PDF tasks running in the background"
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_RESULTS, "Finished tasks", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Tells you when a PDF task is ready or failed"
            },
        )
    }

    private fun openTaskIntent(context: Context, taskId: String): PendingIntent =
        PendingIntent.getActivity(
            context, taskId.hashCode(),
            Intent(context, MainActivity::class.java).putExtra(TaskManager.EXTRA_OPEN_TASK, taskId)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun foreground(context: Context, taskId: String, record: TaskRecord?, workId: java.util.UUID): ForegroundInfo {
        val percent = record?.progress?.let { (it * 100).toInt() }
        val notification = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(record?.spec?.title ?: "Working")
            .setContentText(record?.message ?: "Starting")
            .setProgress(100, percent ?: 0, percent == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openTaskIntent(context, taskId))
            .addAction(0, "Cancel", WorkManager.getInstance(context).createCancelPendingIntent(workId))
            .build()
        return ForegroundInfo(taskId.hashCode(), notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    fun finished(context: Context, record: TaskRecord?) {
        record ?: return
        val ok = record.status == TaskStatus.DONE
        val notification = NotificationCompat.Builder(context, CHANNEL_RESULTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (ok) "Ready: ${record.spec.title}" else "Failed: ${record.spec.title}")
            .setContentText(if (ok) record.summary.ifEmpty { "Saved to Documents" } else record.error)
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    if (ok) record.summary + "\n\n" + com.naeemhashmi.pdfeditor.ui.Dedication.successLine(record.id) else record.error,
                ),
            )
            .setAutoCancel(true)
            .setContentIntent(openTaskIntent(context, record.id))
            .build()
        // Separate id from the progress notification, which disappears when the work ends.
        val allowed = android.os.Build.VERSION.SDK_INT < 33 ||
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (allowed) NotificationManagerCompat.from(context).notify(record.id.hashCode() + 1, notification)
    }
}
