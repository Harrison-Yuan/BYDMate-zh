package com.dika.app.data.local

import com.dika.app.Region
import com.dika.app.util.APP_LANGUAGES

private val APP_LANGUAGE_CODES: Set<String> = APP_LANGUAGES.map { it.first }.toSet()

/**
 * The interface language of an install that never picked one.
 *
 * It no longer asks whether the first-run wizard finished — there is no wizard, so that flag said
 * nothing about language. A head unit whose system locale has a translation follows it; anything
 * else lands on the region language rather than on whatever the unqualified `values/` folder
 * happens to hold, because upstream left Russian there and this build must not show it by default.
 */
fun decideLanguage(systemLanguage: String? = null): String =
    systemLanguage?.takeIf { it in APP_LANGUAGE_CODES && it != Region.UI_LANGUAGE } ?: Region.UI_LANGUAGE
