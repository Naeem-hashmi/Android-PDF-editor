package com.naeemhashmi.pdfeditor.ui

import java.io.File
import java.io.IOException
import javax.crypto.KeyGenerator
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
class LibrarySessionTest {
    @get:Rule val temp = TemporaryFolder()
    private val key = KeyGenerator.getInstance("AES").generateKey()
    private val file
        get() = File(temp.root, "library-test")

    private fun session(renew: suspend (String) -> JSONObject = { error("Unexpected refresh") }) =
        LibrarySession(SessionVault(file) { key }, renew)

    private fun data(token: String, seconds: Int = 3600) =
        JSONObject()
            .put("access_token", token)
            .put("refresh_token", "refresh-$token")
            .put("expires_in", seconds)

    @Test
    fun restartRestoresEncryptedLoginWithoutCachingAdmin() = runBlocking {
        session().apply {
            accept(data("private-token"), 0)
            admin.value = true
        }
        assertFalse(file.readText().contains("private-token"))
        val restored = session().apply { restore() }
        assertTrue(restored.signedIn.value)
        assertFalse(restored.admin.value)
        assertEquals("private-token", restored.authorized { it })
        restored.clear()
        assertFalse(session().apply { restore() }.signedIn.value)
    }

    @Test
    fun simultaneousExpiryRotatesOnlyOnceAndPersists() = runBlocking {
        var calls = 0
        val s = session {
            assertEquals("refresh-old", it)
            calls++
            delay(20)
            data("fresh")
        }
        s.accept(data("old", 0), 0)
        val results = List(8) { async { s.authorized { it } } }.awaitAll()
        assertEquals(setOf("fresh"), results.toSet())
        assertEquals(1, calls)
        assertEquals("fresh", session().apply { restore() }.authorized { it })
    }

    @Test
    fun rejectedAccessRetriesOnce() = runBlocking {
        val s = session { data("fresh") }
        s.accept(data("old"), 0)
        assertEquals(
            "fresh",
            s.authorized {
                if (it == "old") throw LibraryHttpError(401, "", "expired")
                it
            },
        )
    }

    @Test
    fun networkFailureKeepsLoginAndRevocationClearsIt() = runBlocking {
        val s = session { throw IOException("offline") }
        s.accept(data("old", 0), 0)
        assertTrue(runCatching { s.authorized { it } }.isFailure)
        val next =
            session { throw LibraryHttpError(400, "refresh_token_not_found", "expired") }
                .apply { restore() }
        assertTrue(next.signedIn.value)
        assertTrue(runCatching { next.authorized { it } }.isFailure)
        assertFalse(next.signedIn.value)
        assertFalse(file.exists())
    }

    @Test
    fun logoutWinsAgainstLateRefresh() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val s = session {
            started.complete(Unit)
            release.await()
            data("late")
        }
        s.accept(data("expired", 0), 0)
        val request = async { runCatching { s.authorized { it } } }
        started.await()
        s.clear()
        release.complete(Unit)
        assertTrue(request.await().isFailure)
        assertFalse(file.exists())
    }
}
