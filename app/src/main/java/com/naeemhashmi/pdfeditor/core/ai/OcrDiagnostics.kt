package com.naeemhashmi.pdfeditor.core.ai

import android.content.Context
import java.io.File
import org.json.JSONObject

/** Opt-in local diagnostics. No request images, headers or credentials are persisted. */
internal object OcrDiagnostics {
    private var context: Context? = null
    @Synchronized fun initialize(value: Context) { context = value.applicationContext }
    private val preferences get() = context?.getSharedPreferences("ocr-diagnostics",Context.MODE_PRIVATE)
    fun enabled() = preferences?.getBoolean("enabled",false) == true
    fun rawResponses() = enabled() && preferences?.getBoolean("responses",false) == true
    fun setEnabled(value: Boolean) { preferences?.edit()?.putBoolean("enabled",value)?.apply(); if (!value) setRawResponses(false) }
    fun setRawResponses(value: Boolean) { preferences?.edit()?.putBoolean("responses",value)?.apply() }
    private fun file(): File? = context?.let { File(it.noBackupFilesDir,"ocr-diagnostics.jsonl") }
    internal fun redact(value: String,key: String): String = value.let { if (key.isNotEmpty()) it.replace(key,"[REDACTED]") else it }
        .replace(Regex("data:image/[^;]+;base64,[A-Za-z0-9+/=]+"),"[IMAGE OMITTED]")
        .replace(Regex("(?i)(Bearer\\s+)[^\\s\"']+"),"$1[REDACTED]")
        .replace(Regex("(?i)((?:api[_-]?key|x-goog-api-key)\\s*[\"']?\\s*[:=]\\s*[\"']?)[^\\s\"'&,}]+"),"$1[REDACTED]")
    @Synchronized fun record(provider: AiProvider?,operation: String,status: String,elapsed: Long,key: String,response: String? = null) {
        if (!enabled()) return
        runCatching {
            val target = file() ?: return
            target.parentFile?.mkdirs()
            val entry = JSONObject().put("time",java.time.Instant.now().toString()).put("provider",provider?.label ?: "Pagewell")
                .put("operation",redact(operation,key).take(300)).put("status",redact(status,key).take(1000)).put("elapsedMs",elapsed)
            if (rawResponses() && response != null) {
                val safe = redact(response,key)
                entry.put("response",safe.take(24_000)).put("responseTruncated",safe.length > 24_000)
            }
            // Bound to at most 64 recent entries and roughly 256 KB, never an unbounded page archive.
            val rows = if (target.exists()) target.readLines().takeLast(63).toMutableList() else mutableListOf()
            rows += entry.toString()
            while (rows.size > 1 && rows.sumOf { it.toByteArray(Charsets.UTF_8).size } + rows.size - 1 > 256_000) rows.removeAt(0)
            val temp = File(target.parentFile,"ocr-diagnostics.tmp")
            try { temp.writeText(rows.joinToString("\n")); check(temp.renameTo(target)) } finally { temp.delete() }
        }
    }
    @Synchronized fun text(): String = file()?.takeIf { it.exists() }?.readText().orEmpty()
    @Synchronized fun clear() { file()?.let { it.delete();File(it.parentFile,"ocr-diagnostics.tmp").delete() } }
}
