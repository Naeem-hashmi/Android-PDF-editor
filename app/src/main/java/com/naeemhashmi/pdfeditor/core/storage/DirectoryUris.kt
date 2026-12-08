package com.naeemhashmi.pdfeditor.core.storage

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.DocumentsContract
import java.io.File

internal fun isDirectoryMime(mime: String): Boolean = mime.substringBefore(';').lowercase() in
    setOf(DocumentsContract.Document.MIME_TYPE_DIR, "inode/directory", "resource/folder", "application/x-directory")

/** All-files access can open primary-storage folders directly without widening provider grants. */
internal fun folderForBrowsing(uri: Uri): Uri {
    if (!DeviceFiles.hasAllFilesAccess) return uri
    val root = runCatching { Environment.getExternalStorageDirectory().canonicalFile }.getOrElse { return uri }
    val candidate = when {
        uri.scheme == "file" -> File(uri.path ?: return uri)
        uri.authority == "com.android.externalstorage.documents" -> {
            val id = runCatching {
                if (uri.pathSegments.contains("document")) DocumentsContract.getDocumentId(uri) else DocumentsContract.getTreeDocumentId(uri)
            }.getOrElse { return uri }
            if (!id.startsWith("primary:")) return uri
            File(root, id.substringAfter(':'))
        }
        else -> return uri
    }.let { file -> runCatching { file.canonicalFile }.getOrElse { return uri } }
    return if ((candidate == root || candidate.path.startsWith(root.path + File.separator)) && candidate.isDirectory)
        Uri.fromFile(candidate) else uri
}

/** Canonical boundaries prevent raw paths and links from escaping shared storage. */
internal fun isSharedStorageFolder(directory: File, sharedRoot: File): Boolean {
    val candidate = directory.canonicalPath
    val root = sharedRoot.canonicalPath
    return candidate == root || candidate.startsWith(root + File.separator)
}

/** Resolve only directories, never guess from a file name or widen another provider's grants. */
internal fun directoryForOpening(context: Context,uri: Uri,mime: String): Uri? {
    if (uri.scheme == "file") return File(uri.path.orEmpty()).takeIf { it.isDirectory }?.let(Uri::fromFile)
    if (DeviceFiles.hasAllFilesAccess) {
        val path = if (uri.authority == "${context.packageName}.files" && uri.pathSegments.firstOrNull() == "shared-documents")
            File(Environment.getExternalStorageDirectory(),uri.pathSegments.drop(1).joinToString("/"))
        else if (uri.authority == MediaStore.AUTHORITY) runCatching {
            context.contentResolver.query(uri,arrayOf("_data"),null,null,null)?.use { if (it.moveToFirst()) it.getString(0)?.let(::File) else null }
        }.getOrNull() else null
        if (path != null && path.isDirectory && isSharedStorageFolder(path,Environment.getExternalStorageDirectory())) return Uri.fromFile(path)
    }
    if (isDirectoryMime(mime)) return folderForBrowsing(uri)
    if (android.provider.DocumentsContract.isTreeUri(uri) && !uri.pathSegments.contains("document")) return folderForBrowsing(uri)
    return runCatching { androidx.documentfile.provider.DocumentFile.fromSingleUri(context,uri)?.takeIf { it.isDirectory }?.let { folderForBrowsing(it.uri) } }.getOrNull()
}
