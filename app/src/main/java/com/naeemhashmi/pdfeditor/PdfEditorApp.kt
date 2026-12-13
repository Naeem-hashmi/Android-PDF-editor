package com.naeemhashmi.pdfeditor

import android.app.Application
import com.naeemhashmi.pdfeditor.core.storage.AppSettings
import com.naeemhashmi.pdfeditor.core.storage.FileStore
import com.naeemhashmi.pdfeditor.core.storage.OutputStore
import com.naeemhashmi.pdfeditor.core.storage.RecentFiles
import com.naeemhashmi.pdfeditor.core.tasks.TaskManager
import com.naeemhashmi.pdfeditor.core.tasks.TaskNotifications
import com.naeemhashmi.pdfeditor.core.tasks.TaskRepository
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PdfEditorApp : Application() {
    lateinit var fileStore: FileStore
        private set
    lateinit var outputStore: OutputStore
        private set
    lateinit var settings: AppSettings
        private set
    lateinit var recentFiles: RecentFiles
        private set
    lateinit var tasks: TaskManager
        private set

    lateinit var notes: com.naeemhashmi.pdfeditor.core.notes.NotesRepository
        private set

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        com.naeemhashmi.pdfeditor.ui.LibraryApi.initialize(this, appScope)
        com.naeemhashmi.pdfeditor.core.ai.OcrDiagnostics.initialize(this)
        PDFBoxResourceLoader.init(applicationContext)
        fileStore = FileStore(this)
        outputStore = OutputStore(this, getString(R.string.app_name))
        settings = AppSettings(this)
        recentFiles = RecentFiles(this)
        notes = com.naeemhashmi.pdfeditor.core.notes.NotesRepository(java.io.File(filesDir,"notes"))
        appScope.launch { notes.reload() }
        tasks = TaskManager(this, TaskRepository(this))
        TaskNotifications.createChannels(this)
        fileStore.cleanUpOldFiles()
        appScope.launch { runCatching { tasks.reconcile() } }
    }
}
