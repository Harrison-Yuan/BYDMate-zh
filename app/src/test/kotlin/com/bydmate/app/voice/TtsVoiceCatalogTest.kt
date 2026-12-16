package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsVoiceCatalogTest {

    @Test fun `piper voices use the k2-fsa release url pattern`() {
        listOf("ruslan", "irina").forEach { id ->
            val v = TtsVoiceCatalog.byId(id)
            assertEquals(TtsVoiceEngine.PIPER, v.engine)
            assertEquals(
                "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-ru_RU-$id-medium-int8.tar.bz2",
                v.url)
        }
    }

    // The Piper 1.5 Dmitri, repacked for sherpa-onnx 1.13.3 (multi-char vowel-cluster tokens
    // dropped), lives in our own release. Same modelDirId, so the update replaces the old
    // voice in place instead of leaving it behind.
    @Test fun `dmitri comes from our tts-voices-v2 release as archive revision 2`() {
        val v = TtsVoiceCatalog.byId("dmitri")
        assertEquals(TtsVoiceEngine.PIPER, v.engine)
        assertEquals("dmitri", v.modelDirId)
        assertEquals(
            "https://github.com/AndyShaman/BYDMate/releases/download/tts-voices-v2/vits-piper-ru_RU-dmitri-medium-int8.tar.bz2",
            v.url)
        assertEquals(2, v.archiveRevision)
    }

    // A revision above 1 makes every install with that voice downloaded fetch it again:
    // only voices whose archive really changed may carry one (Supertonic is 145 MB).
    @Test fun `every voice except dmitri stays on archive revision 1`() {
        TtsVoiceCatalog.ALL.filter { it.id != "dmitri" }.forEach { v ->
            assertEquals(v.id, 1, v.archiveRevision)
        }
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

    // A retired id belonged to a Russian install, so it lands back on the Russian voice; an install
    // that never picked one gets a voice of its own assistant language.
    @Test fun `retired ids fall back to dmitri and a fresh install to a voice of its language`() {
        assertEquals("dmitri", TtsVoiceCatalog.byId("artem").id)
        assertEquals("dmitri", TtsVoiceCatalog.byId("garbage").id)
        assertEquals(TtsVoiceCatalog.DEFAULT_ID, TtsModelManager.DEFAULT_VOICE_ID)
        assertEquals("aishell3-m", TtsVoiceCatalog.defaultFor(VoiceLanguage.ZH).id)
        assertEquals("dmitri", TtsVoiceCatalog.defaultFor(VoiceLanguage.RU).id)
        assertEquals("mark", TtsVoiceCatalog.defaultFor(VoiceLanguage.EN).id)
        // Kazakh and Uzbek have no local voice at all: the fallback stays the Russian one.
        assertEquals("dmitri", TtsVoiceCatalog.defaultFor(VoiceLanguage.KK).id)
        assertTrue(TtsVoiceCatalog.defaultFor(VoiceLanguage.DEFAULT).speaks(VoiceLanguage.DEFAULT))
    }

    @Test fun `counterpart swaps gender within engine and falls back across engines`() {
        assertEquals("irina", TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("dmitri")).id)
        assertEquals("sofia", TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("mark")).id)
        // alena is the only VITS_MULTI voice left: counterpart falls back to the default male
        assertEquals("dmitri", TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("alena")).id)
    }

    @Test fun `voice languages separate Russian-only voices from Supertonic voices`() {
        listOf("dmitri", "ruslan", "irina", "alena").forEach { id ->
            val v = TtsVoiceCatalog.byId(id)
            assertEquals(id, setOf("ru"), v.languages)
            assertTrue(v.speaks(VoiceLanguage.RU))
            assertFalse(v.speaks(VoiceLanguage.EN))
        }
        val expectedSupertonic = setOf("ru", "en", "es", "pl", "ro", "uk", "ar", "de", "tr")
        listOf("mark", "sofia").forEach { id ->
            val v = TtsVoiceCatalog.byId(id)
            assertEquals(id, expectedSupertonic, v.languages)
            assertTrue(v.speaks(VoiceLanguage.EN))
            assertTrue(v.speaks(VoiceLanguage.ES))
            assertFalse(v.speaks(VoiceLanguage.KK))
        }
    }

    /** A voice may only claim a language its own engine can speak: Supertonic the languages its
     *  archive ships, the Chinese archive nothing but zh. */
    @Test fun `every non-Russian language a voice claims matches its engine`() {
        for (voice in TtsVoiceCatalog.ALL) {
            for (code in voice.languages) {
                if (code == "ru") continue
                when (voice.engine) {
                    TtsVoiceEngine.SUPERTONIC ->
                        assertEquals("${voice.id}/$code", code, VoiceLanguage.fromCode(code).supertonicLang)
                    TtsVoiceEngine.VITS_LEXICON -> assertEquals("${voice.id}/$code", "zh", code)
                    else -> error("${voice.id} claims $code on engine ${voice.engine}")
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

    @Test fun `byGender filters by language while preserving Russian catalog order`() {
        assertEquals(listOf("mark"), TtsVoiceCatalog.byGender(TtsGender.MALE, VoiceLanguage.EN).map { it.id })
        assertEquals(listOf("sofia"), TtsVoiceCatalog.byGender(TtsGender.FEMALE, VoiceLanguage.EN).map { it.id })
        assertEquals(
            listOf("aishell3-m"),
            TtsVoiceCatalog.byGender(TtsGender.MALE, VoiceLanguage.ZH).map { it.id },
        )
        assertEquals(
            listOf("aishell3-f"),
            TtsVoiceCatalog.byGender(TtsGender.FEMALE, VoiceLanguage.ZH).map { it.id },
        )
        assertTrue(TtsVoiceCatalog.byGender(TtsGender.MALE, VoiceLanguage.KK).isEmpty())
        assertTrue(TtsVoiceCatalog.byGender(TtsGender.FEMALE, VoiceLanguage.UZ).isEmpty())
        // The language-agnostic list keeps catalog order and adds the Chinese pair, which speaks
        // nothing else; the Russian list is the same minus those two.
        assertEquals(
            listOf("dmitri", "ruslan", "mark", "aishell3-m"),
            TtsVoiceCatalog.byGender(TtsGender.MALE).map { it.id },
        )
        assertEquals(
            listOf("alena", "irina", "sofia", "aishell3-f"),
            TtsVoiceCatalog.byGender(TtsGender.FEMALE).map { it.id },
        )
        assertEquals(
            listOf("dmitri", "ruslan", "mark"),
            TtsVoiceCatalog.byGender(TtsGender.MALE, VoiceLanguage.RU).map { it.id },
        )
        assertEquals(
            listOf("alena", "irina", "sofia"),
            TtsVoiceCatalog.byGender(TtsGender.FEMALE, VoiceLanguage.RU).map { it.id },
        )
    }

    @Test fun `counterpart picks opposite-gender voice speaking the language or falls back when none speaks it`() {
        assertEquals("sofia", TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("mark"), VoiceLanguage.EN).id)
        assertEquals("sofia", TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("dmitri"), VoiceLanguage.EN).id)
        assertEquals(
            TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("dmitri")),
            TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("dmitri"), VoiceLanguage.RU),
        )
        assertEquals(
            TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("dmitri")),
            TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("dmitri"), VoiceLanguage.KK),
        )
        // Chinese has no Russian counterpart that speaks it, so the language wins over the engine.
        assertEquals(
            "aishell3-m",
            TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("aishell3-f"), VoiceLanguage.ZH).id,
        )
        assertEquals(
            "aishell3-f",
            TtsVoiceCatalog.counterpart(TtsVoiceCatalog.byId("dmitri"), VoiceLanguage.ZH).id,
        )
    }
}
