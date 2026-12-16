package com.bydmate.app.data.docs

import java.util.Locale

/**
 * Language bucket for bundled in-app documentation assets. Chinese is first because this fork's
 * default document set is Chinese; Russian and English cover the upstream audience.
 */
enum class DocLanguage(val code: String) {
    ZH("zh"),
    EN("en"),
    RU("ru");

    /**
     * Bucket to read the changelog under. There is no Chinese changelog, so Chinese readers get the
     * English one instead of an empty screen; the guide has all three languages.
     */
    val changelogLanguage: DocLanguage get() = if (this == ZH) EN else this

    companion object {
        fun forAppLanguage(languageTag: String?): DocLanguage {
            val primary = languageTag
                ?.trim()
                ?.lowercase(Locale.ROOT)
                ?.substringBefore('-')
                ?.substringBefore('_')
                .orEmpty()
            return when (primary) {
                "", "ru", "be" -> RU
                "zh" -> ZH
                else -> EN
            }
        }

        fun fromCode(code: String?): DocLanguage =
            when (code?.trim()?.lowercase(Locale.ROOT)) {
                "ru" -> RU
                "en" -> EN
                "zh" -> ZH
                else -> forAppLanguage(code)
            }
    }
}
