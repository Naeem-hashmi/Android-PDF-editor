package com.naeemhashmi.pdfeditor.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.core.storage.AppSettings
import com.naeemhashmi.pdfeditor.core.storage.DeviceFiles
import com.naeemhashmi.pdfeditor.ui.common.fileShareIntent
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.annotation.Implements
import org.robolectric.annotation.Implementation
import android.os.Environment

/** Framework compatibility checks, not device/TalkBack certification. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34, 35, 36], shadows = [StorageEnvironmentShadow::class])
class AndroidCompatibilityTest {
    @Test fun storagePermissionRefreshAndMultiFileGrantsWorkAcrossSupportedAndroidVersions() {
        StorageEnvironmentShadow.allowed = false
        assertFalse(DeviceFiles.hasAllFilesAccess)
        StorageEnvironmentShadow.allowed = true
        assertTrue(DeviceFiles.hasAllFilesAccess)
        StorageEnvironmentShadow.allowed = false
        val intent = fileShareIntent(listOf(Uri.parse("content://files/a"), Uri.parse("content://files/b")), listOf("application/pdf"))
        assertEquals(Intent.ACTION_SEND_MULTIPLE, intent.action)
        assertEquals(2, intent.clipData!!.itemCount)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test fun pageSoundPreferenceSurvivesSettingsReload() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = AppSettings(context)
        val original = settings.pageSounds.value
        try {
            settings.setPageSounds(!original)
            assertEquals(!original, AppSettings(context).pageSounds.value)
        } finally { settings.setPageSounds(original) }
    }
}

@Implements(Environment::class)
class StorageEnvironmentShadow : ShadowEnvironment() {
    companion object {
        var allowed = false
        @JvmStatic @Implementation fun isExternalStorageManager(): Boolean = allowed
    }
}
