package com.naeemhashmi.pdfeditor.core.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

/** Compatibility is observed from a real image request, never inferred from a model's name. */
internal class OcrModelVerification(context: Context) {
    private val prefs = context.getSharedPreferences("ocr-model-tests",Context.MODE_PRIVATE)
    private fun identity(provider: AiProvider, model: String, key: String, pages: Int): String =
        MessageDigest.getInstance("SHA-256").digest("v2\n${provider.name}\n$model\n$key\n$pages".toByteArray()).joinToString("") { "%02x".format(it) }
    fun testedAt(provider: AiProvider, model: String, key: String, pages: Int = 1): Long? = prefs.getLong(identity(provider,model,key,pages),0).takeIf { it > 0 }
    fun record(provider: AiProvider, model: String, key: String, pages: Int = 1) {
        check(prefs.edit().putLong(identity(provider,model,key,pages),System.currentTimeMillis()).commit()) { "Couldn't save the model test result." }
    }
    fun invalidate(provider: AiProvider, model: String, key: String, pages: Int = 1) { prefs.edit().remove(identity(provider,model,key,pages)).apply() }
}

internal suspend fun AiOcrClient.testOcr(config: AiOcrConfig, key: String, pages: Int = 1) {
    val bitmap = Bitmap.createBitmap(960,280,Bitmap.Config.ARGB_8888)
    val bytes = try {
        Canvas(bitmap).apply {
            drawColor(Color.WHITE)
            drawText("PAGEWELL 123",40f,170f,Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 100f; typeface = Typeface.DEFAULT_BOLD })
        }
        ByteArrayOutputStream().use { out -> check(bitmap.compress(Bitmap.CompressFormat.JPEG,95,out)); out.toByteArray() }
    } finally { bitmap.recycle() }
    val response = recognize(config.copy(pagesPerRequest = pages),key,(1..pages).map { AiPageImage(it,bytes) })
    check(response.pages.all { it.text.uppercase().replace(Regex("[^A-Z0-9]"),"") == "PAGEWELL123" }) { "The model didn't recognize the test image correctly. Choose another image-to-text model and test again." }
}
