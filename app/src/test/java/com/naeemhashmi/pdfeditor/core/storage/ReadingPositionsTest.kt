package com.naeemhashmi.pdfeditor.core.storage

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReadingPositionsTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    @Before fun clear() { context.getSharedPreferences("reading-positions",Context.MODE_PRIVATE).edit().clear().commit() }
    @Test fun documentLocationsSurviveReopeningRemainIndependentAndClampChangedDocuments() {
        ReadingPositions(context).save("content://one",12,48)
        ReadingPositions(context).save("content://two",3,200)
        val reopened = ReadingPositions(context)
        assertEquals(ReadingLocation(12,48),reopened.read("content://one"))
        assertEquals(ReadingLocation(3,200),reopened.read("content://two"))
        reopened.remove("content://two");assertEquals(ReadingLocation(),reopened.read("content://two"))
        assertEquals(12,reopened.read("content://one").index)
        assertEquals(ReadingLocation(4,48),reopened.read("content://one",5))
        assertEquals(ReadingLocation(),reopened.read("missing"))
        assertFalse(context.getSharedPreferences("reading-positions",Context.MODE_PRIVATE).all.keys.any { it.contains("content://") })
    }
    @Test fun manyDocumentLocationsAreRetainedAndInvalidCoordinatesCannotEscapeTheDocument() {
        val store = ReadingPositions(context)
        repeat(120) { store.save("doc:$it",it) }
        assertEquals(120,context.getSharedPreferences("reading-positions",Context.MODE_PRIVATE).all.size)
        store.save("negative",-10,-20);assertEquals(ReadingLocation(),store.read("negative",0))
    }
}
