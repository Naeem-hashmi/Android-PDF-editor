package com.naeemhashmi.pdfeditor.core.ai

import android.content.Context
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Only model configurations tested with the currently stored key are selectable. No keys stored. */
object RecognitionModels {
    private val json = Json { ignoreUnknownKeys = true }
    private fun history(context: Context) = context.getSharedPreferences("ocr-model-history",Context.MODE_PRIVATE)
    private fun saved(context: Context): List<AiOcrConfig> = runCatching {
        json.decodeFromString(ListSerializer(AiOcrConfig.serializer()),history(context).getString("models","[]")!!)
    }.getOrDefault(emptyList())
    fun usable(context: Context,config: AiOcrConfig): Boolean = runCatching {
        val key = ProviderKeyVault(context).read(config.provider) ?: return false
        OcrModelVerification(context).testedAt(config.provider,config.model,key,config.pagesPerRequest) != null
    }.getOrDefault(false)
    @Synchronized fun record(context: Context,config: AiOcrConfig,key: String) {
        check(OcrModelVerification(context).testedAt(config.provider,config.model,key,config.pagesPerRequest) != null) { "Test this model and batch size with the current API key first." }
        val list = (listOf(config)+saved(context)).distinctBy { Triple(it.provider,it.model,it.pagesPerRequest) }.take(30)
        check(history(context).edit().putString("models",json.encodeToString(ListSerializer(AiOcrConfig.serializer()),list)).commit())
    }
    fun available(context: Context): List<AiOcrConfig> = (listOfNotNull(AiPreferences(context).savedConfig())+saved(context))
        .distinctBy { Triple(it.provider,it.model,it.pagesPerRequest) }.filter { usable(context,it) }
}
