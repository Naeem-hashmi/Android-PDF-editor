package com.naeemhashmi.pdfeditor

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.naeemhashmi.pdfeditor.ui.LibrarySession
import com.naeemhashmi.pdfeditor.ui.SessionVault
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryKeystoreTest {
    @Test
    fun restoreAndRotateUsingDeviceKeystore() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.noBackupFilesDir, "test-session-fixture")
        fun credentials(name: String, seconds: Int) = JSONObject()
            .put("access_token", name)
            .put("refresh_token", "refresh-$name")
            .put("expires_in", seconds)
        fun freshProcess() = LibrarySession(SessionVault(file)) {
            assertEquals("refresh-test-login", it)
            credentials("test-renewal", 3600)
        }
        try {
            freshProcess().accept(credentials("test-login", 0), 0)
            assertFalse(file.readText().contains("test-login"))
            val restored = freshProcess().apply { restore() }
            assertTrue(restored.signedIn.value)
            assertEquals("test-renewal", restored.authorized { it })
            val reopened = freshProcess().apply { restore() }
            assertEquals("test-renewal", reopened.authorized { it })
            reopened.clear()
            assertFalse(freshProcess().apply { restore() }.signedIn.value)
        } finally {
            file.delete()
        }
    }
}
