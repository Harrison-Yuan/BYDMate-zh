package com.dika.app.data.vehicle

import android.content.pm.PackageManager
import com.dika.app.helper.HelperBinderProtocol
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The wake-word takeover sequence: disable, kill, guard — and what each step's failure means for the
 * caller that decides whether the wake word may listen at all.
 */
class AssistantTakeoverTest {

    private val helper = mockk<HelperClient>(relaxed = true)
    // The family read as "nothing installed" keeps NativeAssistant on its single-package branch.
    private val pm: PackageManager = mockk<PackageManager>().also {
        every { it.getApplicationEnabledSetting(any()) } throws IllegalArgumentException("Unknown package")
    }

    private fun assistantAnswers(
        hideOk: Boolean = true,
        restoreOk: Boolean = true,
        kill: Boolean = true,
        guard: Boolean = true,
    ) {
        coEvery { helper.setAppHidden(NativeAssistant.AUTOVOICE, true) } returns hideOk
        coEvery { helper.setAppHidden(NativeAssistant.AUTOVOICE, false) } returns restoreOk
        coEvery { helper.killNativeAssistant() } returns kill
        coEvery { helper.setAssistantGuard(any()) } returns guard
    }

    @Test fun `engage disables, then kills the running engine, then arms the guard`() = runTest {
        assistantAnswers()

        assertTrue(AssistantTakeover.engage(helper, pm, userDisabled = false))

        coVerifyOrder {
            helper.setAppHidden(NativeAssistant.AUTOVOICE, true)
            helper.killNativeAssistant()
            helper.setAssistantGuard(HelperBinderProtocol.GUARD_ARM)
        }
    }

    @Test fun `a family the daemon will not disable is never reported as taken over`() = runTest {
        assistantAnswers(hideOk = false)

        assertFalse(AssistantTakeover.engage(helper, pm, userDisabled = false))

        // Without the state change there is nothing to kill: the daemon call would be a wasted
        // force-stop of an assistant that is still the driver's only voice.
        coVerify(exactly = 0) { helper.killNativeAssistant() }
        coVerify(exactly = 0) { helper.setAssistantGuard(any()) }
    }

    @Test fun `an engine that stays running fails the takeover and never arms the guard`() = runTest {
        // The stock engine still holds the microphone: waking our own word on top of it is exactly the
        // coexistence the product rule forbids, so the caller must see a failed takeover.
        assistantAnswers(kill = false)

        assertFalse(AssistantTakeover.engage(helper, pm, userDisabled = false))

        coVerify(exactly = 0) { helper.setAssistantGuard(any()) }
    }

    @Test fun `a guard the daemon refuses fails the takeover`() = runTest {
        assistantAnswers(guard = false)

        assertFalse(AssistantTakeover.engage(helper, pm, userDisabled = false))
    }

    @Test fun `the driver's own disable choice leaves the guard disarmed`() = runTest {
        // Quitting DiKa must not undo a choice the driver made on purpose, so nothing is armed to
        // restore the assistant when the process dies.
        assistantAnswers()

        assertTrue(AssistantTakeover.engage(helper, pm, userDisabled = true))

        coVerify(exactly = 0) { helper.setAssistantGuard(any()) }
    }

    @Test fun `release disarms the guard and restores a driver who never opted out`() = runTest {
        assistantAnswers()

        assertTrue(AssistantTakeover.release(helper, pm, userDisabled = false))

        coVerifyOrder {
            helper.setAssistantGuard(HelperBinderProtocol.GUARD_DISARM)
            helper.setAppHidden(NativeAssistant.AUTOVOICE, false)
        }
    }

    @Test fun `release of a takeover keeps the assistant disabled for a driver who opted out`() = runTest {
        coEvery { helper.setAppHidden(NativeAssistant.AUTOVOICE, true) } returns true
        coEvery { helper.setAssistantGuard(HelperBinderProtocol.GUARD_DISARM) } returns true

        assertTrue(AssistantTakeover.release(helper, pm, userDisabled = true))

        coVerify(exactly = 1) { helper.setAppHidden(NativeAssistant.AUTOVOICE, true) }
        coVerify(exactly = 0) { helper.setAppHidden(NativeAssistant.AUTOVOICE, false) }
    }

    @Test fun `a guard left armed by an earlier choice is always disarmed`() = runTest {
        coEvery { helper.setAppHidden(NativeAssistant.AUTOVOICE, true) } returns true
        coEvery { helper.setAssistantGuard(any()) } returns true

        AssistantTakeover.release(helper, pm, userDisabled = true)

        coVerify(exactly = 1) { helper.setAssistantGuard(HelperBinderProtocol.GUARD_DISARM) }
    }

    // --- The exit path: one call, the daemon owns the spawns, the dying app owns nothing. ---

    @Test fun `exit handback asks the daemon to restore and touches no package state`() = runTest {
        assistantAnswers()

        assertTrue(AssistantTakeover.exitHandback(helper, restoreAssistant = true))

        coVerify(exactly = 1) { helper.setAssistantGuard(HelperBinderProtocol.GUARD_RELEASE) }
        // The whole point: no pm sequence for an app that may not survive one, and no Room read.
        coVerify(exactly = 0) { helper.setAppHidden(any(), any()) }
        coVerify(exactly = 0) { helper.killNativeAssistant() }
    }

    @Test fun `exit handback for a driver who disabled the assistant on purpose only disarms`() = runTest {
        assistantAnswers()

        assertTrue(AssistantTakeover.exitHandback(helper, restoreAssistant = false))

        coVerify(exactly = 1) { helper.setAssistantGuard(HelperBinderProtocol.GUARD_DISARM) }
        coVerify(exactly = 0) { helper.setAssistantGuard(HelperBinderProtocol.GUARD_RELEASE) }
        coVerify(exactly = 0) { helper.setAppHidden(any(), any()) }
    }
}
