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
        val original = build { file, name ->
            val target = File(inputs, "${n++}_${FileStore.sanitize(name)}")
            file.copyTo(target, overwrite = true)
            target.absolutePath
        }
        val spec = if (original is ExtractTextSpec && original.ai == null && original.useDefaultAi && original.ocrMode != "NEVER")
            original.copy(ai = com.naeemhashmi.pdfeditor.core.ai.AiPreferences(context).activeConfig()) else original
        if (secret != null) TaskSecrets.put(id, secret)
        repo.add(TaskRecord(id, spec))
        repo.persistenceError.value?.let { error -> repo.remove(id); throw java.io.IOException(error) }
        enqueue(id)
        id
    }

    fun cancel(id: String) {
        workManager.cancelUniqueWork(workName(id))
        repo.updateNow(id) {
            if (it.status.isActive) it.copy(status = TaskStatus.CANCELLED, message = if ((it.spec as? ExtractTextSpec)?.ai != null) "Paused. Resume from saved pages." else "Cancelled", finishedMillis = System.currentTimeMillis()) else it
        }
    }

    fun retry(id: String) {
        File(repo.dir(id), "ai-retry-pages.json").delete()
        queueRetry(id)
    }

    fun retryAiPage(id: String, page: Int) {
        require(page >= 0)
        val task = repo.get(id) ?: return
        check(!task.status.isActive && (task.spec as? ExtractTextSpec)?.ai != null) { "Pause this AI task before retrying a page." }
        File(repo.dir(id), "ai-retry-pages.json").writeText(org.json.JSONArray().put(page).toString())
        queueRetry(id)
    }

    fun resumeAiWithCurrentSettings(id: String) {
        val config = com.naeemhashmi.pdfeditor.core.ai.AiPreferences(context).activeConfig() ?: error("Enable AI OCR and select a model in settings first.")
        val task = repo.get(id) ?: return
        check(!task.status.isActive) { "Pause the task before changing its AI settings." }
        val spec = task.spec as? ExtractTextSpec ?: error("This is not a text extraction task.")
        repo.updateNow(id) { it.copy(spec = spec.copy(ai = config)) }
        retry(id)
    }

    fun resumeWithRecognition(id: String, config: com.naeemhashmi.pdfeditor.core.ai.AiOcrConfig?) {
        val task = repo.get(id) ?: return
        check(!task.status.isActive) { "Pause recognition before changing its method." }
        val spec = task.spec as? ExtractTextSpec ?: error("This task does not recognize text.")
        repo.updateNow(id) { it.copy(spec = spec.copy(ai = config, useDefaultAi = false, ocrMode = "ALWAYS")) }
        retry(id)
    }

    private fun queueRetry(id: String) {
        enqueue(id)
    }

    /** Cancel our own work before deleting its private files; never deletes the imported source. */
    suspend fun stopForDeletion(id: String) = withContext(Dispatchers.IO) {
        try { workManager.cancelUniqueWork(workName(id)).result.get(30,java.util.concurrent.TimeUnit.SECONDS) }
        catch (failure: Exception) { throw java.io.IOException("Could not stop this task. Wait a moment and retry deletion.",failure) }
        repo.updateNow(id) { if (it.status.isActive) it.copy(status = TaskStatus.CANCELLED) else it }
        try { kotlinx.coroutines.withTimeout(30_000) { TaskExecutionGuard.withTask(id) {} } }
        catch (timeout: kotlinx.coroutines.TimeoutCancellationException) { throw java.io.IOException("The task is still stopping. Wait a moment and retry deletion.",timeout) }
    }

    suspend fun deleteCompletely(id: String): Boolean = withContext(Dispatchers.IO) {
        stopForDeletion(id)
        val directory = repo.dir(id)
        if (directory.exists() && !directory.deleteRecursively()) return@withContext false
        val record = repo.get(id)
        repo.remove(id)
        if (repo.persistenceError.value != null) {
            record?.let { repo.add(it.copy(outputs = emptyList(),status = TaskStatus.CANCELLED,message = "Task data removed. Retry deletion to save the task list.")) }
            false
        } else { com.naeemhashmi.pdfeditor.core.storage.ReadingPositions(context).remove("ocr:$id");true }
    }

    fun delete(id: String) {
        workManager.cancelUniqueWork(workName(id))
        repo.remove(id)
        com.naeemhashmi.pdfeditor.core.storage.ReadingPositions(context).remove("ocr:$id")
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
        val cloud = (repo.get(id)?.spec as? ExtractTextSpec)?.ai != null
        val request = OneTimeWorkRequestBuilder<TaskWorker>()
            .setConstraints(androidx.work.Constraints.Builder().apply {
                if (cloud) setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
            }.build())
            .setInputData(workDataOf(KEY_ID to id))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .addTag(TAG)
            .build()
        repo.updateNow(id) { it.copy(activeWorkId = request.id.toString(), status = TaskStatus.QUEUED, progress = null, message = "Waiting to start", error = null, finishedMillis = null) }
        repo.persistenceError.value?.let { throw java.io.IOException(it) }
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

    override suspend fun doWork(): Result = TaskExecutionGuard.withTask(taskId) { executeTask() }

    private suspend fun executeTask(): Result {
        val repo = app.tasks.repo
        val record = repo.get(taskId) ?: return Result.success()
        if (!record.status.isActive || record.activeWorkId != null && record.activeWorkId != id.toString()) return Result.success()
        runCatching { setForeground(getForegroundInfo()) }

        return try { lock.withLock {
            val current = repo.get(taskId) ?: return@withLock Result.success()
            if (!current.status.isActive || current.activeWorkId != null && current.activeWorkId != id.toString()) return@withLock Result.success()
            repo.updateNow(taskId) {
                if (!it.status.isActive || it.activeWorkId != null && it.activeWorkId != id.toString()) it
                else it.copy(activeWorkId = id.toString(), status = TaskStatus.RUNNING, attempts = it.attempts + 1, message = "Starting", progress = null)
            }
            if (repo.get(taskId)?.let { it.activeWorkId == id.toString() && it.status == TaskStatus.RUNNING } != true)
                return@withLock Result.success()
            try {
                val result = TaskRunner(applicationContext, app.outputStore).run(taskId, current.spec, repo.dir(taskId)) { fraction, message ->
                    repo.update(taskId) { if (it.activeWorkId == id.toString() && it.status == TaskStatus.RUNNING) it.copy(progress = fraction, message = message) else it }
                    val now = System.currentTimeMillis()
                    if (now - lastNotified > 700) {
                        lastNotified = now
                        runCatching { setForegroundAsync(TaskNotifications.foreground(applicationContext, taskId, repo.get(taskId), id)) }
                    }
                }
                repo.updateNow(taskId) {
                    if (it.activeWorkId != id.toString() || it.status != TaskStatus.RUNNING) it else it.copy(
                        status = TaskStatus.DONE, progress = 1f, message = "Done", summary = result.summary,
                        outputs = result.outputs, finishedMillis = System.currentTimeMillis(), error = null,
                    )
                }
                if (repo.get(taskId)?.let { it.activeWorkId == id.toString() && it.status == TaskStatus.DONE } == true) {
                    TaskSecrets.remove(taskId)
                    File(repo.dir(taskId), "work").deleteRecursively()
                    TaskNotifications.finished(applicationContext, repo.get(taskId))
                }
                Result.success()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                repo.updateNow(taskId) {
                    if (it.activeWorkId == id.toString() && it.status == TaskStatus.RUNNING)
                        it.copy(status = TaskStatus.FAILED, message = "Failed", error = e.toUserMessage(), finishedMillis = System.currentTimeMillis()) else it
                }
                if (repo.get(taskId)?.let { it.activeWorkId == id.toString() && it.status == TaskStatus.FAILED } == true)
                    TaskNotifications.finished(applicationContext, repo.get(taskId))
                // The failure is recorded on the task; the user retries from the task list.
                Result.success()
            }
        } } catch (cancelled: CancellationException) {
            repo.updateNow(taskId) {
                if ((it.activeWorkId == null || it.activeWorkId == id.toString()) && it.status.isActive)
                    it.copy(status = TaskStatus.CANCELLED, message = if ((it.spec as? ExtractTextSpec)?.ai != null) "Paused. Resume from saved pages." else "Cancelled", finishedMillis = System.currentTimeMillis()) else it
            }
            throw cancelled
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
                    if (ok) record.summary else record.error,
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
