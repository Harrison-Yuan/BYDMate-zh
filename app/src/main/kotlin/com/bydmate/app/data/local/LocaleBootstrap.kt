package com.bydmate.app.data.local

import com.bydmate.app.Region
import com.bydmate.app.util.APP_LANGUAGES

private val APP_LANGUAGE_CODES: Set<String> = APP_LANGUAGES.map { it.first }.toSet()

// The interface language of an install that never picked one.
//
// Upstream keeps Russian for an install that already ran the wizard, because DiLink head units ship
// zh or en system locales even in cars sold where Russian is spoken, and "follow the system" would
// mislocalize its core audience on an upgrade. This fork targets Chinese owners only, so there is no
// Russian installed base to protect: a completed install and a fresh one both land on the region
// language, and a fresh install still prefers the system language when the app is translated into it.
// Users always change it later in Settings (zh option added in PR #39).
fun decideLanguage(setupCompleted: Boolean, systemLanguage: String? = null): String = when {
    setupCompleted -> Region.UI_LANGUAGE
    systemLanguage != null && systemLanguage in APP_LANGUAGE_CODES -> systemLanguage
    else -> "en"
}
