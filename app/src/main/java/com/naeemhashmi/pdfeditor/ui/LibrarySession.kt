package com.naeemhashmi.pdfeditor.ui

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.IOException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

internal class SessionVault(
    private val file: File,
    private val key: () -> SecretKey = ::sessionKey,
) {
    fun read(): JSONObject? {
        if (!file.exists()) return null
        val bytes = file.readBytes()
        require(bytes.size in 29..65536)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
        cipher.updateAAD(file.name.toByteArray())
        return JSONObject(cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString())
    }

    fun save(data: JSONObject) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(file.name.toByteArray())
        val tmp = File.createTempFile("session-", ".tmp", file.parentFile)
        try {
            tmp.outputStream().use {
                it.write(cipher.iv + cipher.doFinal(data.toString().toByteArray()))
                it.fd.sync()
            }
            check(tmp.renameTo(file))
        } finally {
            tmp.delete()
        }
    }

    fun clear() {
        check(!file.exists() || file.delete())
    }
}

@Synchronized
private fun sessionKey(): SecretKey {
    val alias = "pagewell-library-session-v1"
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (store.getKey(alias, null) as? SecretKey)?.let {
        return it
    }
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        .apply {
            init(
                KeyGenParameterSpec.Builder(
                        alias,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
        }
        .generateKey()
}

internal class LibraryHttpError(val status: Int, val code: String, message: String) :
    IOException(message)

internal class LibrarySession(
    private val vault: SessionVault,
    private val renew: suspend (String) -> JSONObject,
) {
    val signedIn = MutableStateFlow(false)
    val admin = MutableStateFlow(false)
    val message = MutableStateFlow("")
    private val refreshLock = Mutex()
    private var restored = false

    private class Credentials(val access: String, val refresh: String, val expires: Long)

    @Volatile private var current: Credentials? = null
    @Volatile
    var generation = 0L
        private set

    private fun parse(data: JSONObject): Credentials {
        val access = data.getString("access_token")
        val refresh = data.getString("refresh_token")
        require(access.isNotBlank() && refresh.isNotBlank())
        return Credentials(
            access,
            refresh,
            data.optLong(
                "expires_at",
                System.currentTimeMillis() / 1000 + data.optLong("expires_in", 0),
            ),
        )
    }

    @Synchronized
    fun restore() {
        if (restored) return
        restored = true
        try {
            current = vault.read()?.let(::parse)
            signedIn.value = current != null
        } catch (_: Exception) {
            message.value = "Could not unlock the saved account. Sign in again."
        }
    }

    @Synchronized
    fun accept(data: JSONObject, expected: Long) {
        if (expected != generation) return
        save(parse(data))
        generation++
        admin.value = false
        signedIn.value = true
    }

    private fun save(next: Credentials) {
        vault.save(
            JSONObject()
                .put("access_token", next.access)
                .put("refresh_token", next.refresh)
                .put("expires_at", next.expires)
        )
        current = next
        restored = true
        message.value = ""
    }

    @Synchronized
    fun clear(): String? {
        val old = current
        generation++
        restored = true
        current = null
        signedIn.value = false
        admin.value = false
        message.value =
            if (runCatching { vault.clear() }.isSuccess) ""
            else "Could not remove the saved session. Clear app storage before sharing this device."
        return old?.access
    }

    // A Supabase refresh token rotates. Never use it twice for concurrent page requests.
    private suspend fun refresh(old: Credentials): Credentials =
        refreshLock.withLock {
            val active = current ?: throw IOException("Sign in again.")
            if (active !== old) return@withLock active
            withContext(Dispatchers.IO + NonCancellable) {
                val next =
                    try {
                        parse(renew(old.refresh))
                    } catch (e: LibraryHttpError) {
                        synchronized(this@LibrarySession) {
                            if (
                                current === old &&
                                    e.code in
                                        setOf(
                                            "refresh_token_not_found",
                                            "refresh_token_already_used",
                                            "session_not_found",
                                            "session_expired",
                                            "user_not_found",
                                            "user_banned",
                                            "invalid_grant",
                                        )
                            ) {
                                clear()
                                message.value = "Your session ended. Sign in again."
                            }
                        }
                        throw e
                    }
                synchronized(this@LibrarySession) {
                    if (current !== old) throw IOException("Account changed.")
                    save(next)
                }
                next
            }
        }

    suspend fun <T> authorized(call: suspend (String?) -> T): T {
        val epoch = generation
        val old = current ?: return call(null)
        val active =
            if (old.expires <= System.currentTimeMillis() / 1000 + 60) refresh(old) else old
        if (epoch != generation) throw IOException("Account changed.")
        return try {
            call(active.access)
        } catch (e: LibraryHttpError) {
            if (e.status != 401 || active !== old || epoch != generation) throw e
            val next = refresh(active)
            if (epoch != generation) throw IOException("Account changed.")
            call(next.access)
        }
    }
}
