package com.dika.app.data.vehicle

import android.content.pm.PackageManager
import android.util.Log
import com.dika.app.diagnostics.Trace
import com.dika.app.diagnostics.TraceArea
import com.dika.app.platform.LegacyHeadUnit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The stock BYD assistant that the "disable the native assistant" toggle switches off and back on
 * through the helper daemon (TX_SET_APP_HIDDEN, `pm disable-user` / `pm enable`): the autovoice
 * family on every car, plus com.byd.vrassistant, the stock voice UI of Android 10 head units
 * (PR #261, ATTO 3 on DiLink 3.0), there and only where it is installed.
 */
object NativeAssistant {
    const val AUTOVOICE = "com.byd.autovoice"
    // Siblings the daemon disables together with AUTOVOICE (HelperDaemon.TX_SET_APP_HIDDEN): the
    // wake/recognition engine and TTS output. Single source of truth, reused by the daemon so the
    // family is never duplicated as literals in two places.
    const val AUTOVOICE_ENGINE = "com.byd.autovoice.engine"
    const val AUTOVOICE_TTS = "com.byd.autovoice.tts"
    val AUTOVOICE_FAMILY = listOf(AUTOVOICE, AUTOVOICE_ENGINE, AUTOVOICE_TTS)
    const val VRASSISTANT = "com.byd.vrassistant"
    // Recorded by LogRecorder: the line is the daemon call's outcome.
    private const val TAG = "HelperClient"

    // Serializes setDisabled so a startup reconciliation and a user toggle can never interleave
    // their two setAppHidden calls (autovoice, then vrassistant on legacy head units): whichever
    // sequence starts last also finishes last, never split across the other one.
    private val mutex = Mutex()

    /**
     * Asks the daemon to hide or restore the stock assistant family. True only when every package this
     * toggle manages on this car answered: a caller that shows the driver a result has nothing else to
     * go on, since PackageManager is not updated synchronously and would still read the old state.
     */
    suspend fun setDisabled(
        helperClient: HelperClient,
        packageManager: PackageManager,
        disabled: Boolean,
        legacyHeadUnit: Boolean = LegacyHeadUnit.isAndroid10,
    ): Boolean = mutex.withLock {
        // The main family is what the toggle means. A daemon that is not up resolves no binder and
        // answers false, so this is the caller's only signal that nothing actually changed.
        val ok = helperClient.setAppHidden(AUTOVOICE, disabled)
        Log.i(TAG, "$AUTOVOICE disabled=$disabled ok=$ok")
        if (legacyHeadUnit && isInstalled(packageManager, VRASSISTANT)) {
            val vrOk = helperClient.setAppHidden(VRASSISTANT, disabled)
            Log.i(TAG, "$VRASSISTANT disabled=$disabled ok=$vrOk")
            ok && vrOk
        } else {
            ok
        }
    }

    /**
     * The toggle's reading while the driver never chose here: on when a package this toggle
     * manages on this car is disabled by a user (`pm disable-user`), as a DiKa uninstalled with
     * the toggle on leaves it. Switching the toggle off then enables it again. A package that is
     * missing or cannot be read counts as enabled. Logged only when the system turns the toggle
     * on: an untouched assistant reads off, as before, on every opening of the settings.
     */
    fun disabledInSystem(packageManager: PackageManager, legacyHeadUnit: Boolean = LegacyHeadUnit.isAndroid10): Boolean {
        val managed = if (legacyHeadUnit) AUTOVOICE_FAMILY + VRASSISTANT else AUTOVOICE_FAMILY
        val disabledByUser = managed.filter { pkg ->
            runCatching { packageManager.getApplicationEnabledSetting(pkg) }.getOrNull() ==
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
        }
        if (disabledByUser.isEmpty()) return false
        val packages = disabledByUser.joinToString(",")
        Log.i(TAG, "native assistant: no saved choice, toggle shown on from the system: disabled by user $packages")
        Trace.event(TraceArea.APP, "native-assistant-from-system", "packages" to packages)
        return true
    }

    /**
     * True when every installed package this toggle manages already sits in the state the stored
     * choice asks for: user-disabled for [disabled] = true, DEFAULT or ENABLED for false. Lets the
     * service skip a `pm` round trip through the daemon when there is nothing to fix. A package
     * disabled some other way (`pm disable`, DISABLED_UNTIL_USED) counts as a mismatch on purpose:
     * the toggle off means "bring the assistant back", so the enable must still run.
     */
    fun matchesSystemState(
        packageManager: PackageManager,
        disabled: Boolean,
        legacyHeadUnit: Boolean = LegacyHeadUnit.isAndroid10,
    ): Boolean {
        val managed = if (legacyHeadUnit) AUTOVOICE_FAMILY + VRASSISTANT else AUTOVOICE_FAMILY
        val states = managed.mapNotNull { pkg ->
            runCatching { packageManager.getApplicationEnabledSetting(pkg) }.getOrNull()
        }
        if (states.isEmpty()) return true
        return states.all { state ->
            if (disabled) state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
            else state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT ||
                state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
    }

    /**
     * Whether DiKa should adopt the observed system state as the driver's stored choice: only when no
     * explicit choice was ever made ([pref] empty) AND the assistant is already user-disabled. A choice
     * the driver actually set ("true"/"false") is never overwritten, so this can only record a leftover
     * `pm disable-user` (an earlier DiKa disabled it, then reinstalled / lost its preferences), never a
     * deliberate one. Keeps the Settings toggle, [reconcileNativeAssistant] and the wake handback in
     * agreement instead of letting the wake word hand the assistant back on every exit.
     */
    fun shouldAdopt(pref: String, disabledInSystem: Boolean): Boolean =
        pref.isEmpty() && disabledInSystem

    /**
     * A package we disabled earlier is still installed: its enabled setting reads DISABLED_USER.
     */
    private fun isInstalled(packageManager: PackageManager, pkg: String): Boolean =
        runCatching { packageManager.getApplicationEnabledSetting(pkg) }.isSuccess
}
