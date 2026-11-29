package com.newstar.live

/** Speech locales aligned with the web Inbox and native user preferences. */
internal object NativeInboxSpeechLanguage {
    private val localeTags = mapOf(
        "hi" to "hi-IN", "ne" to "ne-NP", "en" to "en-US",
        "zh" to "zh-CN", "es" to "es-ES", "fr" to "fr-FR",
        "ar" to "ar-SA", "ja" to "ja-JP", "de" to "de-DE",
        "ru" to "ru-RU", "pt" to "pt-PT", "it" to "it-IT",
        "ko" to "ko-KR", "tr" to "tr-TR", "bn" to "bn-BD",
        "ur" to "ur-PK", "id" to "id-ID", "vi" to "vi-VN",
        "th" to "th-TH", "fa" to "fa-IR", "sw" to "sw-KE",
        "nl" to "nl-NL", "pl" to "pl-PL", "uk" to "uk-UA", "el" to "el-GR"
    )

    fun tag(languageCode: String?): String {
        val normalized = languageCode.orEmpty().trim().lowercase().substringBefore("-")
        return localeTags[normalized] ?: "en-US"
    }
}
