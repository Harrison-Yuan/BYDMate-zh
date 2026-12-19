package com.dika.app.data.local

import com.dika.app.Region
import com.dika.app.util.APP_LANGUAGES

private val APP_LANGUAGE_CODES: Set<String> = APP_LANGUAGES.map { it.first }.toSet()

/**
 * The interface language an install actually renders in: the stored tag when this build ships a
 * translation for it, the region language otherwise — so an install that never chose one, and one
 * left over from an upstream build or a restored backup (`ru`, `pl`, `be`, `es`, `pt`), both land
 * on Chinese instead of on whatever the unqualified `values/` folder happens to hold.
 *
 * The head unit's own locale plays no part: Chinese DiLink units routinely report `en-US`, and
 * following it would open a Chinese owner in English. Upstream left Russian in `values/`, so this
 * must never be the fallback either. One rule, read by the app, the Settings picker and the setup
 * snapshot together — keeping it in three places is how they drift apart.
 */
fun resolveUiLanguage(stored: String?): String =
    stored?.takeIf { it in APP_LANGUAGE_CODES } ?: Region.UI_LANGUAGE
