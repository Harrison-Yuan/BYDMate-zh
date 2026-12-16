package com.bydmate.app.data.local

import org.junit.Assert.assertEquals
import org.junit.Test

class LocaleBootstrapTest {

    // This fork serves Chinese owners only, so there is no Russian installed base to keep in
    // Russian the way upstream does: an install that already ran the wizard gets the region language.
    @Test
    fun `completed setup gets the region language`() {
        assertEquals("zh", decideLanguage(setupCompleted = true))
    }

    @Test
    fun `fresh install gets en`() {
        assertEquals("en", decideLanguage(setupCompleted = false))
    }

    // A car whose head unit speaks a language the app has translations for starts in that language.
    @Test
    fun `fresh install follows a supported system language`() {
        assertEquals("zh", decideLanguage(setupCompleted = false, systemLanguage = "zh"))
        assertEquals("pl", decideLanguage(setupCompleted = false, systemLanguage = "pl"))
        assertEquals("en", decideLanguage(setupCompleted = false, systemLanguage = "en"))
    }

    // An unsupported system language falls back to English on a fresh install; once the wizard has
    // run, the stored choice or the region language wins over the system locale.
    @Test
    fun `unsupported system language falls back, completed setup ignores it`() {
        assertEquals("en", decideLanguage(setupCompleted = false, systemLanguage = "th"))
        assertEquals("en", decideLanguage(setupCompleted = false, systemLanguage = null))
        assertEquals("zh", decideLanguage(setupCompleted = true, systemLanguage = "zh"))
        assertEquals("zh", decideLanguage(setupCompleted = true, systemLanguage = "en"))
    }
}
