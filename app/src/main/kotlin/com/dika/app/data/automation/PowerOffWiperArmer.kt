package com.dika.app.data.automation

import android.util.Log
import com.dika.app.data.vehicle.HelperClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

/**
 * App side of the power-off wiper raise. The helper daemon alone raises the wipers, at the
 * power-off (see helper/offreport/OffWiper); the app only keeps it armed while the car is on.
 * While an enabled rule wants it ([PowerOffWiperRule.wanted]) the daemon is armed, at once when the
 * state changes and again every [REARM_MS] so a restarted daemon gets it back (the daemon spends
 * an arm on each power-off). When the rule no longer wants it, the daemon is disarmed; the first
 * tick always sends so an earlier process's arm is cleared.
 *
 * Log tag `OffWiper`; states only.
 */
@Singleton
class PowerOffWiperArmer @Inject constructor(
    private val helper: HelperClient,
    private val wiper: PowerOffWiperRule,
) {
    companion object {
        private const val TAG = "OffWiper"
        const val REFRESH_MS = 10_000L

        /** An unchanged state is sent again this often: a daemon restarted meanwhile gets it back. */
        const val REARM_MS = 60_000L
    }

    /** Test seam. */
    internal var clock: () -> Long = System::currentTimeMillis

    private val bootstrapped = CompletableDeferred<Unit>()

    private var armed: Boolean? = null
    private var lastArmAt = 0L
    private var failLogged = false

    /** The helper bootstrap ran (whatever its result): the loop may start. */
    fun bootstrapAttempted() {
        bootstrapped.complete(Unit)
    }

    /** The arming loop, for the service's lifetime. */
    suspend fun run() {
        bootstrapped.await()
        while (true) {
            guarded { refresh() }
            delay(REFRESH_MS)
        }
    }

    private suspend fun refresh() {
        val want = wiper.wanted
        val now = clock()
        if (want == armed && (!want || now - lastArmAt < REARM_MS)) return
        if (helper.offWiperArm(want)) {
            val changed = armed != want
            armed = want
            lastArmAt = now
            failLogged = false
            if (changed) Log.i(TAG, "offwiper ${if (want) "arm" else "disarm"} rc=ok")
        } else {
            armed = null
            if (!failLogged) {
                failLogged = true
                Log.w(TAG, "offwiper ${if (want) "arm" else "disarm"} rc=not_confirmed, retrying every tick")
            }
        }
    }

    /** A failure costs this step only; the loop and the service go on. */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun guarded(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "offwiper tick failed: ${e.javaClass.simpleName}")
        }
    }
}
