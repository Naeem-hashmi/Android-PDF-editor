package com.naeemhashmi.pdfeditor.core.storage

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.io.IOException

/** A finished file in the public Documents/<App name>/<folder> directory. */
@Serializable
data class SavedFile(
    val uri: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    /** e.g. "Documents/Pagewell/Compressed/" */
    val relativePath: String,
    val modifiedMillis: Long = System.currentTimeMillis(),
) {
    val folder: String get() = relativePath.trimEnd('/').substringAfterLast('/')
}

/**
 * Publishes results to `Documents/<App name>/<tool folder>/` through MediaStore. On Android 10+
 * this needs no storage permission, the files survive uninstalling the app, and the user can
 * find them in any file manager.
 */
open class OutputStore(private val context: Context, private val appFolder: String) {

    private val collection: Uri get() = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    val rootRelativePath: String get() = "Documents/$appFolder/"

    open suspend fun publish(file: File, folder: String, displayName: String, mimeType: String): SavedFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val relative = "$rootRelativePath$folder/"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: throw IOException("Could not create $displayName in Documents")
        try {
            resolver.openOutputStream(uri, "w")?.use { out -> file.inputStream().use { it.copyTo(out) } }
                ?: throw IOException("Could not write $displayName")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Throwable) {
            resolver.delete(uri, null, null)
            throw e
        }
        // MediaStore renames on clashes ("report (1).pdf"), so read the final name back.
        val finalName = resolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: displayName
        SavedFile(uri.toString(), finalName, mimeType, file.length(), relative)
    }

    /** Every file this app has saved (visible without any storage permission). */
    suspend fun listOwnFiles(): List<SavedFile> = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DATE_MODIFIED,
        )
        val out = mutableListOf<SavedFile>()
        context.contentResolver.query(
            collection, projection,
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.IS_PENDING} = 0",
            arrayOf("$rootRelativePath%"),
            "${MediaStore.MediaColumns.DATE_MODIFIED} DESC",
        )?.use { c ->
            while (c.moveToNext()) {
                out += SavedFile(
                    uri = ContentUris.withAppendedId(collection, c.getLong(0)).toString(),
                    name = c.getString(1) ?: continue,
                    mimeType = c.getString(2) ?: guessMime(c.getString(1)),
                    sizeBytes = c.getLong(3),
                    relativePath = c.getString(4).orEmpty(),
                    modifiedMillis = c.getLong(5) * 1000,
                )
            }
        }
        out
    }

    suspend fun rename(uri: Uri, newName: String): Boolean = withContext(Dispatchers.IO) {
        val values = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, newName) }
        runCatching { context.contentResolver.update(uri, values, null, null) > 0 }.getOrDefault(false)
    }

    suspend fun delete(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)
    }

    companion object {
        fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
            "pdf" -> "application/pdf"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "doc" -> "application/msword"
            "ppt" -> "application/vnd.ms-powerpoint"
            "xls" -> "application/vnd.ms-excel"
            "txt" -> "text/plain"
            "md", "markdown" -> "text/markdown"
            "json", "jsonc" -> "application/json"
            "css" -> "text/css"
            "js", "mjs", "cjs" -> "text/javascript"
            "html", "htm" -> "text/html"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "application/octet-stream"
        }
    }
}
