package com.naeemhashmi.pdfeditor.core.tasks

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Deletion waits for this task's cancelled worker to leave its file-writing section. */
internal object TaskExecutionGuard {
    private class Entry { val mutex = Mutex();var users = 0 }
    private val entries = mutableMapOf<String,Entry>()
    suspend fun <T> withTask(id: String,action: suspend () -> T): T {
        val entry = synchronized(entries) { entries.getOrPut(id) { Entry() }.also { it.users++ } }
        try { return entry.mutex.withLock { action() } }
        finally { synchronized(entries) { entry.users--;if (entry.users == 0) entries.remove(id) } }
    }
}
