package com.naeemhashmi.pdfeditor.core.storage

import android.content.ContentUris
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Documents anywhere on the phone. Android only lets an app list other apps' documents with
 * "All files access", which the user grants in system settings; without it this returns nothing
 * and the app falls back to the system file picker.
 */
object DeviceFiles {

    /** Android 11+ only; on Android 10 the Files tab uses the system picker instead. */
    val canRequestAllFilesAccess: Boolean get() = android.os.Build.VERSION.SDK_INT >= 30

    val hasAllFilesAccess: Boolean
        get() = canRequestAllFilesAccess && runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)

    private val MIME_TYPES = listOf(
        "application/pdf",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/msword", "application/vnd.ms-powerpoint", "application/vnd.ms-excel", "text/plain", "text/markdown", "text/html", "application/json", "text/css", "text/javascript", "application/javascript",
    )

    suspend fun listDocuments(context: Context): List<SavedFile> = withContext(Dispatchers.IO) {
        if (!hasAllFilesAccess) return@withContext emptyList()
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf(
            MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DATE_MODIFIED,
        )
        val selection = MediaStore.MediaColumns.MIME_TYPE + " IN (" + MIME_TYPES.joinToString(",") { "?" } + ")"
        val out = mutableListOf<SavedFile>()
        context.contentResolver.query(collection, projection, selection, MIME_TYPES.toTypedArray(), "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")?.use { c ->
            while (c.moveToNext() && out.size < 5000) {
                val name = c.getString(1) ?: continue
                out += SavedFile(
                    ContentUris.withAppendedId(collection, c.getLong(0)).toString(), name,
                    c.getString(2) ?: OutputStore.guessMime(name), c.getLong(3), c.getString(4).orEmpty(), c.getLong(5) * 1000,
                )
            }
        }
        out
    }
}
