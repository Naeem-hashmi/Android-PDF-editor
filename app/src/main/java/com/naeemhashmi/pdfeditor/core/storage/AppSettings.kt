package com.naeemhashmi.pdfeditor.core.storage

import android.content.Context
import androidx.core.content.edit
import com.naeemhashmi.pdfeditor.core.ocr.OcrLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ReadingMode(val label: String) {
    PARAGRAPHS("Paragraph by paragraph"),
    FULL_PAGE("Whole page"),
}

enum class DocumentOpeningMode(val label: String) { READ("Read"), EDIT("Edit") }

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Small user preferences, observable from the UI. */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _readingMode = MutableStateFlow(enumOr(prefs.getString("reading_mode", null), ReadingMode.PARAGRAPHS))
    val readingMode: StateFlow<ReadingMode> = _readingMode.asStateFlow()

    fun setReadingMode(mode: ReadingMode) {
        _readingMode.value = mode
        prefs.edit { putString("reading_mode", mode.name) }
    }

    private val _openingMode = MutableStateFlow(enumOr(prefs.getString("opening_mode", null), DocumentOpeningMode.READ))
    val openingMode = _openingMode.asStateFlow()
    fun setOpeningMode(mode: DocumentOpeningMode) { _openingMode.value = mode; prefs.edit { putString("opening_mode", mode.name) } }
    private val _editingUnit = MutableStateFlow(prefs.getString("editing_unit", null)?.let { runCatching { com.naeemhashmi.pdfeditor.core.text.CopyUnit.valueOf(it) }.getOrNull() })
    internal val editingUnit = _editingUnit.asStateFlow()
    internal fun setEditingUnit(unit: com.naeemhashmi.pdfeditor.core.text.CopyUnit?) { _editingUnit.value = unit; prefs.edit { putString("editing_unit", unit?.name) } }

    private val _pdfSinglePage = MutableStateFlow(prefs.getBoolean("pdf_single_page",false))
    val pdfSinglePage = _pdfSinglePage.asStateFlow()
    fun setPdfSinglePage(value: Boolean) { _pdfSinglePage.value = value; prefs.edit { putBoolean("pdf_single_page",value) } }
    private val _pdfInverted = MutableStateFlow(prefs.getBoolean("pdf_inverted",false))
    val pdfInverted = _pdfInverted.asStateFlow()
    fun setPdfInverted(value: Boolean) { _pdfInverted.value = value; prefs.edit { putBoolean("pdf_inverted",value) } }

    private val _pageSounds = MutableStateFlow(prefs.getBoolean("page_sounds", true))
    val pageSounds: StateFlow<Boolean> = _pageSounds.asStateFlow()
    fun setPageSounds(value: Boolean) { _pageSounds.value = value; prefs.edit { putBoolean("page_sounds", value) } }

    private val _theme = MutableStateFlow(enumOr(prefs.getString("theme", null), ThemeMode.SYSTEM))
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()

    private val _dynamicColor = MutableStateFlow(prefs.getBoolean("dynamic_color", false))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    private val _ocrLanguage = MutableStateFlow(enumOr(prefs.getString("ocr_language", null), OcrLanguage.ENGLISH))
    val ocrLanguage: StateFlow<OcrLanguage> = _ocrLanguage.asStateFlow()

    private val _accurateOcr = MutableStateFlow(prefs.getBoolean("accurate_ocr", true))
    /** Renders pages at a higher resolution for OCR: slower, but better on small or Nastaliq text. */
    val accurateOcr: StateFlow<Boolean> = _accurateOcr.asStateFlow()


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
