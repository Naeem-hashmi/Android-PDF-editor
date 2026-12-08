package com.naeemhashmi.pdfeditor.core.update

import com.naeemhashmi.pdfeditor.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.Test

class ApkUpdateTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun cachedFileMustStillMatchTheDownloadChecksum() {
        val file = temp.newFile("update.apk")
        val sha = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        file.writeText("abc")
        verifyDownloadChecksum(file, sha)
        file.writeText("changed")
        assertThrows(IllegalArgumentException::class.java) { verifyDownloadChecksum(file, sha) }
    }

    @Test fun downloadProgressShowsRemainingBytesAndEstimatedTime() {
        val progress = DownloadProgress(2_000_000, 10_000_000, 2000)
        assertEquals(20, progress.percent)
        assertEquals(8_000_000L, progress.remainingBytes)
        assertEquals(8L, progress.etaSeconds)
        assertEquals("2.0 MB", updateMegabytes(progress.downloadedBytes))
        assertNull(DownloadProgress(100, null, 2000).etaSeconds)
        assertNull(DownloadProgress(100, 1000, 500).etaSeconds)
        assertEquals(0L, DownloadProgress(1100, 1000, 2000).remainingBytes)
    }

    private fun manifest(version: Int = 12, tag: String = "v0.12.0", hash: String = "a".repeat(64)) =
        """{"versionCode":$version,"versionName":"0.12.0","tag":"$tag","sha256":"$hash"}"""

    @Test fun acceptsNewerVersionAndUsesTheProjectReleaseAsset() {
        val release = checkNotNull(newerApkRelease(manifest(), 11))
        assertEquals(12L, release.versionCode)
        assertEquals(
            "https://github.com/${BuildConfig.GITHUB_UPDATES_REPOSITORY}/releases/download/v0.12.0/pagewell-universal.apk",
            release.apkUrl,
        )
    }

    @Test fun deviceAbiSelectionRespectsPreferenceAndFallsBackForUnknownDevices() {
        assertEquals("arm64-v8a", preferredApkAbi(listOf("arm64-v8a", "armeabi-v7a")))
        assertEquals("armeabi-v7a", preferredApkAbi(listOf("armeabi-v7a")))
        assertNull(preferredApkAbi(listOf("unsupported")))
    }

    @Test fun abiManifestsMustMatchTheCanonicalReleaseAndExpectedFileName() {
        val canonical = checkNotNull(newerApkRelease(manifest(), 11))
        val arm64 = canonical.copy(apkName = "pagewell-arm64-v8a.apk", sha256 = "b".repeat(64))
        assertEquals(arm64, matchingAbiRelease(canonical, arm64, "arm64-v8a"))
        assertEquals(canonical, matchingAbiRelease(canonical, arm64.copy(versionCode = 13), "arm64-v8a"))
        assertEquals(canonical, matchingAbiRelease(canonical, arm64.copy(tag = "v-other"), "arm64-v8a"))
        assertEquals(canonical, matchingAbiRelease(canonical, arm64, "x86_64"))
        assertThrows(IllegalArgumentException::class.java) { canonical.copy(apkName = "../other.apk") }
    }

    @Test fun ignoresSameVersionAndDowngrades() {
        assertNull(newerApkRelease(manifest(), 12))
        assertNull(newerApkRelease(manifest(), 13))
    }

    @Test fun releaseNotesAreOptionalAndReadFromTheManifest() {
        assertEquals("", newerApkRelease(manifest(), 11)?.notes)
        val withNotes = manifest().dropLast(1) + ""","notes":"Read paragraph by paragraph"}"""
        assertEquals("Read paragraph by paragraph", newerApkRelease(withNotes, 11)?.notes)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnboundedReleaseNotes() {
        val withNotes = manifest().dropLast(1) + ""","notes":"${"a".repeat(3001)}"}"""
        newerApkRelease(withNotes, 11)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsAssetPathTraversal() {
        newerApkRelease(manifest(tag = "../other"), 11)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidChecksum() {
        newerApkRelease(manifest(hash = "a".repeat(63)), 11)
    }
}
