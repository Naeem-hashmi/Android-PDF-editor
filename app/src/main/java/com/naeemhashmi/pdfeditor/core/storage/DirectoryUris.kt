package com.naeemhashmi.pdfeditor.core.storage

import android.content.Context
import android.net.Uri
import android.os.Environment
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
