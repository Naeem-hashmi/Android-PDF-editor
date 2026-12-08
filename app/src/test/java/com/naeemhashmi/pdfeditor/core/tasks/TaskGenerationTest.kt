package com.naeemhashmi.pdfeditor.core.tasks

import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.naeemhashmi.pdfeditor.PdfEditorApp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TaskGenerationTest {
    @Test fun supersededWorkerCannotStartOrOverwriteNewRetry() = runBlocking<Unit> {
        val app = ApplicationProvider.getApplicationContext<PdfEditorApp>()
        app.appScope.coroutineContext[kotlinx.coroutines.Job]?.children?.toList()?.forEach { it.join() }
        val taskId = java.util.UUID.randomUUID().toString()
        val latestWork = java.util.UUID.randomUUID().toString()
        val record = TaskRecord(taskId,ExtractTextSpec("PDF_TO_TEXT","Read","missing.pdf","AUTO","ENGLISH","READER","test"), activeWorkId = latestWork)
        app.tasks.repo.add(record)
        try {
            val stale = TestListenableWorkerBuilder<TaskWorker>(app).setInputData(workDataOf(TaskManager.KEY_ID to taskId)).build()
            assertEquals(ListenableWorker.Result.success(),stale.doWork())
            assertEquals(record,app.tasks.repo.get(taskId))
        } finally { app.tasks.repo.remove(taskId) }
    }
}
