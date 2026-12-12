package com.naeemhashmi.pdfeditor.core.notes

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.core.update.InstallHandoff
import com.naeemhashmi.pdfeditor.ui.components.horizontalDestination
import com.naeemhashmi.pdfeditor.ui.update.releaseNoteItems
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WorkspaceCoreTest {
    @get:Rule val folder = TemporaryFolder()
    @Test fun notesPersistUnicodeOriginAndEditsWithoutTouchingTheDocument() {
        val original = folder.newFile("document.txt").apply { writeText("Original document") }
        val root = folder.newFolder("notes")
        val repo = NotesRepository(root)
        val note = DocumentNote(title = "Urdu notes",body = "پہلا نوٹ 📖\nSecond line",origin = NoteOrigin("document.txt",original.toURI().toString(),page = 8))
        repo.save(note)
        val reopened = NotesRepository(root);reopened.reload()
        assertEquals(note.body,reopened.read(note.id).body)
        assertEquals(8,reopened.notes.value.single().origin!!.page)
        reopened.save(note.copy(body = "Edited note"))
        assertEquals("Edited note",reopened.read(note.id).body)
        reopened.delete(note.id)
        assertTrue(reopened.notes.value.isEmpty())
        assertEquals("Original document",original.readText())
        assertFalse(root.listFiles()!!.any { it.extension == "tmp" })
    }
    @Test fun invalidNoteCannotEscapeStorageOrOverwriteAnExistingSavedBody() {
        val repo = NotesRepository(folder.newFolder())
        val note = DocumentNote(title = "",body = "Keep this note")
        repo.save(note)
        try { repo.save(note.copy(body = ""));fail() } catch (_: IllegalArgumentException) {}
        try { repo.read("../document");fail() } catch (_: IllegalArgumentException) {}
        assertEquals("Keep this note",repo.read(note.id).body)
    }
    @Test fun horizontalDragsAndFlingThresholdsDoNotTreatTapsAsPageChanges() {
        assertEquals(1,horizontalDestination(-49f,-20f))
        assertEquals(-1,horizontalDestination(49f,20f))
        assertEquals(1,horizontalDestination(-20f,-600f))
        assertEquals(0,horizontalDestination(-15f,-1200f))
        assertEquals(0,horizontalDestination(-20f,600f))
        assertEquals(0,horizontalDestination(0f,0f))
    }
    @Test fun whatsNewIsAListWithoutLosingNumberedOrPlainItems() {
        assertEquals(listOf("First","Second","Third"),releaseNoteItems("• First\n2. Second\n- Third"))
        assertEquals(listOf("First","Second"),releaseNoteItems("First • Second"))
        assertTrue(releaseNoteItems(" \n ").isEmpty())
    }
    @Test fun installerAutomaticHandoffIsClaimedOnceAcrossRecreation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("installer-handoffs",Context.MODE_PRIVATE).edit().clear().commit()
        assertTrue(InstallHandoff(context).claim("verified-download-a"))
        assertFalse(InstallHandoff(context).claim("verified-download-a"))
        assertTrue(InstallHandoff(context).claim("verified-download-b"))
    }
}
