package com.dika.app.ui.settings

import com.dika.app.voice.AsrModelSpec
import com.dika.app.voice.VoiceLanguage
import com.dika.app.voice.online.OnlineVoiceCatalog
import com.dika.app.voice.online.TtsRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageNeedsTest {

    private val sense = AsrModelSpec.SENSEVOICE_ZH.id
    private val small = AsrModelSpec.PARAFORMER_ZH_SMALL.id

    @Suppress("LongMethod") // one table of ready-state combinations for Chinese
    @Test
    fun `ZH accepts SenseVoice or Paraformer and checks VAD when the offline voice is ready`() {
        assertEquals(
            emptyList<LanguageNeed>(),
            languageNeeds(
                language = VoiceLanguage.ZH,
                openRouterKeySet = false,
                asrReady = setOf(sense),
                vadReady = true,
                ttsSource = TtsRouter.OFFLINE,
                ttsVoice = "aishell3-m",
                ttsReady = setOf("aishell3-m"),
            ),
        )

        assertEquals(
            emptyList<LanguageNeed>(),
            languageNeeds(
                language = VoiceLanguage.ZH,
                openRouterKeySet = false,
                asrReady = setOf(small),
                vadReady = true,
                ttsSource = TtsRouter.OFFLINE,
                ttsVoice = "aishell3-m",
                ttsReady = setOf("aishell3-m"),
            ),
        )

        assertEquals(
            listOf(LanguageNeed.RECOGNITION_MODEL),
            languageNeeds(
                language = VoiceLanguage.ZH,
                openRouterKeySet = false,
                asrReady = emptySet(),
                vadReady = true,
                ttsSource = TtsRouter.OFFLINE,
                ttsVoice = "aishell3-m",
                ttsReady = setOf("aishell3-m"),
            ),
        )

        assertEquals(
            listOf(LanguageNeed.SPEECH_DETECTOR),
            languageNeeds(
                language = VoiceLanguage.ZH,
                openRouterKeySet = false,
                asrReady = setOf(small),
                vadReady = false,
                ttsSource = TtsRouter.OFFLINE,
                ttsVoice = "aishell3-m",
                ttsReady = setOf("aishell3-m"),
            ),
        )

        assertEquals(
            listOf(LanguageNeed.SPEECH_DETECTOR),
            languageNeeds(
                language = VoiceLanguage.ZH,
                openRouterKeySet = false,
                asrReady = setOf(sense),
                vadReady = false,
                ttsSource = TtsRouter.OFFLINE,
                ttsVoice = "aishell3-m",
                ttsReady = setOf("aishell3-m"),
            ),
        )
    }

    @Test
    fun `EN runs the bilingual Chinese archive and checks offline voice readiness`() {
        assertEquals(
            listOf(LanguageNeed.RECOGNITION_MODEL, LanguageNeed.VOICE),
            languageNeeds(
                language = VoiceLanguage.EN,
                openRouterKeySet = false,
                asrReady = emptySet(),
                vadReady = true,
                ttsSource = TtsRouter.OFFLINE,
                ttsVoice = "mark",
                ttsReady = emptySet(),
            ),
        )

        assertEquals(
            emptyList<LanguageNeed>(),
            languageNeeds(
                language = VoiceLanguage.EN,
                openRouterKeySet = false,
                asrReady = setOf(small),
                vadReady = true,
                ttsSource = TtsRouter.OFFLINE,
                ttsVoice = "mark",
                ttsReady = setOf("mark"),
            ),
        )
    }

    @Test
    fun `DE requires VAD and OpenRouter key when missing and never requires RECOGNITION_MODEL`() {
        assertEquals(
            emptyList<LanguageNeed>(),
            languageNeeds(
                language = VoiceLanguage.DE,
                openRouterKeySet = true,
                asrReady = emptySet(),
                vadReady = true,
                ttsSource = OnlineVoiceCatalog.GEMINI,
                ttsVoice = "aishell3-m",
                ttsReady = emptySet(),
            ),
        )

        assertEquals(
            listOf(LanguageNeed.SPEECH_DETECTOR, LanguageNeed.OPENROUTER_KEY),
            languageNeeds(
                language = VoiceLanguage.DE,
                openRouterKeySet = false,
                asrReady = emptySet(),
                vadReady = false,
                ttsSource = OnlineVoiceCatalog.GEMINI,
                ttsVoice = "aishell3-m",
                ttsReady = emptySet(),
            ),
        )

        assertEquals(
            listOf(LanguageNeed.SPEECH_DETECTOR, LanguageNeed.OPENROUTER_KEY),
            languageNeeds(
                language = VoiceLanguage.DE,
                openRouterKeySet = false,
                // Even a ready Chinese model does not stand in for German: there is no local
                // recognition archive for it in this build.
                asrReady = setOf(small, sense),
                vadReady = false,
                ttsSource = OnlineVoiceCatalog.GEMINI,
                ttsVoice = "aishell3-m",
                ttsReady = emptySet(),
            ),
        )
    }

    @Test
    fun `KK with offline source and missing key never lists VOICE for non-Kazakh offline voice`() {
        assertEquals(
            listOf(LanguageNeed.OPENROUTER_KEY),
            languageNeeds(
                language = VoiceLanguage.KK,
                openRouterKeySet = false,
                asrReady = emptySet(),
                vadReady = true,
                ttsSource = TtsRouter.OFFLINE,
                ttsVoice = "mark",
                ttsReady = emptySet(),
            ),
        )

        assertEquals(
            listOf(LanguageNeed.SPEECH_DETECTOR, LanguageNeed.OPENROUTER_KEY),
            languageNeeds(
                language = VoiceLanguage.KK,
                openRouterKeySet = false,
                asrReady = emptySet(),
                vadReady = false,
                ttsSource = TtsRouter.OFFLINE,
                ttsVoice = "aishell3-m",
                ttsReady = emptySet(),
            ),
        )
    }

    @Test
    fun `gemini and seed ttsSources never yield VOICE`() {
        val sources = listOf(OnlineVoiceCatalog.GEMINI, OnlineVoiceCatalog.SEED)
        for (source in sources) {
            assertEquals(
                emptyList<LanguageNeed>(),
                languageNeeds(
                    language = VoiceLanguage.RU,
                    openRouterKeySet = true,
                    asrReady = setOf(small),
                    vadReady = true,
                    ttsSource = source,
                    ttsVoice = "aishell3-m",
                    ttsReady = emptySet(),
                ),
            )
            assertEquals(
                emptyList<LanguageNeed>(),
                languageNeeds(
                    language = VoiceLanguage.EN,
                    openRouterKeySet = true,
                    asrReady = setOf(small),
                    vadReady = true,
                    ttsSource = source,
                    ttsVoice = "mark",
                    ttsReady = emptySet(),
                ),
            )
            assertEquals(
                emptyList<LanguageNeed>(),
                languageNeeds(
                    language = VoiceLanguage.DE,
                    openRouterKeySet = true,
                    asrReady = emptySet(),
                    vadReady = true,
                    ttsSource = source,
                    ttsVoice = "aishell3-m",
                    ttsReady = emptySet(),
                ),
            )
        }
    }

    @Test
    fun `cloud languages require the OpenRouter key once without duplicating it`() {
        for (source in listOf(OnlineVoiceCatalog.GEMINI, OnlineVoiceCatalog.SEED)) {
            val ruNeeds = languageNeeds(
                language = VoiceLanguage.RU,
                openRouterKeySet = false,
                asrReady = setOf(small),
                vadReady = true,
                ttsSource = source,
                ttsVoice = "aishell3-m",
                ttsReady = emptySet(),
            )
            assertTrue("expected OPENROUTER_KEY for RU with $source, got $ruNeeds", LanguageNeed.OPENROUTER_KEY in ruNeeds)

            val plNeeds = languageNeeds(
                language = VoiceLanguage.PL,
                openRouterKeySet = false,
                asrReady = emptySet(),
                vadReady = true,
                ttsSource = source,
                ttsVoice = "aishell3-m",
                ttsReady = emptySet(),
            )
            assertEquals(1, plNeeds.count { it == LanguageNeed.OPENROUTER_KEY })
        }
    }

    @Test
    fun `offline source with voice not speaking the language requires VOICE`() {
        val needs = languageNeeds(
            language = VoiceLanguage.EN,
            openRouterKeySet = false,
            asrReady = setOf(small),
            vadReady = true,
            ttsSource = TtsRouter.OFFLINE,
            ttsVoice = "aishell3-m",
            ttsReady = setOf("aishell3-m"),
        )
        assertTrue("expected VOICE when EN runs the Chinese voice, got $needs", LanguageNeed.VOICE in needs)
    }
}
