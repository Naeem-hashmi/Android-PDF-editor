package com.naeemhashmi.pdfeditor.ui

import android.view.View
import androidx.activity.ComponentActivity
import com.naeemhashmi.pdfeditor.synchronizeSystemBars
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SystemBarThemeTest {
    @Suppress("DEPRECATION")
    @Test fun statusIconsFollowAppThemeEvenWhenItDiffersFromThePhone() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            val activity = controller.get()
            activity.synchronizeSystemBars(false)
            assertTrue(activity.window.decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR != 0)
            activity.synchronizeSystemBars(true)
            assertEquals(0,activity.window.decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR)
        } finally { controller.pause().stop().destroy() }
    }
}
