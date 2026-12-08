package com.naeemhashmi.pdfeditor.core.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Keys are encrypted with Android Keystore and excluded from device/cloud backups. */
internal class ProviderKeyVault(context: Context, private val key: () -> SecretKey = ::androidKey) {
    private val directory = File(context.noBackupFilesDir, "provider-keys").apply { mkdirs() }
    fun read(provider: AiProvider): String? {
        val file = File(directory, provider.name)
        if (!file.exists()) return null
        val bytes = file.readBytes()
        require(bytes.size in 29..16_384) { "Stored API key is invalid. Remove it and save it again." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        return cipher.doFinal(bytes, 12, bytes.size - 12).toString(Charsets.UTF_8)
    }
    fun save(provider: AiProvider, value: String) {
        val cleaned = value.trim()
        require(cleaned.length in 1..4096 && cleaned.none { it.isISOControl() || it.isWhitespace() }) { "Enter a valid API key without spaces or line breaks." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val temporary = File.createTempFile("key-", ".tmp", directory)
        try {
            temporary.outputStream().use { it.write(cipher.iv + cipher.doFinal(cleaned.toByteArray(Charsets.UTF_8))); it.fd.sync() }
            check(temporary.renameTo(File(directory, provider.name))) { "Couldn't save the encrypted key." }
        } finally { temporary.delete() }
    }
    fun remove(provider: AiProvider) { check(!File(directory, provider.name).exists() || File(directory, provider.name).delete()) { "Couldn't remove the saved key." } }
}

@Synchronized
private fun androidKey(): SecretKey {
    val alias = "pagewell-provider-keys-v1"
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (store.getKey(alias, null) as? SecretKey)?.let { return it }
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
        init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
    }.generateKey()
}
