package com.naeemhashmi.pdfeditor.core.ocr

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

/** On-device Latin-script OCR with ML Kit's bundled model (no download, no network). */
class MlKitOcrEngine : OcrEngine {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    override suspend fun recognize(page: Bitmap): OcrPage {
        val result = recognizer.process(InputImage.fromBitmap(page, 0)).await()
        val paragraphs = result.textBlocks
            .sortedWith(compareBy({ it.boundingBox?.top ?: 0 }, { it.boundingBox?.left ?: 0 }))
            .map { block ->
                OcrParagraph(
                    block.lines.mapNotNull { line ->
                        val words = line.elements.map { e ->
                            OcrWord(e.text, e.boundingBox ?: Rect(), e.confidence.takeIf { it > 0f } ?: 1f)
                        }
                        if (words.isEmpty()) null else OcrLine(words)
                    },
                )
            }
            .filter { it.lines.isNotEmpty() }
        return OcrPage(paragraphs, page.width, page.height)
    }

    override fun close() = recognizer.close()
}
