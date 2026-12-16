package com.bydmate.app.voice

import com.bydmate.app.R

enum class TtsGender { MALE, FEMALE }

/** PIPER voices are single-speaker sherpa-onnx archives (model + tokens.txt +
 *  espeak-ng-data). VITS_MULTI is a single multispeaker archive (model +
 *  tokens.txt + stress.tsv, no espeak-ng-data) shared by several [TtsVoice]s
 *  that differ only by [TtsVoice.speakerId]. SUPERTONIC is a single
 *  multispeaker archive (4 onnx + tts.json + unicode_indexer.bin + voice.bin, no tokens.txt).
 *  VITS_LEXICON is a single-speaker-per-id archive that phonemizes through its own lexicon.txt
 *  instead of espeak-ng-data (the Chinese AISHELL-3 model) and needs number/date/phone rule FSTs
 *  to read digits out in words. */
enum class TtsVoiceEngine { PIPER, VITS_MULTI, SUPERTONIC, VITS_LEXICON }

/** One downloadable offline TTS voice. [id] is the pref value + UI key.
 *  [modelDirId] is the on-disk dir under filesDir/tts/<modelDirId> and the
 *  archive filename -- several voices can share one [modelDirId] (a
 *  multispeaker archive), selected apart by [speakerId] at synthesis time.
 *  [archiveRevision] goes up when [url] starts serving a different archive: an
 *  install holding an older revision fetches the new one (TtsModelManager.isOutdated).
 *  Voices sharing a [modelDirId] share one revision. */
data class TtsVoice(
    val id: String,
    val labelRes: Int,
    val url: String,
    val gender: TtsGender,
    val engine: TtsVoiceEngine,
    val modelDirId: String,
    val speakerId: Int,
    val sizeMb: Int,
    val archiveRevision: Int = 1,
    val languages: Set<String> = setOf("ru"),
) {
    fun speaks(language: VoiceLanguage): Boolean = language.code in languages
}

/** The offline TTS voices offered in Settings: 3 single-speaker piper archives
 *  (dmitri, ruslan, irina), 1 speaker (alena) of the VITS multispeaker archive, 2 speakers
 *  (mark, sofia) of the Supertonic archive, and 2 speakers (Xiaochuan, Xiaoai) of the Chinese
 *  AISHELL-3 archive. A fresh install gets [defaultFor] of its assistant language. */
object TtsVoiceCatalog {
    /** The voice a corrupted or retired pref value falls back to. Every retired id ("artem",
     *  "denis") belonged to a Russian install, so a broken value returns to the Russian voice;
     *  an install that never picked one gets [defaultFor] of its assistant language instead. */
    const val DEFAULT_ID = "dmitri"

    /** The offline voice of a fresh install that speaks [language]: the male speaker when the
     *  language has one, matching the default agent gender, else any speaker of that language,
     *  else [DEFAULT_ID] (Kazakh and Uzbek have no local voice at all). */
    fun defaultFor(language: VoiceLanguage): TtsVoice =
        byGender(TtsGender.MALE, language).firstOrNull()
            ?: ALL.firstOrNull { it.speaks(language) }
            ?: byId(DEFAULT_ID)

    private val SUPERTONIC_LANGUAGES: Set<String> =
        setOf("ru", "en", "es", "pl", "ro", "uk", "ar", "de", "tr")

    private const val VITS_MULTI_URL =
        "https://github.com/AndyShaman/BYDMate/releases/download/tts-voices-v1/vits-ru-multi.tar.bz2"
    /** Piper 1.5 Dmitri (rhasspy 2026-11-12), repacked for sherpa-onnx 1.13.3: its five
     *  multi-char vowel-cluster tokens are dropped, since 1.13.3 fails to read them. */
    private const val DMITRI_URL =
        "https://github.com/AndyShaman/BYDMate/releases/download/tts-voices-v2/vits-piper-ru_RU-dmitri-medium-int8.tar.bz2"
    private const val SUPERTONIC_URL =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/sherpa-onnx-supertonic-3-tts-int8-2026-05-11.tar.bz2"
    /** 8 kHz multi-speaker Chinese VITS (174 speakers, 30 MB): the smallest offline Chinese voice
     *  that sherpa-onnx ships, and the only one fast enough for a DiLink 3/4 head unit
     *  (RTF 0.22 on two Cortex-A76 cores; Matcha-zh needs a second model and 130 MB). */
    private const val AISHELL3_URL =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-icefall-zh-aishell3.tar.bz2"
    /** Speakers of the AISHELL-3 archive, of which 36 of the 174 trained ones are male. sherpa-onnx
     *  ships no sid -> gender table, but the corpus does: `spk-info.txt` of the AISHELL/AISHELL-3
     *  release annotates gender per SSB id and the model's own `speakers.txt` maps sid -> SSB, so no
     *  listening test is needed. sid 0 is SSB0005 (female), sid 40 is SSB0375 (male), and sid 66, whose
     *  voice the upstream samples use, is SSB0594 and therefore female as well. Synthesized pitch backs
     *  the table up on 172 of 174 ids (a pitch-only cut at 185 Hz): 254 Hz for sid 0, 286 Hz for sid 66
     *  and 136 Hz for sid 40, which is also the steadiest of the 36 male voices. */
    private const val AISHELL3_SPEAKER_FEMALE = 0
    private const val AISHELL3_SPEAKER_MALE = 40

    val ALL: List<TtsVoice> = listOf(
        TtsVoice(
            id = "dmitri", labelRes = R.string.settings_tts_voice_dmitri, url = DMITRI_URL,
            gender = TtsGender.MALE, engine = TtsVoiceEngine.PIPER,
            modelDirId = "dmitri", speakerId = 0, sizeMb = 21, archiveRevision = 2,
        ),
        TtsVoice(
            id = "alena", labelRes = R.string.settings_tts_voice_alena, url = VITS_MULTI_URL,
            gender = TtsGender.FEMALE, engine = TtsVoiceEngine.VITS_MULTI,
            modelDirId = "vits-ru-multi", speakerId = 0, sizeMb = 18,
        ),
        TtsVoice(
            id = "ruslan", labelRes = R.string.settings_tts_voice_ruslan, url = urlFor("ruslan"),
            gender = TtsGender.MALE, engine = TtsVoiceEngine.PIPER,
            modelDirId = "ruslan", speakerId = 0, sizeMb = 21,
        ),
        TtsVoice(
            id = "irina", labelRes = R.string.settings_tts_voice_irina, url = urlFor("irina"),
            gender = TtsGender.FEMALE, engine = TtsVoiceEngine.PIPER,
            modelDirId = "irina", speakerId = 0, sizeMb = 21,
        ),
        TtsVoice(
            id = "mark", labelRes = R.string.settings_tts_voice_mark, url = SUPERTONIC_URL,
            gender = TtsGender.MALE, engine = TtsVoiceEngine.SUPERTONIC,
            modelDirId = "supertonic-ru", speakerId = 7, sizeMb = 145,
            languages = SUPERTONIC_LANGUAGES,
        ),
        TtsVoice(
            id = "sofia", labelRes = R.string.settings_tts_voice_sofia, url = SUPERTONIC_URL,
            gender = TtsGender.FEMALE, engine = TtsVoiceEngine.SUPERTONIC,
            modelDirId = "supertonic-ru", speakerId = 3, sizeMb = 145,
            languages = SUPERTONIC_LANGUAGES,
        ),
        // Both are speakers of one AISHELL-3 archive: the download lands in the same directory and
        // only the sid differs, exactly like mark and sofia share the Supertonic archive.
        TtsVoice(
            id = "aishell3-f", labelRes = R.string.settings_tts_voice_aishell3_f, url = AISHELL3_URL,
            gender = TtsGender.FEMALE, engine = TtsVoiceEngine.VITS_LEXICON,
            modelDirId = "vits-icefall-zh-aishell3", speakerId = AISHELL3_SPEAKER_FEMALE, sizeMb = 30,
            languages = setOf("zh"),
        ),
        TtsVoice(
            id = "aishell3-m", labelRes = R.string.settings_tts_voice_aishell3_m, url = AISHELL3_URL,
            gender = TtsGender.MALE, engine = TtsVoiceEngine.VITS_LEXICON,
            modelDirId = "vits-icefall-zh-aishell3", speakerId = AISHELL3_SPEAKER_MALE, sizeMb = 30,
            languages = setOf("zh"),
        ),
    )

    /** Unknown/corrupted pref value -- including the retired "artem"/"denis" ids --
     *  falls back to the default voice. This IS the prefs migration. */
    fun byId(id: String): TtsVoice =
        ALL.firstOrNull { it.id == id } ?: ALL.first { it.id == DEFAULT_ID }

    fun byGender(gender: TtsGender): List<TtsVoice> = ALL.filter { it.gender == gender }

    fun byGender(gender: TtsGender, language: VoiceLanguage): List<TtsVoice> =
        ALL.filter { it.gender == gender && it.speaks(language) }

    /** The other-gender speaker of the same engine; when the engine has no such speaker
     *  (alena is the sole VITS_MULTI voice), fall back to the first catalog voice of the
     *  other gender (list order puts the defaults first). */
    fun counterpart(voice: TtsVoice): TtsVoice =
        ALL.firstOrNull { it.engine == voice.engine && it.gender != voice.gender }
            ?: ALL.first { it.gender != voice.gender }

    /** Other-gender speaker of the same engine that speaks [language], else the first
     *  other-gender speaker that speaks [language], else the language-agnostic counterpart. */
    fun counterpart(voice: TtsVoice, language: VoiceLanguage): TtsVoice =
        ALL.firstOrNull { it.engine == voice.engine && it.gender != voice.gender && it.speaks(language) }
            ?: ALL.firstOrNull { it.gender != voice.gender && it.speaks(language) }
            ?: counterpart(voice)

    private fun urlFor(id: String) =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-ru_RU-$id-medium-int8.tar.bz2"
}
