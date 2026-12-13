package com.naeemhashmi.pdfeditor.core.tasks

import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Test
import org.junit.Assert.*

@OptIn(ExperimentalCoroutinesApi::class)
class TaskExecutionGuardTest {
    @Test fun deletionWaitsForCancelledWorkerCleanupWithoutBlockingAnotherTask() = runTest {
        val order = mutableListOf<String>()
        val worker = launch { TaskExecutionGuard.withTask("one") { try { order += "writing";awaitCancellation() } finally { order += "writer finished" } } }
        runCurrent()
        val deletion = launch { TaskExecutionGuard.withTask("one") { order += "delete" } }
        TaskExecutionGuard.withTask("other") { order += "other" }
        runCurrent();assertFalse(deletion.isCompleted)
        worker.cancelAndJoin();deletion.join()
        assertEquals(listOf("writing","other","writer finished","delete"),order)
    }
}
