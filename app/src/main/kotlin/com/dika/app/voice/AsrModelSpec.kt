package com.dika.app.voice

/**
 * Which sherpa-onnx offline recognizer family a model feeds: the config block the recognizer is
 * built with, and which files inside the unpacked archive have to be present.
 */
enum class AsrModelKind { NEMO, CANARY, SENSE_VOICE, PARAFORMER }

/**
 * On-device speech-recognition model descriptor (sherpa-onnx nemo-ctc, Canary, SenseVoice or
 * Paraformer archive). Each spec unpacks into `filesDir/asr/<dirName>` and shares
 * `filesDir/asr/silero_vad.onnx`.
 */
@Suppress("LongParameterList")
data class AsrModelSpec(
    val id: String,
    val dirName: String,
    val url: String,
    val archiveBytes: Long,
    val archiveSha256: String?,
    val sizeMb: Int,
    val requiredFreeBytes: Long,
    val kind: AsrModelKind = AsrModelKind.NEMO,
) {
    companion object {
        val GIGAAM_V3_RU = AsrModelSpec(
            id = "gigaam-v3-ru",
            dirName = "gigaam-v3-ru",
            url = GigaAmModelManager.MODEL_URL,
            archiveBytes = GigaAmModelManager.MODEL_ARCHIVE_BYTES,
            archiveSha256 = null,
            sizeMb = 226,
            requiredFreeBytes = GigaAmModelManager.REQUIRED_FREE_BYTES,
        )

        val GIGAAM_V4_RU_EN = AsrModelSpec(
            id = "gigaam-v4-ru-en",
            dirName = "gigaam-v4-ru-en",
            url = "https://github.com/AndyShaman/DiKa/releases/download/asr-gigaam-v4/" +
                "sherpa-onnx-nemo-ctc-gigaam-v4-ru-en-int8.tar.bz2",
            archiveBytes = 160_261_337L,
            archiveSha256 = "6191bd6a3f666b4cdeb449d7629b08875de0aaf40afd512426fc27a31b3d064e",
            sizeMb = 153,
            requiredFreeBytes = 450L * 1024 * 1024,
        )

        val CANARY_ES = AsrModelSpec(
            id = "canary-es",
            dirName = "canary-es",
            url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/" +
                "sherpa-onnx-nemo-canary-180m-flash-en-es-de-fr-int8.tar.bz2",
            archiveBytes = 153_692_328L,
            archiveSha256 = "7a38ed8b13f014ad632b09ff8d22e0c6f1359dd046af9235d281dfae841b9ab9",
            sizeMb = 147,
            requiredFreeBytes = 380L * 1024 * 1024,
            kind = AsrModelKind.CANARY,
        )

        /**
         * Chinese recognition target: SenseVoice-Small int8. Chosen over Paraformer-large because
         * it reads Mandarin plus accents and road noise better at a comparable speed (official RTF
         * 0.10 on a Cortex-A76 core, 0.26 on an A55 pair), and because inverse text normalization
         * turns «二十二度» into "22 度" on the spot, which is what a phrase table and the number
         * slots need. The upstream archive is int8-only, so it is pulled from k2-fsa as it stands.
         */
        val SENSEVOICE_ZH = AsrModelSpec(
            id = "sensevoice-zh",
            dirName = "sensevoice-zh",
            url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/" +
                "sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17.tar.bz2",
            archiveBytes = 163_002_883L,
            archiveSha256 = null,
            sizeMb = 155,
            requiredFreeBytes = 520L * 1024 * 1024,
            kind = AsrModelKind.SENSE_VOICE,
        )

        /**
         * Small Chinese fallback (74 MB download) for head units that cannot free the space
         * SenseVoice needs -- the same two-tier shape as GigaAM v4 over v3: [runnableForLanguage]
         * runs this one while the target model is still missing. Bilingual Chinese + English,
         * also covers Sichuan / Tianjin / Henan accents.
         */
        val PARAFORMER_ZH_SMALL = AsrModelSpec(
            id = "paraformer-zh-small",
            dirName = "paraformer-zh-small",
            url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/" +
                "sherpa-onnx-paraformer-zh-small-2024-03-09.tar.bz2",
            archiveBytes = 77_920_048L,
            archiveSha256 = null,
            sizeMb = 74,
            requiredFreeBytes = 190L * 1024 * 1024,
            kind = AsrModelKind.PARAFORMER,
        )

        val ALL: List<AsrModelSpec> = listOf(
            GIGAAM_V3_RU,
            GIGAAM_V4_RU_EN,
            CANARY_ES,
            SENSEVOICE_ZH,
            PARAFORMER_ZH_SMALL,
        )

        fun byId(id: String?): AsrModelSpec? = ALL.firstOrNull { it.id == id }

        /** Target recognition model for [language], or null when [language] uses cloud transcription. */
        fun forLanguage(language: VoiceLanguage): AsrModelSpec? = when (language) {
            VoiceLanguage.RU, VoiceLanguage.EN -> GIGAAM_V4_RU_EN
            VoiceLanguage.ES -> CANARY_ES
            VoiceLanguage.ZH -> PARAFORMER_ZH_SMALL
            else -> null
        }

        /**
         * The better Chinese recogniser, offered as an upgrade rather than the default: it is twice
         * the download and needs twice the free space, which a head unit should not have to give up
         * before it can answer its first command.
         */
        fun upgradeForLanguage(language: VoiceLanguage): AsrModelSpec? = when (language) {
            VoiceLanguage.ZH -> SENSEVOICE_ZH
            else -> null
        }

        /**
         * Recognition model to run for [language] given what is ready on disk:
         * Chinese runs SenseVoice once it arrives, and the smaller Paraformer until then.
         * Russian runs v4 once ready, keeps running an existing v3 install until v4 arrives,
         * and otherwise targets v4. Every other language runs [forLanguage].
         */
        fun runnableForLanguage(
            language: VoiceLanguage,
            isReady: (AsrModelSpec) -> Boolean,
        ): AsrModelSpec? {
            val target = forLanguage(language) ?: return null
            // The upgrade is probed first because it beats the default outright. Readiness checks
            // hit the disk, and callers poll them per session, so nothing further is probed once
            // one of the two answers.
            val upgrade = upgradeForLanguage(language)
            if (upgrade != null && isReady(upgrade)) return upgrade
            val fallback = when (language) {
                VoiceLanguage.RU -> GIGAAM_V3_RU
                else -> return target
            }
            return if (isReady(target) || !isReady(fallback)) target else fallback
        }
    }
}
