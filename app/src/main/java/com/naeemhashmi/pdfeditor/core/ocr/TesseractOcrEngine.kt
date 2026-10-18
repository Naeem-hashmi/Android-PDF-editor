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
class TesseractOcrEngine(context: Context, languages: String) : OcrEngine {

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
        // Keep spacing between words as printed; helps Urdu, where spaces are irregular.
        api.setVariable("preserve_interword_spaces", "1")
    }

    override suspend fun recognize(page: Bitmap): OcrPage = withContext(Dispatchers.Default) {
        api.setImage(page)
        api.utF8Text // runs recognition
        val paragraphs = mutableListOf<OcrParagraph>()
        var lines = mutableListOf<OcrLine>()
        var words = mutableListOf<OcrWord>()
        val iterator = api.resultIterator
        if (iterator != null) {
            try {
                iterator.begin()
                do {
                    val text = iterator.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD)?.trim().orEmpty()
                    if (iterator.isAtBeginningOf(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE) && words.isNotEmpty()) {
                        lines += OcrLine(words); words = mutableListOf()
                    }
                    if (iterator.isAtBeginningOf(TessBaseAPI.PageIteratorLevel.RIL_PARA) && lines.isNotEmpty()) {
                        paragraphs += OcrParagraph(lines); lines = mutableListOf()
                    }
                    if (text.isNotEmpty()) {
                        val box = iterator.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                        words += OcrWord(text, box, iterator.confidence(TessBaseAPI.PageIteratorLevel.RIL_WORD) / 100f)
                    }
                } while (iterator.next(TessBaseAPI.PageIteratorLevel.RIL_WORD))
            } finally {
                iterator.delete()
            }
        }
        if (words.isNotEmpty()) lines += OcrLine(words)
        if (lines.isNotEmpty()) paragraphs += OcrParagraph(lines)
        api.clear()
        OcrPage(paragraphs, page.width, page.height)
    }

    override fun close() = api.recycle()
}
