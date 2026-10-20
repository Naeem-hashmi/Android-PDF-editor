package com.naeemhashmi.pdfeditor.core.storage

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** A file the user picked, copied into app-private storage so every engine can read it by path. */
data class PickedFile(val file: File, val displayName: String, val sizeBytes: Long)

/** A file produced by a tool. It stays private to the app until the user saves or shares it. */
data class OutputFile(val file: File, val mimeType: String) {
    val name: String get() = file.name
    val sizeBytes: Long get() = file.length()
}

/**
 * All file I/O goes through here. Nothing ever leaves the device: inputs are copied from
 * Storage Access Framework URIs into the cache, outputs are written to app storage and are
 * exported only when the user explicitly saves or shares them.
 */
class FileStore(private val context: Context) {

    private val inputsDir get() = File(context.cacheDir, "inputs").apply { mkdirs() }
    private val workDir get() = File(context.cacheDir, "work").apply { mkdirs() }
    private val outputsRoot get() = File(context.filesDir, "outputs").apply { mkdirs() }
    private val counter = AtomicLong(System.currentTimeMillis())

    suspend fun import(uri: Uri): PickedFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val name = queryDisplayName(uri) ?: "document"
        val target = File(File(inputsDir, counter.incrementAndGet().toString()).apply { mkdirs() }, sanitize(name))
        // The app's own camera photos are moved, not copied: big scans would otherwise use twice the space.
        val own = uri.scheme == "file" && uri.path?.let { File(it).canonicalPath.startsWith(File(context.cacheDir, "camera").canonicalPath) } == true
        if (own && File(uri.path!!).renameTo(target)) return@withContext PickedFile(target, name, target.length())
        resolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { input.copyTo(it) }
        } ?: throw IOException("Could not open $name")
        PickedFile(target, name, target.length())
    }

    /** A fresh, empty folder for one job's outputs. */
    fun newJobDir(): File = File(outputsRoot, "job-${counter.incrementAndGet()}").apply { mkdirs() }

    /** Scratch folder for intermediate files (never shown to the user). */
    fun newWorkDir(): File = File(workDir, "w-${counter.incrementAndGet()}").apply { mkdirs() }

    fun newTempFile(suffix: String): File = File(workDir, "${counter.incrementAndGet()}$suffix")

    fun shareUri(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    suspend fun exportTo(file: File, target: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(target, "w")?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        } ?: throw IOException("Could not write to the chosen location")
    }

    /** Copies every output into a folder the user picked with the system folder picker. */
    suspend fun exportAllToTree(files: List<OutputFile>, treeUri: Uri): Int = withContext(Dispatchers.IO) {
        val tree = DocumentFile.fromTreeUri(context, treeUri) ?: throw IOException("Folder unavailable")
        var count = 0
        for (output in files) {
            val existing = tree.findFile(output.name)
            val name = if (existing == null) output.name else uniqueName(tree, output.name)
            val doc = tree.createFile(output.mimeType, name) ?: continue
            exportTo(output.file, doc.uri)
            count++
        }
        count
    }

    /** Outputs are temporary until saved; drop anything older than a day, and stale inputs. */
    fun cleanUpOldFiles() {
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
        listOf(outputsRoot, inputsDir, workDir).forEach { root ->
            root.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.deleteRecursively() }
        }
    }

    private fun uniqueName(tree: DocumentFile, name: String): String {
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "")
        var i = 1
        while (true) {
            val candidate = if (ext.isEmpty()) "$base ($i)" else "$base ($i).$ext"
            if (tree.findFile(candidate) == null) return candidate
            i++
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: run {
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(context.contentResolver.getType(uri))
            ext?.let { "document.$it" }
        }
    }

    companion object {
        fun sanitize(name: String): String =
            name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().ifEmpty { "document" }.take(120)

        fun baseName(name: String): String = name.substringBeforeLast('.').ifEmpty { name }

        fun formatSize(bytes: Long): String = when {
            bytes >= 1024L * 1024 -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            bytes >= 1024 -> String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}
