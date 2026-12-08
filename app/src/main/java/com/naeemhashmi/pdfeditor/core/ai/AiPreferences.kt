package com.naeemhashmi.pdfeditor.core.ai

import android.content.Context
import kotlinx.serialization.json.Json

class AiPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("ai-ocr", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    fun savedConfig(): AiOcrConfig? = prefs.getString("config", null)?.let { runCatching { json.decodeFromString<AiOcrConfig>(it) }.getOrNull() }
    fun enabled(): Boolean = prefs.getBoolean("enabled", false)
    fun activeConfig(): AiOcrConfig? = savedConfig().takeIf { enabled() }
    fun save(config: AiOcrConfig, enabled: Boolean) {
        check(prefs.edit().putString("config", json.encodeToString(config)).putBoolean("enabled", enabled).commit()) { "Couldn't save AI OCR settings." }
    }
    fun disable() { check(prefs.edit().putBoolean("enabled", false).commit()) }
}
