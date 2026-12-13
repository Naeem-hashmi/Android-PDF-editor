package com.naeemhashmi.pdfeditor.core.speech

import java.util.Locale

internal fun speechLanguageLabel(tag: String?): String {
    if (tag.isNullOrBlank()) return "No language selected"
    val locale = Locale.forLanguageTag(tag)
    val language = locale.getDisplayLanguage(Locale.ENGLISH).takeIf { it.isNotBlank() && it != locale.language }
        ?: "Unknown language"
    val country = locale.getDisplayCountry(Locale.ENGLISH)
    return if (country.isBlank()) language else "$language ($country)"
}

/** Android Voice does not expose gender; opaque vendor IDs must not be presented as names. */
internal fun speechVoiceLabel(voice: SpeechVoiceInfo, voices: List<SpeechVoiceInfo>): String {
    val peers = voices.filter { it.languageTag == voice.languageTag }
    val neural = Regex("^[a-z]{2,3}[-_][a-zA-Z]{2}[-_]([A-Za-z]+?)(?:Multilingual)?Neural$").matchEntire(voice.label)?.groupValues?.get(1)
    val named = voice.label.takeIf { it.length in 4..40 && it.all(Char::isLetter) }
    val friendly = voice.label.takeIf { it.contains(' ') && !it.contains(Regex("[_.]")) && !it.contains(Regex("\\b[a-z]{2}-[A-Z]{2}\\b")) }
    return "${friendly ?: neural ?: named ?: "Voice ${peers.indexOfFirst { it.id == voice.id }.coerceAtLeast(0)+1}"} — ${if (voice.network) "Online" else "On-device"}"
}
internal fun speechTestText(tag: String?) = when (Locale.forLanguageTag(tag.orEmpty()).language) {
    "ur" -> "یہ Pagewell کی آواز کا نمونہ ہے۔ آپ اپنی پسند کی رفتار پر دستاویز سن سکتے ہیں۔"
    "ar" -> "هذا نموذج للصوت. يمكنك الاستماع إلى المستند بالسرعة التي تختارها."
    "hi" -> "यह आवाज़ का नमूना है। आप अपनी पसंद की गति से दस्तावेज़ सुन सकते हैं।"
    else -> "This is a Pagewell voice sample. Listen to your document at your chosen speed."
}
