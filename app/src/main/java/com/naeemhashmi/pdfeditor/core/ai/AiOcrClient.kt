package com.naeemhashmi.pdfeditor.core.ai

import android.util.Base64
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONObject

internal class AiOcrClient(private val transport: AiTransport = ProviderHttp) {
    private suspend fun request(provider: AiProvider,path: String,key: String,body: String?): String {
        val started = System.currentTimeMillis()
        try {
            val response = transport.request(provider,path,key,body)
            OcrDiagnostics.record(provider,path,"Response received",System.currentTimeMillis()-started,key,response)
            return response
        } catch (failure: Exception) {
            OcrDiagnostics.record(provider,path,if (failure is AiApiException) "HTTP ${failure.status}" else failure.javaClass.simpleName,System.currentTimeMillis()-started,key,failure.message)
            throw failure
        }
    }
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
            val root = JSONObject(request(provider, path, key, null))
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
                val retired = model.optBoolean("deprecated",false) || model.optString("state").uppercase() in setOf("DEPRECATED","DISABLED","SHUTDOWN")
                if (!retired && id.isNotBlank() && id.length <= 200 && isOcrCandidate(provider,id)) models += AiModel(id, model.optString(if (provider == AiProvider.GEMINI) "displayName" else "name").ifBlank { id },model.optInt("outputTokenLimit",0).takeIf { it in 256..262144 })
            }
            token = if (provider == AiProvider.GEMINI) root.optString("nextPageToken").takeIf { it.isNotBlank() } else null
            if (token != null) check(seen.add(token) && seen.size < 20) { "The provider returned invalid model pagination." }
        } while (token != null)
        return models.distinctBy { it.id }.sortedBy { it.label.lowercase() }
    }

    suspend fun keyUsage(provider: AiProvider, key: String): AiKeyUsage? {
        if (provider != AiProvider.OPENROUTER) return null
        val data = JSONObject(request(provider, "/key", key, null)).getJSONObject("data")
        return AiKeyUsage(data.numberOrNull("limit_remaining"), data.numberOrNull("usage"))
    }

    suspend fun recognize(config: AiOcrConfig, key: String, pages: List<AiPageImage>): AiOcrResponse {
        require(pages.size in 1..20 && pages.map { it.number }.distinct().size == pages.size)
        require(pages.all { it.number > 0 && it.jpeg.isNotEmpty() })
        val parts = JSONArray().put(JSONObject().put("text", OCR_PROMPT))
        val content = JSONArray().put(JSONObject().put("type", "text").put("text", OCR_PROMPT))
        for ((offset,page) in pages.withIndex()) {
            val attachment = offset + 1
            val encoded = Base64.encodeToString(page.jpeg, Base64.NO_WRAP)
            parts.put(JSONObject().put("text", "Page $attachment"))
                .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", encoded)))
            content.put(JSONObject().put("type", "text").put("text", "Page $attachment"))
                .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$encoded")))
        }
        val body: JSONObject
        val path: String
        if (config.provider == AiProvider.GEMINI) {
            require(config.model.matches(Regex("models/[A-Za-z0-9._-]+"))) { "Choose a model from Gemini's model list." }
            path = "/${config.model}:generateContent"
            val schema = JSONObject("""{"type":"object","properties":{"pages":{"type":"array","items":{"type":"object","properties":{"number":{"type":"integer"},"text":{"type":"string"}},"required":["number","text"]}}},"required":["pages"]}""")
            schema.getJSONObject("properties").getJSONObject("pages").put("minItems",pages.size).put("maxItems",pages.size)
                .getJSONObject("items").getJSONObject("properties").getJSONObject("number").put("minimum",1).put("maximum",pages.size)
            val generation = JSONObject().put("responseMimeType","application/json").put("responseJsonSchema",schema)
            config.maxOutputTokens?.let { generation.put("maxOutputTokens",it) }
            body = JSONObject().put("generationConfig",generation).put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
        } else {
            path = "/chat/completions"
            body = JSONObject().put("model", config.model).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", content)))
        }
        OcrDiagnostics.record(config.provider,"OCR ${config.model}; pages ${pages.joinToString { it.number.toString() }}","Request prepared; ${pages.sumOf { it.jpeg.size }} JPEG bytes; output limit ${config.maxOutputTokens ?: "provider default"}",0,key)
        val raw = request(config.provider,path,key,body.toString())
        val result = try { JSONObject(raw) } catch (_: org.json.JSONException) { throw AiResponseException("The provider returned invalid JSON. Retry fewer pages or another model.") }
        val text: String
        val input: Long?
        val output: Long?
        if (config.provider == AiProvider.GEMINI) {
            val candidate = result.optJSONArray("candidates")?.optJSONObject(0) ?: throw AiResponseException("Gemini returned no OCR candidate (${result.optJSONObject("promptFeedback")?.optString("blockReason") ?: "no candidate"}). Check diagnostics or try another model.")
            val finish = candidate.optString("finishReason")
            if (finish !in setOf("","STOP")) {
                val safeFinish = finish.takeIf { it in setOf("MAX_TOKENS","SAFETY","RECITATION","OTHER","BLOCKLIST","PROHIBITED_CONTENT","SPII","MALFORMED_FUNCTION_CALL","UNEXPECTED_TOOL_CALL","IMAGE_SAFETY") } ?: "UNKNOWN"
                OcrDiagnostics.record(config.provider,"OCR ${pages.size}-page response","finishReason=$safeFinish; outputTokens=${result.optJSONObject("usageMetadata")?.optLong("candidatesTokenCount",-1)}",0,key)
                throw AiResponseException("Gemini stopped this ${pages.size}-page request: $finish. Reduce batch size or choose a model with a larger output limit. Saved pages are retained.")
            }
            text = candidate.optJSONObject("content")?.optJSONArray("parts").objects().filterNot { it.optBoolean("thought",false) }.joinToString("") { it.optString("text") }
            input = result.optJSONObject("usageMetadata")?.longOrNull("promptTokenCount")
            output = result.optJSONObject("usageMetadata")?.longOrNull("candidatesTokenCount")
        } else {
            val choice = result.optJSONArray("choices")?.optJSONObject(0) ?: throw AiResponseException("The provider returned no OCR result.")
            if (choice.optString("finish_reason") !in setOf("","stop")) throw AiResponseException("The ${pages.size}-page OCR response stopped: ${choice.optString("finish_reason")}. Reduce pages per request or choose a model with a larger output limit.")
            text = choice.optJSONObject("message")?.optString("content").orEmpty()
            input = result.optJSONObject("usage")?.longOrNull("prompt_tokens")
            output = result.optJSONObject("usage")?.longOrNull("completion_tokens")
        }
        return try { AiOcrResponse(parseOcrPages(text,(1..pages.size).toList()).map { result -> result.copy(number = pages[result.number-1].number) }, input, output) }
        catch (failure: Exception) {
            OcrDiagnostics.record(config.provider,"Parse ${pages.size}-page batch",failure.javaClass.simpleName,0,key,failure.message)
            throw AiResponseException(failure.message ?: "Invalid attachment page mapping")
        }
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

/** Discovery is a candidate list, not proof of key access or OCR quality. Tests remain required. */
internal fun isOcrCandidate(provider: AiProvider,id: String): Boolean {
    val name = id.lowercase()
    if (provider == AiProvider.GEMINI && Regex("(?:^|/)gemini-1\\.(?:0|5)(?:-|$)").containsMatchIn(name)) return false
    if (provider == AiProvider.GEMINI) {
        val short = name.removePrefix("models/")
        if (short.startsWith("gemini-2.0-") || short.startsWith("gemini-2.5-pro") || short == "gemini-2.5-flash" || short.startsWith("gemini-2.5-flash-preview")) return false
    }
    return listOf("antigravity","deep-research","computer-use","robotics","lyria","decision-","embedding","text-embedding","imagen","veo-","-tts","native-audio","live-","realtime","transcribe","whisper","dall-e","moderation","audio-preview","gpt-3.","text-davinci","babbage").none { name.contains(it) }
}
