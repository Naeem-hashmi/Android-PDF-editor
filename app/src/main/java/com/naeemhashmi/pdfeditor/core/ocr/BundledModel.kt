package com.naeemhashmi.pdfeditor.core.ocr

import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** Asset streams support compressed APK entries. Publish a complete, verified model atomically. */
@Synchronized
internal fun materializeBundledModel(target: File, openAsset: () -> InputStream): File {
    val expected = modelChecksum(openAsset())
    if (target.isFile && modelChecksum(target.inputStream()).contentEquals(expected)) return target
    val parent = requireNotNull(target.parentFile)
    check(parent.isDirectory || parent.mkdirs()) { "Couldn't create the OCR model directory." }
    val temporary = File.createTempFile("ocr-model-", ".tmp", parent)
    try {
        openAsset().use { input -> temporary.outputStream().buffered().use { input.copyTo(it) } }
        check(temporary.length() > 0 && modelChecksum(temporary.inputStream()).contentEquals(expected)) {
            "The bundled OCR model could not be copied correctly."
        }
        Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        return target
    } finally {
        temporary.delete()
    }
}

private fun modelChecksum(input: InputStream): ByteArray = input.use {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val size = it.read(buffer)
        if (size < 0) break
        digest.update(buffer, 0, size)
    }
    digest.digest()
}
