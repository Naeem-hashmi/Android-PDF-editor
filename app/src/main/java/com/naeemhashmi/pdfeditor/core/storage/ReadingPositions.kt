package com.naeemhashmi.pdfeditor.core.storage

import android.content.Context
import org.json.JSONObject
import java.security.MessageDigest

internal data class ReadingLocation(val index: Int = 0,val offset: Int = 0)
/** Local hashed identities; each document keeps its location until app data is cleared. */
internal class ReadingPositions(context: Context) {
    private val prefs = context.getSharedPreferences("reading-positions",Context.MODE_PRIVATE)
    private fun key(identity: String) = MessageDigest.getInstance("SHA-256").digest(identity.toByteArray()).joinToString("") { "%02x".format(it) }
    fun read(identity: String,total: Int = Int.MAX_VALUE): ReadingLocation = runCatching {
        val value = JSONObject(prefs.getString(key(identity),null) ?: return ReadingLocation())
        ReadingLocation(value.optInt("index").coerceIn(0,(total-1).coerceAtLeast(0)),value.optInt("offset").coerceIn(0,10_000_000))
    }.getOrDefault(ReadingLocation())
    fun save(identity: String,index: Int,offset: Int = 0) = synchronized(lock) {
        val edit = prefs.edit().putString(key(identity),JSONObject().put("index",index.coerceAtLeast(0)).put("offset",offset.coerceIn(0,10_000_000)).put("updated",System.currentTimeMillis()).toString())
        edit.apply()
    }
    fun remove(identity: String) { prefs.edit().remove(key(identity)).apply() }
    fun forgetFile(uri: String) {
        remove("pdf:$uri")
        ReadingMode.entries.forEach { remove("document:$uri:${it.name}") }
    }
    companion object { private val lock = Any() }
}
