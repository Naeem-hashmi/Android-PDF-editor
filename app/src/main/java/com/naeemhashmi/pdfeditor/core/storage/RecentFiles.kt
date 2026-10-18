package com.naeemhashmi.pdfeditor.core.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class RecentFile(val uri: String, val name: String, val mimeType: String, val sizeBytes: Long, val openedMillis: Long)

/** Files the user opened from other apps or the system picker, newest first. */
class RecentFiles(private val context: Context) {
    private val file = File(context.filesDir, "recent.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<RecentFile>> = _items.asStateFlow()

    private fun load(): List<RecentFile> =
        runCatching { json.decodeFromString<List<RecentFile>>(file.readText()) }.getOrDefault(emptyList())

    fun add(uri: Uri, name: String, mimeType: String, sizeBytes: Long) {
        // Keep access across restarts when the provider allows it.
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val entry = RecentFile(uri.toString(), name, mimeType, sizeBytes, System.currentTimeMillis())
        val updated = (listOf(entry) + _items.value.filter { it.uri != entry.uri }).take(50)
        _items.value = updated
        runCatching { file.writeText(json.encodeToString(updated)) }
    }

    fun remove(uri: String) {
        val updated = _items.value.filter { it.uri != uri }
        _items.value = updated
        runCatching { file.writeText(json.encodeToString(updated)) }
    }
}
