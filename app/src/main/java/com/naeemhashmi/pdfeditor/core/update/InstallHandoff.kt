package com.naeemhashmi.pdfeditor.core.update

import android.content.Context

/** One automatic foreground handoff per verified download, including Activity recreation. */
internal class InstallHandoff(context: Context) {
    private val preferences = context.getSharedPreferences("installer-handoffs",Context.MODE_PRIVATE)
    @Synchronized fun claim(downloadId: String): Boolean {
        val used = preferences.getStringSet("opened",emptySet()).orEmpty()
        if (downloadId in used) return false
        check(preferences.edit().putStringSet("opened",(used.toList().takeLast(7)+downloadId).toSet()).commit()) { "Couldn't record the installer handoff." }
        return true
    }
}
