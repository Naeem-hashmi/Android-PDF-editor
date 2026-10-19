package com.naeemhashmi.pdfeditor.core.storage

import android.content.Context
import androidx.core.content.edit
import com.naeemhashmi.pdfeditor.core.ocr.OcrLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Small user preferences, observable from the UI. */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _theme = MutableStateFlow(enumOr(prefs.getString("theme", null), ThemeMode.SYSTEM))
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()

    private val _dynamicColor = MutableStateFlow(prefs.getBoolean("dynamic_color", false))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    private val _ocrLanguage = MutableStateFlow(enumOr(prefs.getString("ocr_language", null), OcrLanguage.ENGLISH))
    val ocrLanguage: StateFlow<OcrLanguage> = _ocrLanguage.asStateFlow()

    private val _accurateOcr = MutableStateFlow(prefs.getBoolean("accurate_ocr", true))
    /** Renders pages at a higher resolution for OCR: slower, but better on small or Nastaliq text. */
    val accurateOcr: StateFlow<Boolean> = _accurateOcr.asStateFlow()

    private val _welcomeSeen = MutableStateFlow(prefs.getBoolean("welcome_seen", false))
    val welcomeSeen: StateFlow<Boolean> = _welcomeSeen.asStateFlow()
    fun setWelcomeSeen(value: Boolean) { _welcomeSeen.value = value; prefs.edit { putBoolean("welcome_seen", value) } }

    /** Off: the built-in camera with a manual shutter. On: Google's scanner (auto capture). */
    private val _googleScanner = MutableStateFlow(prefs.getBoolean("google_scanner", false))
    val googleScanner: StateFlow<Boolean> = _googleScanner.asStateFlow()
    fun setGoogleScanner(value: Boolean) { _googleScanner.value = value; prefs.edit { putBoolean("google_scanner", value) } }

    /** Auto capture in the built-in camera; off until the user turns it on. */
    private val _autoCapture = MutableStateFlow(prefs.getBoolean("auto_capture", false))
    val autoCapture: StateFlow<Boolean> = _autoCapture.asStateFlow()
    fun setAutoCapture(value: Boolean) { _autoCapture.value = value; prefs.edit { putBoolean("auto_capture", value) } }

    fun setTheme(value: ThemeMode) { _theme.value = value; prefs.edit { putString("theme", value.name) } }
    fun setDynamicColor(value: Boolean) { _dynamicColor.value = value; prefs.edit { putBoolean("dynamic_color", value) } }
    fun setOcrLanguage(value: OcrLanguage) { _ocrLanguage.value = value; prefs.edit { putString("ocr_language", value.name) } }
    fun setAccurateOcr(value: Boolean) { _accurateOcr.value = value; prefs.edit { putBoolean("accurate_ocr", value) } }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
        name?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: default
}
