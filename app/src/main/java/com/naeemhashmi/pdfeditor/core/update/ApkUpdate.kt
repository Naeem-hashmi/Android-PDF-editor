package com.naeemhashmi.pdfeditor.core.update

import android.os.Build
import kotlinx.coroutines.CancellationException
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import com.naeemhashmi.pdfeditor.BuildConfig
import java.io.File
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val releaseBase get() = "https://github.com/${BuildConfig.GITHUB_UPDATES_REPOSITORY}/releases"
private const val APK_LIMIT = 250L * 1024 * 1024

@Serializable
internal data class ApkRelease(
    val versionCode: Long,
    val versionName: String,
    val tag: String,
    val sha256: String,
    val notes: String = "",
    val apkName: String = "pagewell-universal.apk",
    val sizeBytes: Long? = null,
) {
    init {
        require(versionCode > 0 && versionName.isNotBlank() && versionName.length <= 40)
        require(tag.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,99}")) && !tag.contains(".."))
        require(sha256.matches(Regex("[a-fA-F0-9]{64}")))
        require(notes.length <= 3000)
        require(apkName in (APK_ABIS.map { "pagewell-$it.apk" } + "pagewell-universal.apk"))
    }

    val apkUrl: String get() = "$releaseBase/download/$tag/$apkName"
}

internal fun newerApkRelease(json: String, installedVersion: Long): ApkRelease? =
    Json.decodeFromString<ApkRelease>(json).takeIf { it.versionCode > installedVersion }

internal val APK_ABIS = setOf("arm64-v8a", "armeabi-v7a", "x86_64")

internal fun preferredApkAbi(abis: List<String>): String? = abis.firstOrNull { it in APK_ABIS }

internal fun matchingAbiRelease(canonical: ApkRelease, candidate: ApkRelease, abi: String): ApkRelease =
    candidate.takeIf {
        it.tag == canonical.tag && it.versionCode == canonical.versionCode &&
            it.versionName == canonical.versionName && it.apkName == "pagewell-$abi.apk" && abi in APK_ABIS
    } ?: canonical

internal suspend fun checkForApkUpdate(installedVersion: Long): ApkRelease? = withContext(Dispatchers.IO) {
    val release = readReleaseManifest("$releaseBase/latest/download/pagewell-update.json", installedVersion)
        ?: return@withContext null
    val abi = preferredApkAbi(Build.SUPPORTED_ABIS.toList())
    val selected = if (abi == null) release else try {
        val candidate = readReleaseManifest("$releaseBase/download/${release.tag}/pagewell-update-$abi.json", installedVersion)
        candidate?.let { matchingAbiRelease(release, it, abi) } ?: release
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        // Older releases contain only the universal APK and its original manifest.
        release
    }
    val size = runCatching { openReleaseFile(selected.apkUrl, method = "HEAD") { _, length -> length.takeIf { it > 0 } } }.getOrNull()
    selected.copy(sizeBytes = size)
}

internal data class DownloadProgress(val downloadedBytes: Long, val totalBytes: Long?, val elapsedMillis: Long) {
    val remainingBytes: Long? get() = totalBytes?.let { (it - downloadedBytes).coerceAtLeast(0) }
    val percent: Int? get() = totalBytes?.takeIf { it > 0 }?.let { (downloadedBytes * 100 / it).toInt().coerceIn(0, 100) }
    val etaSeconds: Long? get() = if (elapsedMillis < 1000 || downloadedBytes <= 0) null
        else remainingBytes?.let { (it.toDouble() / downloadedBytes * elapsedMillis / 1000).toLong() }
}

internal fun updateMegabytes(bytes: Long): String = String.format(java.util.Locale.US, "%.1f MB", bytes / 1_000_000.0)

private fun readReleaseManifest(address: String, installedVersion: Long): ApkRelease? =
    openReleaseFile(address) { input, _ ->
        val bytes = ByteArray(16_385)
        var size = 0
        while (size < bytes.size) {
            val count = input.read(bytes, size, bytes.size - size)
            if (count < 0) break
            size += count
        }
        require(size < bytes.size)
        newerApkRelease(bytes.decodeToString(endIndex = size), installedVersion)
    }

@Suppress("DEPRECATION")
internal suspend fun downloadVerifiedApk(
    context: Context,
    release: ApkRelease,
    onProgress: (DownloadProgress) -> Unit = {},
): File =
    withContext(Dispatchers.IO) {
        val packages = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val installed = packages.getPackageInfo(context.packageName, flags)
        require(release.versionCode > installed.longVersionCode)
        val directory = File(context.cacheDir, "app-updates").apply { mkdirs() }
        val ready = File(directory, "pagewell-${release.versionCode}-${release.sha256.lowercase()}.apk")
        if (ready.isFile && runCatching { verifyApk(ready, installed, release, packages) }.isSuccess) {
            return@withContext ready
        }
        val partial = File.createTempFile("pagewell-", ".apk", directory)
        try {
            openReleaseFile(release.apkUrl) { input, expectedSize ->
                require(expectedSize <= APK_LIMIT) { "The update exceeds the download size limit." }
                partial.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var size = 0L
                    val started = System.nanoTime()
                    var lastReport = 0L
                    while (true) {
                        ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        size += read
                        require(size <= APK_LIMIT) { "The update exceeds the download size limit." }
                        output.write(buffer, 0, read)
                        val elapsed = (System.nanoTime() - started) / 1_000_000
                        if (elapsed - lastReport >= 250 || size == expectedSize) {
                            lastReport = elapsed
                            onProgress(DownloadProgress(size, expectedSize.takeIf { it > 0 } ?: release.sizeBytes, elapsed))
                        }
                    }
                    require(expectedSize <= 0 || size == expectedSize) { "The download was incomplete." }
                }
            }
            verifyApk(partial, installed, release, packages)
            ensureActive()
            check(partial.renameTo(ready)) { "The verified update could not be saved." }
            ready
        } finally {
            partial.delete()
        }
    }

internal suspend fun cleanApkUpdateCache(context: Context, installedVersion: Long) = withContext(Dispatchers.IO) {
    val verifiedName = Regex("pagewell-(\\d+)-[a-f0-9]{64}\\.apk")
    val staleBefore = System.currentTimeMillis() - 86_400_000L
    File(context.cacheDir, "app-updates").listFiles()?.forEach { file ->
        val version = verifiedName.matchEntire(file.name)?.groupValues?.get(1)?.toLongOrNull()
        if ((version != null && version <= installedVersion) ||
            (file.name.startsWith("pagewell-") && file.lastModified() < staleBefore)
        ) file.delete()
    }
}

internal fun verifyDownloadChecksum(file: File, expected: String) {
    require(file.length() in 1..APK_LIMIT) { "The update file has an invalid size." }
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            digest.update(buffer, 0, count)
        }
    }
    val hash = digest.digest().joinToString("") { "%02x".format(it) }
    require(hash.equals(expected, ignoreCase = true)) { "The update checksum did not match." }
}

@Suppress("DEPRECATION")
private fun verifyApk(file: File, installed: PackageInfo, release: ApkRelease, packages: PackageManager) {
    verifyDownloadChecksum(file, release.sha256)
    val apk = requireNotNull(packages.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES)) {
        "The update is not a valid APK."
    }
    require(apk.packageName == installed.packageName && apk.longVersionCode == release.versionCode) {
        "The update does not match this installation."
    }
    val installedSigners = installed.signers()
    require(installedSigners.isNotEmpty() && apk.signers() == installedSigners) {
        "The update was signed with a different key."
    }
}

private fun PackageInfo.signers() = signingInfo?.apkContentsSigners?.toSet().orEmpty()

private fun <T> openReleaseFile(address: String, method: String = "GET", read: (InputStream, Long) -> T): T {
    var url = URL(address)
    repeat(6) {
        require(url.protocol == "https" && url.userInfo == null)
        val connection = (url.openConnection() as HttpsURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 20_000
        }
        try {
            when (val status = connection.responseCode) {
                200 -> return connection.inputStream.use { read(it, connection.contentLengthLong) }
                301, 302, 303, 307, 308 -> url = URL(url, checkNotNull(connection.getHeaderField("Location")))
                else -> error("The release server returned HTTP $status.")
            }
        } finally {
            connection.disconnect()
        }
    }
    error("The release server redirected too many times.")
}

internal fun DownloadProgress.compactAmount(): String = if (totalBytes != null) "${String.format(java.util.Locale.US,"%.1f",downloadedBytes / 1_000_000.0)} / ${updateMegabytes(totalBytes)}" else updateMegabytes(downloadedBytes)
internal fun DownloadProgress.compactEta(): String = etaSeconds?.let { if (it < 60) "${it}s" else "${it / 60}m ${it % 60}s" } ?: "Estimating…"
internal fun DownloadProgress.accessibleSummary(): String = "${updateMegabytes(downloadedBytes)} downloaded" +
    (totalBytes?.let { " of ${updateMegabytes(it)}" } ?: "") + (remainingBytes?.let { ", ${updateMegabytes(it)} remaining" } ?: "") +
    (etaSeconds?.let { ", about ${it / 60} minutes ${it % 60} seconds remaining" } ?: ", estimating time remaining")
