package com.naeemhashmi.pdfeditor.core.ocr

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * On-device OCR with Tesseract (Apache 2.0). Used for Urdu, which ML Kit does not support.
 * Language models ship inside the APK (assets/tessdata) and are copied out once on first use.
 */
class TesseractOcrEngine(context: Context, private val languages: String) : OcrEngine {

    private val api = TessBaseAPI()

    init {
        val root = File(context.filesDir, "tesseract")
        val tessdata = File(root, "tessdata").apply { mkdirs() }
        for (lang in languages.split('+')) {
            val target = File(tessdata, "$lang.traineddata")
            val assetPath = "tessdata/$lang.traineddata"
            val assetSize = context.assets.openFd(assetPath).use { it.length }
            if (!target.exists() || target.length() != assetSize) {
                context.assets.open(assetPath).use { input -> target.outputStream().use { input.copyTo(it) } }
            }
        }
        check(api.init(root.absolutePath, languages, TessBaseAPI.OEM_LSTM_ONLY)) {
            "Could not start the OCR engine for $languages"
        }
        api.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
    }

    override suspend fun recognize(page: Bitmap): List<String> = withContext(Dispatchers.Default) {
        api.setImage(page)
        val text = api.utF8Text.orEmpty()
        api.clear()
        // Tesseract separates paragraphs with blank lines; wrapped lines with single newlines.
        text.split(Regex("\\n\\s*\\n"))
            .map { para -> para.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ") }
            .filter { it.isNotBlank() }
    }

    override fun close() = api.recycle()
}
