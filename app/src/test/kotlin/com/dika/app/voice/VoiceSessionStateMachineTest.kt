package com.dika.app.voice

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceSessionStateMachineTest {

    private fun MutableStateFlow<Boolean>.asSpeaking() = this

    @Test fun `busy gate is single flight and sessionActive covers listening or busy`() = runTest {
        val machine = VoiceSessionStateMachine(this) { MutableStateFlow(false).asSpeaking() }
        assertFalse(machine.sessionActive())
        assertTrue(machine.acquireBusy())
        assertFalse(machine.acquireBusy())
        assertTrue(machine.sessionActive())
        machine.releaseBusy()
        assertFalse(machine.sessionActive())

        machine.setListening(true)
        assertTrue(machine.sessionActive())
        machine.endSession()
        assertFalse(machine.listening.value)
        assertEquals(VoiceUiState.Idle, machine.state.value)
    }

    @Test fun `idle reset returns terminal state to Idle after the delay`() = runTest {
        val machine = VoiceSessionStateMachine(this) { MutableStateFlow(false).asSpeaking() }
        machine.idleResetDelayMs = 100L
        machine.show(VoiceUiState.Done("закрой окна"))
        machine.scheduleIdleReset()
        advanceTimeBy(99L)
        runCurrent()
        assertEquals(VoiceUiState.Done("закрой окна"), machine.state.value)
        advanceTimeBy(2L)
        runCurrent()
        assertEquals(VoiceUiState.Idle, machine.state.value)
    }

    @Test fun `idle reset does not fire while a session is busy`() = runTest {
        val machine = VoiceSessionStateMachine(this) { MutableStateFlow(false).asSpeaking() }
        machine.idleResetDelayMs = 100L
        assertTrue(machine.acquireBusy())
        machine.show(VoiceUiState.NotUnderstood(""))
        machine.scheduleIdleReset()
        advanceTimeBy(150L)
        runCurrent()
        assertEquals(VoiceUiState.NotUnderstood(""), machine.state.value)
        machine.releaseBusy()
        machine.scheduleIdleReset()
        advanceTimeBy(150L)
        runCurrent()
        assertEquals(VoiceUiState.Idle, machine.state.value)
    }

    @Test fun `dialog clear waits for speech to end and can be cancelled by a new utterance`() = runTest {
        val speaking = MutableStateFlow(true)
        val machine = VoiceSessionStateMachine(this) { speaking.asSpeaking() }
        machine.dialogClearDelayMs = 50L
        var cleared = false
        machine.clearDialogHook = { cleared = true }
        machine.scheduleClear("Готово", spoken = true)
        advanceTimeBy(100L)
        runCurrent()
        assertFalse(cleared)

        speaking.value = false
        runCurrent()
        advanceTimeBy(49L)
        runCurrent()
        assertFalse(cleared)
        advanceTimeBy(2L)
        runCurrent()
        assertTrue(cleared)

        cleared = false
        speaking.value = true
        machine.scheduleClear("Готово", spoken = true)
        speaking.value = false
        machine.cancelScheduledClear()
        advanceTimeBy(200L)
        runCurrent()
        assertFalse(cleared)
    }

    @Test fun `unspoken long answer uses reading dwell bounded by the cap`() = runTest {
        val machine = VoiceSessionStateMachine(this) { MutableStateFlow(false).asSpeaking() }
        machine.dialogClearDelayMs = 50L
        assertEquals(50L, machine.readingDwellMs("x", spoken = true))
        assertEquals(600L, machine.readingDwellMs("x".repeat(10), spoken = false))
        assertEquals(30_000L, machine.readingDwellMs("x".repeat(10_000), spoken = false))
    }
}
