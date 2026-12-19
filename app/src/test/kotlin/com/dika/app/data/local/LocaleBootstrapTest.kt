package com.dika.app.data.local

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The single interface-language rule. Only Chinese and English ship, and the default is Chinese
 * whatever the head unit speaks — following the system locale opened Chinese owners in English,
 * because DiLink units routinely report `en-US`.
 */
class LocaleBootstrapTest {

    @Test
    fun `no stored language gets the region language`() {
        assertEquals("zh", resolveUiLanguage(null))
        assertEquals("zh", resolveUiLanguage(""))
    }

    // A stored tag this build cannot render must never fall through to the unqualified values/
    // folder, because upstream left Russian there. That leak is what made Settings show 简体中文
    // as selected while the screen stayed Russian.
    @Test
    fun `every retired upstream language falls back to the region language`() {
        for (stored in listOf("ru", "pl", "be", "es", "pt", "kk", "klingon")) {
            assertEquals("stored $stored", "zh", resolveUiLanguage(stored))
        }
    }

    @Test
    fun `a stored language that ships is kept`() {
        assertEquals("zh", resolveUiLanguage("zh"))
        assertEquals("en", resolveUiLanguage("en"))
    }
}
