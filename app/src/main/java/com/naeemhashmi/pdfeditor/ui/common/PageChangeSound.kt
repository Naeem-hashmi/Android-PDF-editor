package com.naeemhashmi.pdfeditor.ui.common

import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.R

@Composable
internal fun rememberPageChangeSound(): () -> Unit {
    val context = LocalContext.current
    val settings = (context.applicationContext as PdfEditorApp).settings
    val enabled by settings.pageSounds.collectAsStateWithLifecycle()
    val currentEnabled by rememberUpdatedState(enabled)
    val pool = remember {
        SoundPool.Builder().setMaxStreams(1).setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
        ).build()
    }
    var ready by remember { mutableStateOf(false) }
    var sound by remember { mutableStateOf(0) }
    DisposableEffect(pool) {
        pool.setOnLoadCompleteListener { _, _, status -> ready = status == 0 }
        sound = pool.load(context, R.raw.page_turn, 1)
        onDispose { pool.release() }
    }
    return { if (currentEnabled && ready) pool.play(sound, 0.6f, 0.6f, 1, 0, 1f) }
}
