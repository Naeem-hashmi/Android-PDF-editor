package com.naeemhashmi.pdfeditor.core.document

import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** A public recovery copy must exist before a provider is allowed to truncate the original. */
internal suspend fun overwriteWithBackup(
    original: File,
    replacement: File,
    backup: suspend () -> Unit,
    openOutput: () -> OutputStream,
) {
    backup()
    try {
        openOutput().use { output -> replacement.inputStream().use { it.copyTo(output) } }
    } catch (failure: Exception) {
        withContext(NonCancellable) {
            runCatching { openOutput().use { output -> original.inputStream().use { it.copyTo(output) } } }
        }
        // The caller retains the backup location even if a broken provider cannot restore.
        throw failure
    }
}
