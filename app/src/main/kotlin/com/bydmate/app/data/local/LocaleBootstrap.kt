package com.bydmate.app.data.local

import com.bydmate.app.util.APP_LANGUAGES

private val APP_LANGUAGE_CODES: Set<String> = APP_LANGUAGES.map { it.first }.toSet()

// The interface language of an install that never picked one.
//
// An install that already ran the wizard keeps Russian: DiLink head units ship zh or en system
// locales even for cars sold where Russian is spoken, so "follow the system" would mislocalize the
// core audience on an upgrade. A fresh install has no such history, so it starts in its system
// language whenever the app is translated into it (a Chinese car opens in Chinese) and in English
// otherwise. Users always change it later in Settings (zh option added in PR #39).
fun decideLanguage(setupCompleted: Boolean, systemLanguage: String? = null): String = when {
    setupCompleted -> "ru"
    systemLanguage != null && systemLanguage in APP_LANGUAGE_CODES -> systemLanguage
    else -> "en"
}
