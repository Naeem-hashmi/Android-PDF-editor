package com.naeemhashmi.pdfeditor.core.notes

import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class NoteOrigin(val title: String = "",val uri: String? = null,val taskId: String? = null,val page: Int? = null)
@Serializable
data class DocumentNote(val id: String = UUID.randomUUID().toString(),val title: String,val body: String,
    val origin: NoteOrigin? = null,val updated: Long = System.currentTimeMillis())
data class NoteSummary(val id: String,val title: String,val preview: String,val origin: NoteOrigin?,val updated: Long)

/** App-private, atomic files. The observable index keeps previews, not every full note body. */
class NotesRepository(private val root: File) {
    private val json = Json { ignoreUnknownKeys = true }
    private val state = MutableStateFlow<List<NoteSummary>>(emptyList())
    val notes = state.asStateFlow()
    private fun file(id: String): File { require(id.matches(Regex("[A-Za-z0-9-]{1,64}")));return File(root,"$id.json") }
    @Synchronized fun read(id: String): DocumentNote = json.decodeFromString(file(id).readText())
    @Synchronized fun reload() {
        state.value = root.listFiles().orEmpty().filter { it.extension == "json" }.mapNotNull { f ->
            runCatching { json.decodeFromString<DocumentNote>(f.readText()).let { NoteSummary(it.id,it.title,it.body.take(160),it.origin,it.updated) } }.getOrNull()
        }.sortedByDescending { it.updated }
    }
    @Synchronized fun search(query: String): List<NoteSummary> = state.value.filter { summary ->
        summary.title.contains(query,true) || runCatching { read(summary.id).body.contains(query,true) }.getOrDefault(false)
    }
    @Synchronized fun save(note: DocumentNote) {
        require(note.body.isNotBlank()) { "Write some note text before saving." }
        require(note.body.length <= 256_000) { "This note is too long. Save the rest in another note." }
        check(root.isDirectory || root.mkdirs()) { "Couldn't create note storage." }
        val target = file(note.id)
        val normalized = note.copy(title = note.title.trim().ifBlank { note.body.lineSequence().first().take(80) }.take(120),updated = System.currentTimeMillis())
        val temp = File.createTempFile("note-",".tmp",root)
        try { temp.outputStream().use { it.write(json.encodeToString(normalized).toByteArray());it.fd.sync() };check(temp.renameTo(target)) { "Couldn't save this note." } }
        finally { temp.delete() }
        reload()
    }
    @Synchronized fun delete(id: String) { val f = file(id);check(!f.exists() || f.delete()) { "Couldn't delete this note." };reload() }
}
