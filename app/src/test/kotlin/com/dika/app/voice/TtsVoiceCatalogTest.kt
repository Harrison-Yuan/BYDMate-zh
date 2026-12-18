package com.dika.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsVoiceCatalogTest {

    // Every offline archive this build ships is an upstream k2-fsa release asset: no voice points
    // at a repacked foreign model, so nothing depends on a third-party release.
    @Test fun `every voice is served from the upstream k2-fsa release`() {
        TtsVoiceCatalog.ALL.forEach { v ->
            assertTrue("${v.id} -> ${v.url}", v.url.startsWith("https://github.com/k2-fsa/sherpa-onnx/releases/"))
        }
    }

    // A revision above 1 makes every install with that voice downloaded fetch it again:
    // only voices whose archive really changed may carry one (Supertonic is 145 MB).
    @Test fun `every voice stays on archive revision 1`() {
        TtsVoiceCatalog.ALL.forEach { v -> assertEquals(v.id, 1, v.archiveRevision) }
    }

    @Test fun `supertonic voices share one archive and differ by speaker`() {
        val mark = TtsVoiceCatalog.byId("mark")
        val sofia = TtsVoiceCatalog.byId("sofia")
        assertEquals(TtsVoiceEngine.SUPERTONIC, mark.engine)
        assertEquals(mark.url, sofia.url)
        assertEquals(mark.modelDirId, sofia.modelDirId)
        assertEquals(7, mark.speakerId)
        assertEquals(3, sofia.speakerId)
        assertEquals(TtsGender.MALE, mark.gender)
        assertEquals(TtsGender.FEMALE, sofia.gender)
    }

    // A retired id belonged to a foreign install, so it lands back on the Chinese voice; an install
    // that never picked one gets the same Chinese default whatever its assistant language.
    @Test fun `retired ids and every language fall back to the chinese default`() {
        listOf("artem", "denis", "dmitri", "alena", "ruslan", "irina", "garbage").forEach { id ->
            assertEquals(id, "aishell3-m", TtsVoiceCatalog.byId(id).id)
        }
        assertEquals("aishell3-m", TtsVoiceCatalog.DEFAULT_ID)
        assertEquals(TtsVoiceCatalog.DEFAULT_ID, TtsModelManager.DEFAULT_VOICE_ID)
        VoiceLanguage.entries.forEach { lang ->
            assertEquals(lang.name, "aishell3-m", TtsVoiceCatalog.defaultFor(lang).id)
        }
        assertTrue(TtsVoiceCatalog.defaultFor(VoiceLanguage.DEFAULT).speaks(VoiceLanguage.DEFAULT))
    }

    @Test fun `counterpart swaps gender within engine`() {
        assertEquals("aishell3-f", TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("aishell3-m")).id)
        assertEquals("aishell3-m", TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("aishell3-f")).id)
        assertEquals("sofia", TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("mark")).id)
        assertEquals("mark", TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("sofia")).id)
    }

    // No voice may be foreign-only: a pref value that survives must still be a voice the fork offers.
    @Test fun `no catalog voice speaks only Russian`() {
        TtsVoiceCatalog.ALL.forEach { v ->
            assertFalse("${v.id} is Russian-only", v.languages == setOf("ru"))
            assertTrue("${v.id} speaks Chinese or Supertonic", v.speaks(VoiceLanguage.ZH) || v.engine == TtsVoiceEngine.SUPERTONIC)
        }
    }

    @Test fun `voice languages separate the Chinese pair from the Supertonic pair`() {
        listOf("aishell3-m", "aishell3-f").forEach { id ->
            val v = TtsVoiceCatalog.byId(id)
            assertEquals(id, setOf("zh"), v.languages)
            assertTrue(v.speaks(VoiceLanguage.ZH))
            assertFalse(v.speaks(VoiceLanguage.EN))
        }
        val expectedSupertonic = setOf("ru", "en", "es", "pl", "ro", "uk", "ar", "de", "tr")
        listOf("mark", "sofia").forEach { id ->
            val v = TtsVoiceCatalog.byId(id)
            assertEquals(id, expectedSupertonic, v.languages)
            assertTrue(v.speaks(VoiceLanguage.EN))
            assertFalse(v.speaks(VoiceLanguage.ZH))
            assertFalse(v.speaks(VoiceLanguage.KK))
        }
    }

    /** A voice may only claim a language its own engine can speak: Supertonic the languages its
     *  archive ships, the Chinese archive nothing but zh. */
    @Test fun `every language a voice claims matches its engine`() {
        for (voice in TtsVoiceCatalog.ALL) {
            for (code in voice.languages) {
                if (code == "ru") continue
                when (voice.engine) {
                    TtsVoiceEngine.SUPERTONIC ->
                        assertEquals("${voice.id}/$code", code, VoiceLanguage.fromCode(code).supertonicLang)
                    TtsVoiceEngine.VITS_LEXICON -> assertEquals("${voice.id}/$code", "zh", code)
                }
            }
        }
    }

    @Test fun `chinese voices share the aishell3 archive and differ only by speaker`() {
        val female = TtsVoiceCatalog.byId("aishell3-f")
        val male = TtsVoiceCatalog.byId("aishell3-m")
        assertEquals(TtsVoiceEngine.VITS_LEXICON, female.engine)
        assertEquals(female.url, male.url)
        assertEquals(female.modelDirId, male.modelDirId)
        assertEquals("vits-icefall-zh-aishell3", female.modelDirId)
        assertNotEquals(female.speakerId, male.speakerId)
        // The corpus annotates gender per speaker: SSB0005 is female, SSB0375 male, and SSB0594, whose
        // sid 66 the upstream samples use, is female again. Measured pitch agrees (254 / 136 / 286 Hz).
        assertEquals(0, female.speakerId)
        assertEquals(40, male.speakerId)
        assertEquals(30, female.sizeMb)
        assertTrue(female.speaks(VoiceLanguage.ZH))
        assertFalse(female.speaks(VoiceLanguage.RU))
    }

    @Test fun `byGender filters by language while preserving catalog order`() {
        assertEquals(
            listOf("aishell3-m", "mark"),
            TtsVoiceCatalog.byGender(TtsGender.MALE).map { it.id },
        )
        assertEquals(
            listOf("aishell3-f", "sofia"),
            TtsVoiceCatalog.byGender(TtsGender.FEMALE).map { it.id },
        )
        assertEquals(listOf("aishell3-m"), TtsVoiceCatalog.byGender(TtsGender.MALE, VoiceLanguage.ZH).map { it.id })
        assertEquals(listOf("aishell3-f"), TtsVoiceCatalog.byGender(TtsGender.FEMALE, VoiceLanguage.ZH).map { it.id })
        assertEquals(listOf("mark"), TtsVoiceCatalog.byGender(TtsGender.MALE, VoiceLanguage.EN).map { it.id })
        assertEquals(listOf("sofia"), TtsVoiceCatalog.byGender(TtsGender.FEMALE, VoiceLanguage.EN).map { it.id })
        assertTrue(TtsVoiceCatalog.byGender(TtsGender.MALE, VoiceLanguage.KK).isEmpty())
        assertTrue(TtsVoiceCatalog.byGender(TtsGender.FEMALE, VoiceLanguage.UZ).isEmpty())
    }

    @Test fun `counterpart picks opposite-gender voice speaking the language or falls back when none speaks it`() {
        assertEquals("sofia", TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("mark"), VoiceLanguage.EN).id)
        assertEquals("mark", TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("sofia"), VoiceLanguage.EN).id)
        assertEquals(
            TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("mark")),
            TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("mark"), VoiceLanguage.KK),
        )
        // Chinese has no Supertonic speaker, so the language wins over the engine.
        assertEquals(
            "aishell3-m",
            TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("aishell3-f"), VoiceLanguage.ZH).id,
        )
        assertEquals(
            "aishell3-f",
            TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("aishell3-m"), VoiceLanguage.ZH).id,
        )
    }
}
