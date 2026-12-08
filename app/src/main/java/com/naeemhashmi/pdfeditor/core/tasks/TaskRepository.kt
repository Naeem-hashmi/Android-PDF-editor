package com.naeemhashmi.pdfeditor.core.tasks

import android.content.Context
import com.naeemhashmi.pdfeditor.core.storage.SavedFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class TaskStatus { QUEUED, RUNNING, DONE, FAILED, CANCELLED;
    val isActive: Boolean get() = this == QUEUED || this == RUNNING
}

@Serializable
data class TaskRecord(
    val id: String,
    val spec: TaskSpec,
    val status: TaskStatus = TaskStatus.QUEUED,
    val progress: Float? = null,
    val message: String = "Waiting to start",
    val summary: String = "",
    val error: String? = null,
    val outputs: List<SavedFile> = emptyList(),
    val createdMillis: Long = System.currentTimeMillis(),
    val finishedMillis: Long? = null,
    val attempts: Int = 0,
    val activeWorkId: String? = null,
)

/** Passwords for Protect/Unlock live only in memory, never on disk. */
object TaskSecrets {
    private val secrets = ConcurrentHashMap<String, String>()
    fun put(taskId: String, secret: String) { secrets[taskId] = secret }
    fun get(taskId: String): String? = secrets[taskId]
    fun remove(taskId: String) { secrets.remove(taskId) }
}

/**
 * The task list. Records are kept in memory as a StateFlow for the UI and written to
 * `files/tasks/index.json` so the list (and unfinished work) survives restarts.
 */
@OptIn(FlowPreview::class)
class TaskRepository(context: Context) {

    val root = File(context.filesDir, "tasks").apply { mkdirs() }
    private val index = File(root, "index.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _tasks = MutableStateFlow(load())
    val tasks: StateFlow<List<TaskRecord>> = _tasks.asStateFlow()

    init {
        // Persist changes, coalescing rapid progress updates.
        _tasks.drop(1).debounce(400).onEach { save(it) }.launchIn(scope)
    }

    fun newId(): String = UUID.randomUUID().toString()

    fun dir(id: String): File = File(root, id).apply { mkdirs() }

    fun get(id: String): TaskRecord? = _tasks.value.firstOrNull { it.id == id }

    fun add(record: TaskRecord) {
        _tasks.update { listOf(record) + it }
        save(_tasks.value)
    }

    fun update(id: String, change: (TaskRecord) -> TaskRecord) {
        _tasks.update { list -> list.map { if (it.id == id) change(it) else it } }
    }

    /** Status changes are saved immediately; progress is debounced. */
    fun updateNow(id: String, change: (TaskRecord) -> TaskRecord) {
        update(id, change)
        save(_tasks.value)
    }

    fun remove(id: String) {
        _tasks.update { list -> list.filterNot { it.id == id } }
        File(root, id).deleteRecursively()
        TaskSecrets.remove(id)
        save(_tasks.value)
    }

    private val _persistenceError = MutableStateFlow<String?>(null)
    val persistenceError = _persistenceError.asStateFlow()

    @Synchronized
    private fun save(@Suppress("UNUSED_PARAMETER") list: List<TaskRecord>) {
        val atomic = android.util.AtomicFile(index)
        var stream: java.io.FileOutputStream? = null
        try {
            stream = atomic.startWrite()
            stream.write(json.encodeToString(_tasks.value).toByteArray(Charsets.UTF_8))
            atomic.finishWrite(stream)
            _persistenceError.value = null
        } catch (_: Exception) {
            atomic.failWrite(stream)
            _persistenceError.value = "Couldn't save task progress. Check device storage; previously saved pages are retained."
        }
    }

    private fun load(): List<TaskRecord> =
        runCatching { json.decodeFromString<List<TaskRecord>>(android.util.AtomicFile(index).readFully().toString(Charsets.UTF_8)) }.getOrDefault(emptyList())
}
