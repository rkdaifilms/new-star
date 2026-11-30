package com.newstar.live

import java.util.Locale

/**
 * Builds locale hints for a future licensed music-catalog search.
 *
 * The query is never translated or rewritten: a creator's original spelling
 * and script must reach the catalog provider unchanged. Country is a ranking
 * hint only and must never filter out songs from other countries.
 */
internal data class NativeMusicSearchRequest(
    val query: String,
    val preferredLanguageTags: List<String>,
    val countryCode: String?
)

internal object NativeMusicSearchPolicy {
    const val MAX_QUERY_LENGTH = 120

    /**
     * Auto prefers the app language and then the device language.
     * All languages deliberately sends no language hints at all.
     */
    fun languageHints(
        selection: String,
        appLanguageTag: String?,
        deviceLanguageTag: String?
    ): Pair<String?, String?> = when (selection) {
        "all" -> null to null
        "auto" -> appLanguageTag to deviceLanguageTag
        else -> selection to deviceLanguageTag
    }

    fun buildRequest(
        rawQuery: String,
        selectedLanguageTag: String?,
        deviceLanguageTag: String?,
        countryCode: String?
    ): NativeMusicSearchRequest {
        val query = rawQuery.trim()
        require(query.isNotEmpty()) { "गाने का नाम या कलाकार लिखें।" }
        require(query.length <= MAX_QUERY_LENGTH) {
            "Music search 120 अक्षरों से छोटा होना चाहिए।"
        }

        // Keep the most specific preferred tag for each language. For example,
        // selected "hi-IN" wins over device fallback "hi" instead of returning
        // duplicate hints for the same language.
        val languagesByLanguage = linkedMapOf<String, String>()
        listOf(selectedLanguageTag, deviceLanguageTag).forEach { candidate ->
            val normalized = normalizeLanguageTag(candidate) ?: return@forEach
            val language = Locale.forLanguageTag(normalized).language
            if (language.isNotBlank()) languagesByLanguage.putIfAbsent(language, normalized)
        }

        val country = countryCode
            ?.trim()
            ?.uppercase(Locale.ROOT)
            ?.takeIf { it.matches(Regex("[A-Z]{2}")) }

        return NativeMusicSearchRequest(
            query = query,
            preferredLanguageTags = languagesByLanguage.values.toList(),
            countryCode = country
        )
    }

    fun resolveCountryCode(
        savedCountry: String?,
        networkCountry: String?,
        simCountry: String?,
        localeCountry: String?
    ): String? {
        val validCountries = Locale.getISOCountries().toSet()
        return listOf(savedCountry, networkCountry, simCountry, localeCountry)
            .firstNotNullOfOrNull { candidate ->
                candidate?.trim()?.uppercase(Locale.ROOT)?.takeIf { it in validCountries }
            }
    }

    private fun normalizeLanguageTag(value: String?): String? {
        val raw = value?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val locale = Locale.forLanguageTag(raw)
        val language = locale.language
        if (language.isBlank() || language == "und") return null
        return locale.toLanguageTag().takeIf { it.isNotBlank() && it != "und" }
    }
}
