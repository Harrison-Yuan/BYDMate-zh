package com.dika.app.data.local

import org.junit.Assert.assertEquals
import org.junit.Test

class LocaleBootstrapTest {

    // Only Chinese and English ship. Whatever the head unit speaks, an install that never chose a
    // language lands on one of those two — never on the Russian text still sitting in `values/`.
    @Test
    fun `no system language at all gets the region language`() {
        assertEquals("zh", decideLanguage())
        assertEquals("zh", decideLanguage(null))
    }

    @Test
    fun `an English head unit starts in English`() {
        assertEquals("en", decideLanguage("en"))
    }

    // The default is not a fallback of last resort: the region language wins ties too, so a car
    // already set to Chinese reads identically to one the app has never seen.
    @Test
    fun `a Chinese head unit gets the region language`() {
        assertEquals("zh", decideLanguage("zh"))
    }

    // A dropped translation used to be picked up from the system locale here. Retiring values-pl,
    // values-be, values-es and values-pt must move those cars to Chinese, not to a missing locale.
    @Test
    fun `every unsupported system language falls back to the region language`() {
        for (language in listOf("pl", "be", "es", "pt", "ru", "th", "de", "tr", "klingon")) {
            assertEquals("system language $language", "zh", decideLanguage(language))
        }
    }
}
