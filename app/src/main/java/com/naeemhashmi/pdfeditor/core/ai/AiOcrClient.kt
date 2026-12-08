package com.naeemhashmi.pdfeditor.core.ai

import android.util.Base64
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONObject

internal class AiOcrClient(private val transport: AiTransport = ProviderHttp) {
    suspend fun models(provider: AiProvider, key: String): List<AiModel> {
        val models = mutableListOf<AiModel>()
        var token: String? = null
        val seen = mutableSetOf<String>()
        do {
            val path = when (provider) {
                AiProvider.GEMINI -> "/models?pageSize=1000" + (token?.let { "&pageToken=" + URLEncoder.encode(it, "UTF-8") } ?: "")
                AiProvider.OPENROUTER -> "/models/user"
                AiProvider.OPENAI -> "/models"
            }
            val root = JSONObject(transport.request(provider, path, key, null))
            val list = root.optJSONArray(if (provider == AiProvider.GEMINI) "models" else "data") ?: throw java.io.IOException("The provider did not return a model list.")
            for (i in 0 until list.length()) {
                val model = list.getJSONObject(i)
                if (provider == AiProvider.GEMINI && !model.optJSONArray("supportedGenerationMethods").strings().contains("generateContent")) continue
                if (provider == AiProvider.OPENROUTER) {
                    val architecture = model.optJSONObject("architecture")
                    if (!architecture?.optJSONArray("input_modalities").strings().contains("image") || !architecture?.optJSONArray("output_modalities").strings().contains("text")) continue
                    val expiry = model.optString("expiration_date").takeIf { it.isNotBlank() && it != "null" }
                    if (expiry != null && runCatching { java.time.LocalDate.parse(expiry.take(10)).isBefore(java.time.LocalDate.now(java.time.ZoneOffset.UTC)) }.getOrDefault(false)) continue
                }
                val id = model.optString(if (provider == AiProvider.GEMINI) "name" else "id")
                if (id.isNotBlank() && id.length <= 200) models += AiModel(id, model.optString(if (provider == AiProvider.GEMINI) "displayName" else "name").ifBlank { id })
            }
            token = if (provider == AiProvider.GEMINI) root.optString("nextPageToken").takeIf { it.isNotBlank() } else null
            if (token != null) check(seen.add(token) && seen.size < 20) { "The provider returned invalid model pagination." }
        } while (token != null)
        return models.distinctBy { it.id }.sortedBy { it.label.lowercase() }
    }

    suspend fun keyUsage(provider: AiProvider, key: String): AiKeyUsage? {
        if (provider != AiProvider.OPENROUTER) return null
        val data = JSONObject(transport.request(provider, "/key", key, null)).getJSONObject("data")
        return AiKeyUsage(data.numberOrNull("limit_remaining"), data.numberOrNull("usage"))
    }

    suspend fun recognize(config: AiOcrConfig, key: String, pages: List<AiPageImage>): AiOcrResponse {
        require(pages.size in 1..20 && pages.map { it.number }.distinct().size == pages.size)
        require(pages.all { it.number > 0 && it.jpeg.isNotEmpty() })
        val parts = JSONArray().put(JSONObject().put("text", OCR_PROMPT))
        val content = JSONArray().put(JSONObject().put("type", "text").put("text", OCR_PROMPT))
        for (page in pages) {
            val encoded = Base64.encodeToString(page.jpeg, Base64.NO_WRAP)
            parts.put(JSONObject().put("text", "Page ${page.number}"))
                .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", encoded)))
            content.put(JSONObject().put("type", "text").put("text", "Page ${page.number}"))
                .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$encoded")))
        }
        val body: JSONObject
        val path: String
        if (config.provider == AiProvider.GEMINI) {
            require(config.model.matches(Regex("models/[A-Za-z0-9._-]+"))) { "Choose a model from Gemini's model list." }
            path = "/${config.model}:generateContent"
            body = JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
        } else {
            path = "/chat/completions"
            body = JSONObject().put("model", config.model).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", content)))
        }
        val result = JSONObject(transport.request(config.provider, path, key, body.toString()))
        val text: String
        val input: Long?
        val output: Long?
        if (config.provider == AiProvider.GEMINI) {
            val candidate = result.optJSONArray("candidates")?.optJSONObject(0) ?: throw AiResponseException("The provider returned no OCR text. The page may have been blocked; try another model.")
            check(candidate.optString("finishReason") in setOf("", "STOP")) { "The OCR response was incomplete or blocked. Retry fewer pages with an image-capable model." }
            text = candidate.optJSONObject("content")?.optJSONArray("parts").objects().joinToString("") { it.optString("text") }
            input = result.optJSONObject("usageMetadata")?.longOrNull("promptTokenCount")
            output = result.optJSONObject("usageMetadata")?.longOrNull("candidatesTokenCount")
        } else {
            val choice = result.optJSONArray("choices")?.optJSONObject(0) ?: throw AiResponseException("The provider returned no OCR result.")
            check(choice.optString("finish_reason") in setOf("", "stop")) { "The OCR response was incomplete or blocked. Reduce pages per request." }
            text = choice.optJSONObject("message")?.optString("content").orEmpty()
            input = result.optJSONObject("usage")?.longOrNull("prompt_tokens")
            output = result.optJSONObject("usage")?.longOrNull("completion_tokens")
        }
        return AiOcrResponse(parseOcrPages(text, pages.map { it.number }), input, output)
    }
}

internal fun parseOcrPages(text: String, expected: List<Int>): List<AiPageText> {
    val clean = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
    val array = try { JSONObject(clean).getJSONArray("pages") } catch (_: Exception) {
        throw AiResponseException("The provider did not return valid page text. Completed pages are retained; retry this page or another model.")
    }
    val pages = array.objects().map { page ->
        require(page.has("number") && page.has("text") && page.get("text") is String) { "The provider omitted a page number or text." }
        val number = page.get("number")
        require(number is Number && number.toDouble() == number.toInt().toDouble()) { "The provider returned a non-integer page number." }
        AiPageText(number.toInt(), page.getString("text"))
    }
    require(pages.map { it.number }.sorted() == expected.sorted()) { "The provider omitted, duplicated or misnumbered pages. Retry a smaller batch." }
    require(pages.sumOf { it.text.length.toLong() } <= 8 * 1024 * 1024) { "The OCR response is too large." }
    return pages.sortedBy { it.number }
}
private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }
private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }
private fun JSONObject.numberOrNull(name: String): Double? = (opt(name) as? Number)?.toDouble()?.takeIf { it.isFinite() }
private fun JSONObject.longOrNull(name: String): Long? = (opt(name) as? Number)?.toLong()?.takeIf { it >= 0 }
