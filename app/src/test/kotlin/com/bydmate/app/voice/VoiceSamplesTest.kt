package com.bydmate.app.voice

import android.content.res.AssetFileDescriptor
import android.content.res.AssetManager
import com.bydmate.app.voice.online.OnlineVoiceCatalog
import com.bydmate.app.voice.online.TtsRouter
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.TimeUnit

class VoiceSamplesTest {

    private class QueuedExecutor : AbstractExecutorService() {
        val tasks = ArrayDeque<Runnable>()
        override fun execute(command: Runnable) { tasks.addLast(command) }
        fun drain() { while (tasks.isNotEmpty()) tasks.removeFirst().run() }
        override fun shutdown() = Unit
        override fun shutdownNow(): List<Runnable> = emptyList()
        override fun isShutdown(): Boolean = false
        override fun isTerminated(): Boolean = false
        override fun awaitTermination(timeout: Long, unit: TimeUnit): Boolean = true
    }

    // Missing offline voice sample leaves the Settings «Прослушать» button silent.
    @Test
    fun `every offline voice that speaks Russian has a non-empty sample asset`() {
        val russianVoices = TtsVoiceCatalog.ALL.filter { it.speaks(VoiceLanguage.RU) }
        assertTrue("no Russian voice left in the catalog", russianVoices.isNotEmpty())
        for (voice in russianVoices) {
            val path = VoiceSamples.assetPath(TtsRouter.OFFLINE, voice.id, VoiceLanguage.RU)
            assertNotNull("Missing assetPath for offline/${voice.id}", path)
            val file = File("src/main/assets", path!!)
            assertTrue("Sample missing or empty for offline/${voice.id}: ${file.path}", file.isFile && file.length() > 0)
        }
    }

    // The Chinese pair ships without a recording: Settings falls back to synthesizing the preview
    // line through the offline engine, and an asset path into the Russian folder would be a lie.
    @Test
    fun `chinese voices resolve to no russian sample and to a chinese path with no asset`() {
        for (id in listOf("aishell3-f", "aishell3-m")) {
            assertNull(VoiceSamples.assetPath(TtsRouter.OFFLINE, id, VoiceLanguage.RU))
            val path = VoiceSamples.assetPath(TtsRouter.OFFLINE, id, VoiceLanguage.ZH)
            assertEquals("voice_samples/zh/offline/$id.ogg", path)
            assertFalse(File("src/main/assets", path!!).isFile)
        }
    }

    // Missing online voice sample leaves the Gemini or Seed «Прослушать» button silent.
    @Test
    fun `every Gemini and Seed catalog voice has a non-empty sample asset`() {
        for (source in listOf(OnlineVoiceCatalog.GEMINI, OnlineVoiceCatalog.SEED)) {
            for (voice in OnlineVoiceCatalog.voices(source)) {
                val path = VoiceSamples.assetPath(source, voice.id, VoiceLanguage.RU)
                assertNotNull("Missing assetPath for $source/${voice.id}", path)
                val file = File("src/main/assets", path!!)
                assertTrue("Sample missing or empty for $source/${voice.id}: ${file.path}", file.isFile && file.length() > 0)
            }
        }
    }

    // Wrong assetPath mapping would play the wrong file or try to load a non-existent MiniMax asset.
    @Test
    fun `assetPath maps known sources to ogg paths and returns null for minimax or unknown`() {
        assertNull(VoiceSamples.assetPath("minimax", "x", VoiceLanguage.RU))
        assertNull(VoiceSamples.assetPath("garbage", "x", VoiceLanguage.RU))
        assertEquals("voice_samples/offline/dmitri.ogg", VoiceSamples.assetPath("offline", "dmitri", VoiceLanguage.RU))
        assertEquals(
            "voice_samples/seed/multi_male_pavel_v3_uranus_bigtts.ogg",
            VoiceSamples.assetPath("seed", "multi_male_pavel_v3_uranus_bigtts", VoiceLanguage.RU),
        )
    }

    @Test
    fun `every non-Russian Supertonic language has non-empty mark and sofia sample assets`() {
        val languages = VoiceLanguage.entries.filter { it != VoiceLanguage.RU && it.supertonicLang != null }
        for (lang in languages) {
            for (id in listOf("mark", "sofia")) {
                val path = VoiceSamples.assetPath(TtsRouter.OFFLINE, id, lang)
                assertEquals("voice_samples/${lang.code}/offline/$id.ogg", path)
                val file = File("src/main/assets", path!!)
                assertTrue(
                    "Sample missing or empty for ${lang.code}/offline/$id: ${file.path}",
                    file.isFile && file.length() > 0,
                )
            }
        }
    }

    @Test
    fun `Russian assetPath stays unchanged for offline, gemini, and seed`() {
        assertEquals("voice_samples/offline/mark.ogg", VoiceSamples.assetPath("offline", "mark", VoiceLanguage.RU))
        assertEquals("voice_samples/gemini/Kore.ogg", VoiceSamples.assetPath("gemini", "Kore", VoiceLanguage.RU))
        assertEquals(
            "voice_samples/seed/multi_male_pavel_v3_uranus_bigtts.ogg",
            VoiceSamples.assetPath("seed", "multi_male_pavel_v3_uranus_bigtts", VoiceLanguage.RU),
        )
    }

    @Test
    fun `assetPath returns null when voice or source has no sample for the language`() {
        assertNull(VoiceSamples.assetPath("offline", "dmitri", VoiceLanguage.EN))
        assertNull(VoiceSamples.assetPath("offline", "mark", VoiceLanguage.KK))
        assertNull(VoiceSamples.assetPath("gemini", "Kore", VoiceLanguage.EN))
        assertNull(VoiceSamples.assetPath("seed", "multi_male_pavel_v3_uranus_bigtts", VoiceLanguage.DE))
        assertNull(VoiceSamples.assetPath("minimax", "x", VoiceLanguage.RU))
    }

    @Test
    fun `stop before executor runs decode prevents playPcm`() {
        val afd = mockk<AssetFileDescriptor>(relaxed = true)
        val assets = mockk<AssetManager> {
            every { openFd("voice_samples/offline/dmitri.ogg") } returns afd
        }
        val ttsEngine = mockk<TtsEngine>(relaxed = true)
        val executor = QueuedExecutor()
        val samples = AssetVoiceSamples(assets, ttsEngine, executor)

        assertTrue(samples.play(TtsRouter.OFFLINE, "dmitri", VoiceLanguage.RU))
        assertEquals(1, executor.tasks.size)

        samples.stop()
        executor.drain()

        verify(exactly = 0) { ttsEngine.playPcm(any(), any()) }
        verify(exactly = 0) { afd.fileDescriptor }
        verify(exactly = 1) { afd.close() }
    }
}
