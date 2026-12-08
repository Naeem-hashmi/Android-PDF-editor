package com.naeemhashmi.pdfeditor.core.ai

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import java.io.File
import javax.crypto.KeyGenerator
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProviderKeyVaultTest {
    @Test fun encryptedKeysRoundTripRejectTamperingAndCanBeRemoved() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val vault = ProviderKeyVault(context) { key }
        vault.save(AiProvider.GEMINI, "private-example-key")
        assertEquals("private-example-key", vault.read(AiProvider.GEMINI))
        val stored = File(context.noBackupFilesDir, "provider-keys/GEMINI")
        assertFalse(stored.readText().contains("private-example-key"))
        val bytes = stored.readBytes(); bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte(); stored.writeBytes(bytes)
        assertThrows(Exception::class.java) { vault.read(AiProvider.GEMINI) }
        vault.remove(AiProvider.GEMINI)
        assertNull(vault.read(AiProvider.GEMINI))
    }
    @Test fun invalidKeysNeverReplaceAnExistingKey() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val vault = ProviderKeyVault(context) { key }
        vault.save(AiProvider.OPENAI, "existing-key")
        assertThrows(IllegalArgumentException::class.java) { vault.save(AiProvider.OPENAI, "key\nheader") }
        assertEquals("existing-key", vault.read(AiProvider.OPENAI))
        vault.remove(AiProvider.OPENAI)
    }
}
