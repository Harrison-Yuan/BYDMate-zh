package com.dika.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AsrModelSpecTest {

    @Test
    fun `GIGAAM_V3_RU and GIGAAM_V4_RU_EN match expected metadata and thresholds`() {
        val v3 = AsrModelSpec.GIGAAM_V3_RU
        assertEquals("gigaam-v3-ru", v3.id)
        assertEquals("gigaam-v3-ru", v3.dirName)
        assertEquals(
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/" +
                "sherpa-onnx-nemo-ctc-giga-am-v3-russian-2025-12-16.tar.bz2",
            v3.url,
        )
        assertEquals(226L * 1024 * 1024, v3.archiveBytes)
        assertNull(v3.archiveSha256)
        assertEquals(226, v3.sizeMb)
        assertEquals(226L * 1024 * 1024 * 22 / 10, v3.requiredFreeBytes)
        assertEquals(AsrModelKind.NEMO, v3.kind)

        val v4 = AsrModelSpec.GIGAAM_V4_RU_EN
        assertEquals("gigaam-v4-ru-en", v4.id)
        assertEquals("gigaam-v4-ru-en", v4.dirName)
        assertEquals(
            "https://github.com/AndyShaman/DiKa/releases/download/asr-gigaam-v4/" +
                "sherpa-onnx-nemo-ctc-gigaam-v4-ru-en-int8.tar.bz2",
            v4.url,
        )
        assertEquals(160_261_337L, v4.archiveBytes)
        assertEquals("6191bd6a3f666b4cdeb449d7629b08875de0aaf40afd512426fc27a31b3d064e", v4.archiveSha256)
        assertEquals(153, v4.sizeMb)
        assertEquals(450L * 1024 * 1024, v4.requiredFreeBytes)
        assertEquals(AsrModelKind.NEMO, v4.kind)
    }

    @Test
    fun `CANARY_ES matches expected metadata, pinned sha256, and ALL list`() {
        val canary = AsrModelSpec.CANARY_ES
        assertEquals("canary-es", canary.id)
        assertEquals("canary-es", canary.dirName)
        assertEquals(
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/" +
                "sherpa-onnx-nemo-canary-180m-flash-en-es-de-fr-int8.tar.bz2",
            canary.url,
        )
        assertEquals(153_692_328L, canary.archiveBytes)
        assertEquals("7a38ed8b13f014ad632b09ff8d22e0c6f1359dd046af9235d281dfae841b9ab9", canary.archiveSha256)
        assertEquals(147, canary.sizeMb)
        assertEquals(380L * 1024 * 1024, canary.requiredFreeBytes)
        assertEquals(AsrModelKind.CANARY, canary.kind)
        assertEquals(
            listOf(
                AsrModelSpec.GIGAAM_V3_RU,
                AsrModelSpec.GIGAAM_V4_RU_EN,
                AsrModelSpec.CANARY_ES,
                AsrModelSpec.SENSEVOICE_ZH,
                AsrModelSpec.PARAFORMER_ZH_SMALL,
            ),
            AsrModelSpec.ALL,
        )
    }

    @Test
    fun `chinese specs point at the int8 archives and size their free-space budget`() {
        val sv = AsrModelSpec.SENSEVOICE_ZH
        assertEquals("sensevoice-zh", sv.id)
        assertEquals("sensevoice-zh", sv.dirName)
        assertEquals(
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/" +
                "sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17.tar.bz2",
            sv.url,
        )
        // Not pinned: the archive lives upstream, so integrity comes from the hash recorded
        // after the first successful native load (GigaAmModelManager.recordIntegrityIfMissing).
        assertNull(sv.archiveSha256)
        assertEquals(155, sv.sizeMb)
        assertTrue(sv.requiredFreeBytes > sv.archiveBytes * 2)
        assertEquals(AsrModelKind.SENSE_VOICE, sv.kind)

        val small = AsrModelSpec.PARAFORMER_ZH_SMALL
        assertEquals("paraformer-zh-small", small.id)
        assertEquals(
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/" +
                "sherpa-onnx-paraformer-zh-small-2024-03-09.tar.bz2",
            small.url,
        )
        assertNull(small.archiveSha256)
        assertEquals(74, small.sizeMb)
        assertTrue(small.requiredFreeBytes > small.archiveBytes * 2)
        assertEquals(AsrModelKind.PARAFORMER, small.kind)
    }

    @Test
    fun `runnableForLanguage runs Paraformer-small by default and SenseVoice once it is installed`() {
        val zh = VoiceLanguage.ZH
        assertTrue(AsrModelSpec.runnableForLanguage(zh) { false } === AsrModelSpec.PARAFORMER_ZH_SMALL)
        assertTrue(
            AsrModelSpec.runnableForLanguage(zh) { it == AsrModelSpec.PARAFORMER_ZH_SMALL } ===
                AsrModelSpec.PARAFORMER_ZH_SMALL,
        )
        assertTrue(
            AsrModelSpec.runnableForLanguage(zh) { it == AsrModelSpec.SENSEVOICE_ZH } ===
                AsrModelSpec.SENSEVOICE_ZH,
        )
        assertTrue(
            AsrModelSpec.runnableForLanguage(zh) {
                it == AsrModelSpec.SENSEVOICE_ZH || it == AsrModelSpec.PARAFORMER_ZH_SMALL
            } === AsrModelSpec.SENSEVOICE_ZH,
        )
    }

    @Test
    fun `upgradeForLanguage offers SenseVoice for Chinese only`() {
        assertTrue(AsrModelSpec.upgradeForLanguage(VoiceLanguage.ZH) === AsrModelSpec.SENSEVOICE_ZH)
        listOf(
            VoiceLanguage.RU,
            VoiceLanguage.EN,
            VoiceLanguage.ES,
            VoiceLanguage.PL,
            VoiceLanguage.DE,
        ).forEach { lang ->
            assertNull(lang.name, AsrModelSpec.upgradeForLanguage(lang))
        }
    }

    @Test
    fun `forLanguage maps RU and EN to v4, ES to CANARY_ES, ZH to Paraformer-small, and online languages to null`() {
        assertEquals(AsrModelSpec.GIGAAM_V4_RU_EN, AsrModelSpec.forLanguage(VoiceLanguage.RU))
        assertEquals(AsrModelSpec.GIGAAM_V4_RU_EN, AsrModelSpec.forLanguage(VoiceLanguage.EN))
        assertEquals(AsrModelSpec.CANARY_ES, AsrModelSpec.forLanguage(VoiceLanguage.ES))
        assertEquals(AsrModelSpec.PARAFORMER_ZH_SMALL, AsrModelSpec.forLanguage(VoiceLanguage.ZH))
        listOf(
            VoiceLanguage.PL,
            VoiceLanguage.RO,
            VoiceLanguage.UK,
            VoiceLanguage.KK,
            VoiceLanguage.UZ,
            VoiceLanguage.AR,
            VoiceLanguage.DE,
            VoiceLanguage.TR,
        ).forEach { lang ->
            assertNull(lang.name, AsrModelSpec.forLanguage(lang))
        }
    }
}
