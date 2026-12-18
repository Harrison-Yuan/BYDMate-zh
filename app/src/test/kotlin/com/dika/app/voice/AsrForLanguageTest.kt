package com.dika.app.voice

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AsrForLanguageTest {

    private fun modelsWith(target: GigaAmModelManager, upgrade: GigaAmModelManager) = AsrModels { spec ->
        if (spec == AsrModelSpec.SENSEVOICE_ZH) upgrade else target
    }

    @Test
    fun `english checks the running model only and downloads the bilingual paraformer`() = runTest {
        val small = mockk<GigaAmModelManager>(relaxed = true)
        val sense = mockk<GigaAmModelManager>(relaxed = true)
        every { small.isReady() } returnsMany listOf(false, true)
        coEvery { small.download(any()) } returns Result.success(Unit)
        val models = modelsWith(small, sense)

        assertFalse(recognitionReadyFor(VoiceLanguage.EN, models))
        assertTrue(recognitionReadyFor(VoiceLanguage.EN, models))
        // The upgrade archive is probed first (once per check), but the download still targets the default.
        verify(exactly = 2) { sense.isReady() }
        verify(exactly = 0) { sense.isVadReady() }

        val result = downloadRecognitionFor(VoiceLanguage.EN, models) { _: GigaAmModelManager.Phase, _: Int -> }

        assertTrue(result.isSuccess)
        coVerify(exactly = 1) { small.download(any()) }
        coVerify(exactly = 0) { sense.download(any()) }
        coVerify(exactly = 0) { small.downloadVad(any()) }
    }

    @Test
    fun `chinese checks the running model only and downloads the bilingual paraformer`() = runTest {
        val small = mockk<GigaAmModelManager>(relaxed = true)
        val sense = mockk<GigaAmModelManager>(relaxed = true)
        coEvery { small.download(any()) } returns Result.success(Unit)
        val models = modelsWith(small, sense)

        every { small.isReady() } returns false
        assertFalse(recognitionReadyFor(VoiceLanguage.ZH, models))

        every { small.isReady() } returns true
        assertTrue(recognitionReadyFor(VoiceLanguage.ZH, models))

        val result = downloadRecognitionFor(VoiceLanguage.ZH, models) { _: GigaAmModelManager.Phase, _: Int -> }

        assertTrue(result.isSuccess)
        coVerify(exactly = 1) { small.download(any()) }
        coVerify(exactly = 0) { sense.download(any()) }
        coVerify(exactly = 0) { small.downloadVad(any()) }
    }

    @Test
    fun `cloud-only language checks vad readiness and downloads vad only`() = runTest {
        val sense = mockk<GigaAmModelManager>(relaxed = true)
        val vad = mockk<GigaAmModelManager>(relaxed = true)
        every { vad.isVadReady() } returnsMany listOf(false, true)
        coEvery { vad.downloadVad(any()) } returns Result.success(Unit)
        // The VAD owner is the manager of the default archive.
        val models = AsrModels { spec -> if (spec == AsrModelSpec.SENSEVOICE_ZH) sense else vad }

        assertFalse(recognitionReadyFor(VoiceLanguage.PL, models))
        assertTrue(recognitionReadyFor(VoiceLanguage.PL, models))
        verify(exactly = 0) { sense.isReady() }
        verify(exactly = 0) { vad.isReady() }

        val result = downloadRecognitionFor(VoiceLanguage.PL, models) { _: GigaAmModelManager.Phase, _: Int -> }

        assertTrue(result.isSuccess)
        coVerify(exactly = 1) { vad.downloadVad(any()) }
        coVerify(exactly = 0) { vad.download(any()) }
        coVerify(exactly = 0) { sense.download(any()) }
    }
}
