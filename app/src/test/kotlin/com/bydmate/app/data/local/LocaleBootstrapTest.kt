package com.bydmate.app.data.local

import org.junit.Assert.assertEquals
import org.junit.Test

class LocaleBootstrapTest {

    @Test
    fun `upgrader gets ru`() {
        assertEquals("ru", decideLanguage(setupCompleted = true))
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

    // An unsupported system language, and any upgrade of an install that already ran the wizard,
    // keep the historical defaults: those cars are Russian ones with zh or en firmware.
    @Test
    fun `unsupported system language and completed setup keep the historical default`() {
        assertEquals("en", decideLanguage(setupCompleted = false, systemLanguage = "th"))
        assertEquals("en", decideLanguage(setupCompleted = false, systemLanguage = null))
        assertEquals("ru", decideLanguage(setupCompleted = true, systemLanguage = "zh"))
        assertEquals("ru", decideLanguage(setupCompleted = true, systemLanguage = "en"))
    }
}
