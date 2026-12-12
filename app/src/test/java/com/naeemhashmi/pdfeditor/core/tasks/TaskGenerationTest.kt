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
    @org.junit.Before fun initializeWorkManager() {
        val context = ApplicationProvider.getApplicationContext<PdfEditorApp>()
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(context,
            androidx.work.Configuration.Builder().setMinimumLoggingLevel(android.util.Log.ERROR).build())
    }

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
    @Test fun explicitOfflineChoiceSurvivesSubmissionWithAnAiDefault() = runBlocking<Unit> {
        val app = ApplicationProvider.getApplicationContext<PdfEditorApp>()
        val prefs = com.naeemhashmi.pdfeditor.core.ai.AiPreferences(app)
        prefs.save(com.naeemhashmi.pdfeditor.core.ai.AiOcrConfig(com.naeemhashmi.pdfeditor.core.ai.AiProvider.GEMINI,"models/default"),true)
        val ids = mutableListOf<String>()
        try {
            val offline = app.tasks.submit { ExtractTextSpec("PDF_TO_TEXT","Offline","missing.pdf","ALWAYS","ENGLISH","READER","test",useDefaultAi = false) }.also(ids::add)
            assertNull((app.tasks.repo.get(offline)!!.spec as ExtractTextSpec).ai)
            assertFalse((app.tasks.repo.get(offline)!!.spec as ExtractTextSpec).useDefaultAi)
            val default = app.tasks.submit { ExtractTextSpec("PDF_TO_TEXT","Default","missing.pdf","AUTO","ENGLISH","READER","test") }.also(ids::add)
            assertEquals("models/default",(app.tasks.repo.get(default)!!.spec as ExtractTextSpec).ai!!.model)
        } finally { ids.forEach { app.tasks.cancel(it);app.tasks.repo.remove(it) };prefs.disable() }
    }

}
