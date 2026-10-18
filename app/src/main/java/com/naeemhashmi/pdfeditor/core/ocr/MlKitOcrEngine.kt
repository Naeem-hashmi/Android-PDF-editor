package com.naeemhashmi.pdfeditor.core.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

/** On-device Latin-script OCR with ML Kit's bundled model (no download, no network). */
class MlKitOcrEngine : OcrEngine {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    override suspend fun recognize(page: Bitmap): List<String> {
        val result = recognizer.process(InputImage.fromBitmap(page, 0)).await()
        return result.textBlocks
            .sortedWith(compareBy({ it.boundingBox?.top ?: 0 }, { it.boundingBox?.left ?: 0 }))
            .map { block -> block.lines.joinToString(" ") { it.text.trim() } }
            .filter { it.isNotBlank() }
    }

    override fun close() = recognizer.close()
}
