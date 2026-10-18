package com.naeemhashmi.pdfeditor

import android.app.Application
import com.naeemhashmi.pdfeditor.core.files.FileStore
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class PdfEditorApp : Application() {
    lateinit var fileStore: FileStore
        private set

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        fileStore = FileStore(this)
        fileStore.cleanUpOldFiles()
    }
}
