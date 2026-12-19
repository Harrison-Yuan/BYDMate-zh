package com.dika.app.data.vehicle

import android.content.pm.PackageManager
import android.util.Log
import com.dika.app.diagnostics.Trace
import com.dika.app.diagnostics.TraceArea
import com.dika.app.helper.HelperBinderProtocol
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The wake-word takeover. DiKa keeps the stock BYD assistant down for exactly as long as its own wake
 * word listens, and hands the car back when it stops. The two engines are mutually exclusive on
 * purpose: one microphone, one assistant answering the voice key, and a driver who says one wake word
 * must not get two answers.
 *
 * [NativeAssistant] is the state (the `pm disable-user` pair the driver's own toggle uses); this adds
 * the two things the wake word needs on top of it:
 * - the kill, so the takeover is hot. `pm disable-user` decides the next start, while the engine that
 *   is already up keeps holding the mic until it dies — without this, enabling the wake word would
 *   mean "works after you reboot".
 * - the guard, so quitting is a real restore. The app process cannot clean up after its own crash or
 *   swipe-away; the daemon's client-death callback can.
 *
 * [userDisabled] — the driver's own "disable built-in voice assistant" choice — is what the takeover
 * returns TO. Turning the wake word off while that toggle is on leaves the assistant disabled, exactly
 * as the driver asked, and the guard stays disarmed so quitting DiKa never quietly undoes it.
 */
object AssistantTakeover {
    // The wake feature's own log tag: detector, loop and takeover in one captured stream.
    private const val TAG = "WakeWord"
    private const val ACTION_TAKE = "wake-takeover"

    private val mutex = Mutex()

    /**
     * Holds the stock assistant down and guards the handback. True only when the assistant channel
     * answered every step; until then the caller must not let the wake word listen, or two engines
     * are awake at once — the one state this feature is forbidden to produce.
     */
    suspend fun engage(
        helperClient: HelperClient,
        packageManager: PackageManager,
        userDisabled: Boolean,
    ): Boolean = mutex.withLock {
        val disabled = NativeAssistant.setDisabled(helperClient, packageManager, disabled = true)
        // A daemon too old for the kill means the engine stays alive until reboot: report it as a
        // failed takeover instead of claiming a hot switch that never happened.
        val killed = disabled && helperClient.killNativeAssistant()
        val guarded = !killed || userDisabled || helperClient.setAssistantGuard(HelperBinderProtocol.GUARD_ARM)
        val ok = killed && guarded
        Log.i(TAG, "takeover engage: disabled=$disabled killed=$killed guarded=$guarded user_choice=$userDisabled")
        Trace.event(TraceArea.APP, ACTION_TAKE, "mode" to "engage", "ok" to ok.toString())
        ok
    }

    /**
     * Gives the car its assistant back (or hands it to the driver's own toggle) and disarms the guard.
     * The disarm always runs: the guard may have been armed under an earlier choice, and a leftover
     * armed flag would restore the assistant on a later death against what the driver decided.
     */
    suspend fun release(
        helperClient: HelperClient,
        packageManager: PackageManager,
        userDisabled: Boolean,
    ): Boolean = mutex.withLock {
        val disarmed = helperClient.setAssistantGuard(HelperBinderProtocol.GUARD_DISARM)
        val restored = NativeAssistant.setDisabled(helperClient, packageManager, disabled = userDisabled)
        val ok = disarmed && restored
        Log.i(TAG, "takeover release: disarmed=$disarmed restored=$restored user_choice=$userDisabled")
        Trace.event(TraceArea.APP, ACTION_TAKE, "mode" to "release", "ok" to ok.toString())
        ok
    }

    /**
     * The exit path, for a process that is on its way out and may not finish what it started. One
     * binder call: the daemon clears the guard and, when [restoreAssistant] asks for it, runs the
     * `pm enable` sequence on its own thread and answers before it is done. So a DiKa killed a
     * millisecond after this call still hands the car its voice back — which the awaited [release]
     * above cannot promise, because there the app itself owns three `pm` spawns.
     *
     * No package manager, no stored preference, no Room read: everything the caller needs is already
     * resolved, because the last thing a dying service can afford is a lookup.
     */
    suspend fun exitHandback(helperClient: HelperClient, restoreAssistant: Boolean): Boolean =
        mutex.withLock {
            val mode = if (restoreAssistant) HelperBinderProtocol.GUARD_RELEASE else HelperBinderProtocol.GUARD_DISARM
            val sent = helperClient.setAssistantGuard(mode)
            Log.i(TAG, "takeover handback: mode=$mode sent=$sent")
            Trace.event(TraceArea.APP, ACTION_TAKE, "mode" to "handback", "ok" to sent.toString())
            sent
        }
}
