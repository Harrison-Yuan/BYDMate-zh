package com.bydmate.app.ui.settings

import com.bydmate.app.data.autoservice.AdbVerdict
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.hasOfflineCommands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks the two judgements the assistant console is built on: the order the prerequisites are checked
 * in, and which of them stop the voice loop outright instead of merely degrading it.
 */
class VoiceReadinessTest {

    private val allGreen = ReadinessInput(
        serviceRunning = true,
        adbVerdict = AdbVerdict.OK,
        adbChecking = false,
        keyInterceptorLive = true,
        microphoneGranted = true,
        overlayGranted = true,
        nativeAssistantOff = true,
        language = VoiceLanguage.ZH,
        recognitionModelMissing = false,
        speechDetectorMissing = false,
        ttsVoiceMissing = false,
        agentEnabled = true,
        agentConnConfigured = true,
    )

    private fun ready(changes: ReadinessInput.() -> ReadinessInput = { this }): VoiceReadiness =
        voiceReadiness(allGreen.changes())

    private fun VoiceReadiness.statusOf(item: ReadinessItem): ReadinessStatus =
        rows.first { it.item == item }.status

    @Test
    fun `a fully wired loop reports ready with no blocker`() {
        val readiness = ready()
        assertNull(readiness.blocker)
        assertEquals(9, readiness.rows.size)
        assertEquals(0, readiness.pending.size + readiness.degraded.size)
    }

    @Test
    fun `the earliest break in the chain is the one named`() {
        // The headline names the first blocking row, so a stopped service must outrank a dead key or a
        // denied microphone: with nothing running, those other fixes are pointless until it starts.
        val readiness = ready {
            copy(serviceRunning = false, keyInterceptorLive = false, microphoneGranted = false)
        }
        assertEquals(ReadinessItem.SERVICE, readiness.blocker?.item)
        assertEquals(ReadinessStatus.BLOCKING, readiness.statusOf(ReadinessItem.KEY_INTERCEPTOR))
        assertEquals(ReadinessStatus.BLOCKING, readiness.statusOf(ReadinessItem.MICROPHONE))
    }

    @Test
    fun `a dead key interceptor blocks the loop because there is no other way in`() {
        // There is no wake word and no on-screen start button, so this is the one prerequisite whose
        // absence makes the product unreachable rather than merely worse.
        val readiness = ready { copy(keyInterceptorLive = false) }
        assertEquals(ReadinessStatus.BLOCKING, readiness.statusOf(ReadinessItem.KEY_INTERCEPTOR))
        assertEquals(ReadinessItem.KEY_INTERCEPTOR, readiness.blocker?.item)
    }

    @Test
    fun `a stock assistant left enabled only degrades the loop`() {
        // BYDMate swallows both edges of the voice keycode, so its own session still starts. The stock
        // assistant can only answer on the paths BYDMate does not claim.
        val readiness = ready { copy(nativeAssistantOff = false) }
        assertEquals(ReadinessStatus.DEGRADED, readiness.statusOf(ReadinessItem.NATIVE_ASSISTANT))
        assertNull(readiness.blocker)
    }

    @Test
    fun `a missing overlay grant degrades instead of blocking`() {
        // Without it the listening pill is invisible and the dangerous actions refuse, but closing a
        // window or setting the temperature still works.
        val readiness = ready { copy(overlayGranted = false) }
        assertEquals(ReadinessStatus.DEGRADED, readiness.statusOf(ReadinessItem.OVERLAY))
        assertNull(readiness.blocker)
    }

    @Test
    fun `a missing voice only costs the spoken reply`() {
        val readiness = ready { copy(ttsVoiceMissing = true) }
        assertEquals(ReadinessStatus.DEGRADED, readiness.statusOf(ReadinessItem.SPEECH))
        assertNull(readiness.blocker)
    }

    @Test
    fun `a missing recognizer blocks even an offline language`() {
        // The phrase table is matched against a transcript, so with no model there is nothing to match.
        VoiceLanguage.entries.forEach { language ->
            val readiness = ready { copy(language = language, recognitionModelMissing = true) }
            assertEquals(
                "language ${language.code}",
                ReadinessStatus.BLOCKING,
                readiness.statusOf(ReadinessItem.RECOGNITION),
            )
        }
    }

    @Test
    fun `a missing VAD blocks the recognition row too`() {
        val readiness = ready { copy(speechDetectorMissing = true) }
        assertEquals(ReadinessStatus.BLOCKING, readiness.statusOf(ReadinessItem.RECOGNITION))
    }

    @Test
    fun `no ADB verdict yet while a check runs is pending, not a failure`() {
        val readiness = ready { copy(adbVerdict = null, adbChecking = true) }
        assertEquals(ReadinessStatus.PENDING, readiness.statusOf(ReadinessItem.ADB_CHANNEL))
        assertNull("a check in flight must not be reported as broken", readiness.blocker)
    }

    @Test
    fun `a silent ADB channel with no check running blocks the loop`() {
        // Every vehicle read and write goes through the daemon, so the assistant would be answering
        // from nothing at all.
        val readiness = ready { copy(adbVerdict = null, adbChecking = false) }
        assertEquals(ReadinessStatus.BLOCKING, readiness.statusOf(ReadinessItem.ADB_CHANNEL))
        assertEquals(ReadinessItem.ADB_CHANNEL, readiness.blocker?.item)
    }

    @Test
    fun `every non-OK ADB verdict blocks`() {
        listOf(AdbVerdict.NOT_ENABLED, AdbVerdict.OFF_AFTER_REBOOT, AdbVerdict.NO_ACCESS, AdbVerdict.HELPER_DOWN)
            .forEach { verdict ->
                val readiness = ready { copy(adbVerdict = verdict) }
                assertEquals(
                    "verdict $verdict",
                    ReadinessStatus.BLOCKING,
                    readiness.statusOf(ReadinessItem.ADB_CHANNEL),
                )
            }
    }

    @Test
    fun `an agent left off is fine for a language with a phrase table, fatal without one`() {
        // The line between "vehicle commands only" and a dead assistant: RU/EN/ES/ZH answer from their
        // built-in table, every other language sends each phrase to the agent.
        val offlineLanguages = VoiceLanguage.entries.filter { it.hasOfflineCommands }
        val cloudLanguages = VoiceLanguage.entries.toSet() - offlineLanguages.toSet()
        assertTrue("expected both kinds to exist", offlineLanguages.isNotEmpty() && cloudLanguages.isNotEmpty())

        offlineLanguages.forEach { language ->
            val readiness = ready { copy(language = language, agentEnabled = false) }
            assertEquals("language ${language.code}", ReadinessStatus.READY, readiness.statusOf(ReadinessItem.AGENT))
            assertNull(readiness.blocker)
        }
        cloudLanguages.forEach { language ->
            val readiness = ready { copy(language = language, agentEnabled = false) }
            assertEquals(
                "language ${language.code}",
                ReadinessStatus.BLOCKING,
                readiness.statusOf(ReadinessItem.AGENT),
            )
        }
    }

    @Test
    fun `an agent switched on without a usable connection only degrades`() {
        // Phrases the built-in table covers still work; only the open-ended ones are lost.
        val readiness = ready { copy(agentEnabled = true, agentConnConfigured = false) }
        assertEquals(ReadinessStatus.DEGRADED, readiness.statusOf(ReadinessItem.AGENT))
        assertNull(readiness.blocker)
    }

    @Test
    fun `degraded rows are listed for the softer headline`() {
        val readiness = ready { copy(overlayGranted = false, ttsVoiceMissing = true) }
        assertEquals(listOf(ReadinessItem.OVERLAY, ReadinessItem.SPEECH), readiness.degraded.map { it.item })
        assertNull(readiness.blocker)
    }
}
