package com.naeemhashmi.pdfeditor.core.storage

import android.content.ContentUris
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.ensureActive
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

    /** Lists the selected provider folder directly, including files absent from MediaStore. */
    suspend fun listFolder(context: Context, tree: android.net.Uri, current: android.net.Uri?): List<SavedFile> = withContext(Dispatchers.IO) {
        if (tree.scheme == "file") {
            check(hasAllFilesAccess) { "Allow storage access to browse this folder." }
            val directory = java.io.File((current ?: tree).path ?: throw java.io.IOException("Folder unavailable"))
            val root = java.io.File(tree.path!!).canonicalPath
            check(isSharedStorageFolder(java.io.File(root),Environment.getExternalStorageDirectory())) { "Choose a shared-storage folder using Browse a folder." }
            check(directory.canonicalPath == root || directory.canonicalPath.startsWith(root + java.io.File.separator))
            val entries = directory.listFiles() ?: throw java.io.IOException("This folder cannot be read")
            return@withContext entries.map { file ->
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val uri = if (file.isDirectory) android.net.Uri.fromFile(file) else androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                SavedFile(uri.toString(), file.name, if (file.isDirectory) android.provider.DocumentsContract.Document.MIME_TYPE_DIR else OutputStore.guessMime(file.name), file.length(), "", file.lastModified())
            }
        }
        val id = current?.let { android.provider.DocumentsContract.getDocumentId(it) }
            ?: if (tree.pathSegments.contains("document")) android.provider.DocumentsContract.getDocumentId(tree) else android.provider.DocumentsContract.getTreeDocumentId(tree)
        val treeGrant = android.provider.DocumentsContract.isTreeUri(tree)
        val children = if (treeGrant) android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
            else android.provider.DocumentsContract.buildChildDocumentsUri(requireNotNull(tree.authority), id)
        val columns = arrayOf("document_id", "_display_name", "mime_type", "_size", "last_modified")
        val result = mutableListOf<SavedFile>()
        val cursor = context.contentResolver.query(children, columns, null, null, null)
            ?: throw java.io.IOException("This folder is unavailable")
        cursor.use {
            while (it.moveToNext()) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val uri = if (treeGrant) android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, it.getString(0))
                    else android.provider.DocumentsContract.buildDocumentUri(requireNotNull(tree.authority),it.getString(0))
                result += SavedFile(uri.toString(), it.getString(1).orEmpty(), it.getString(2).orEmpty(), it.getLong(3), "", it.getLong(4))
            }
        }
        result
    }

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
        val selection = MediaStore.MediaColumns.MIME_TYPE + " IN (" + MIME_TYPES.joinToString(",") { "?" } + ") OR " + MediaStore.MediaColumns.MIME_TYPE + " LIKE 'image/%'"
        val out = mutableListOf<SavedFile>()
        context.contentResolver.query(collection, projection, selection, MIME_TYPES.toTypedArray(), "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")?.use { c ->
            while (c.moveToNext()) {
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
