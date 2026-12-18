package com.dika.app.helper.offreport

import android.util.Log
import com.dika.app.helper.describeRootCause
import com.dika.app.helper.push.FID_PUSH_DEVICE_CLASSES
import com.dika.app.helper.push.FID_PUSH_OK
import com.dika.app.helper.push.FID_PUSH_SENT
import com.dika.app.helper.push.FidPushSink
import com.dika.app.helper.push.confirmRegistration
import com.dika.app.helper.push.deviceInstance
import com.dika.app.helper.push.findListenerMethod
import com.dika.app.helper.push.pushListenerFor
import java.lang.reflect.Method
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Daemon side of the power-off listener. The power-off wiper raise ([OffWiper]) hangs on it: the
 * app is killed within about a second of the car switched off (quickboot force-stops it), the
 * daemon is not. Once armed, the listener stays registered for the daemon's lifetime.
 *
 * The app is gone at the power-off, so the daemon has to catch it itself: its own listener on the
 * power fids ([POWER_FIDS]) drives [PowerOffAutomaton], and every power-off is handed to
 * [OffWiper.onPowerOff]. Locking: [lock] guards our own fields only, no vendor call runs while it
 * is held (the firmware dispatches events under its listener-map monitor and calls [onPower]).
 */
internal object OffReport {

    private const val TAG = "OffReport"

    /**
     * `BODYWORK_POWER_LEVEL` (0 off, 1 acc, 2 on): (device, fid). The firmware itself takes the
     * car for off on this fid alone (AccModeManagerService.onPowerLevelChanged, value 0 starts the
     * quickboot). powerState (`SET_VEHICLE_STATE`, 1023/315621408) is not a power-off signal: it
     * dips to 0 for ~0.6 s when the driver presses the start button on a car already on.
     */
    val POWER_FIDS = listOf(1001 to 315621418)

    const val REGISTER_RETRY_MS = 30_000L
    const val FID_PENDING = "pending"

    /** Internal rather than private so a test can assert it is free during a vendor call. */
    internal val lock = Any()
    private var automaton = PowerOffAutomaton()

    /** Per power fid: its registration state; empty until the first [listen]. Guarded by [lock]. */
    private val registrations = LinkedHashMap<Int, String>()
    private var retryScheduled = false

    /** Direct read of a power fid (autoservice getInt), installed by the daemon; null = unreadable. */
    @Volatile internal var reader: (dev: Int, fid: Int) -> Int? = { _, _ -> null }

    /** Test seams: the daemon uses the vendor listener, the real clock and threads. */
    internal var registrar: (dev: Int, fid: Int, sink: FidPushSink) -> String = ::registerPowerFid
    internal var sleep: (Long) -> Unit = Thread::sleep

    /** The worker: registration, retries and priming reads. [delayMs] 0 = now. */
    internal var schedule: (delayMs: Long, task: Runnable) -> Unit = { delayMs, task ->
        worker.schedule(task, delayMs, TimeUnit.MILLISECONDS)
    }

    private val worker: ScheduledExecutorService by lazy {
        Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "offreport-worker").apply { isDaemon = true } }
    }

    private val sink = FidPushSink { fid, intValue, _, _ -> onPower(fid, intValue) }

    /**
     * Ensures the power-fid listener is registered and primed (used by [OffWiper.arm]).
     */
    fun listen() {
        val first = synchronized(lock) {
            val unregistered = registrations.isEmpty()
            if (unregistered) POWER_FIDS.forEach { (_, fid) -> registrations[fid] = FID_PENDING }
            unregistered
        }
        schedule(0L, Runnable { guardedWork { if (first) registerPending() else prime() } })
    }

    /**
     * Vendor binder thread: a power fid moved. On the power-off [OffWiper.onPowerOff] runs here;
     * this thread belongs to the firmware, so nothing on it may block.
     */
    fun onPower(fid: Int, value: Int) {
        if (POWER_FIDS.none { it.second == fid }) return
        val fired = synchronized(lock) { automaton.onEvent(fid, value) }
        if (fired) {
            Log.i(TAG, "offreport: power off fid=$fid value=$value")
            OffWiper.onPowerOff()
        }
    }

    /**
     * Worker: registers every power fid that is not live yet (vendor calls, [lock] free), primes the
     * automaton, and comes back in [REGISTER_RETRY_MS] while any fid is still missing.
     */
    private fun registerPending() {
        val missing = synchronized(lock) { registrations.filterValues { !isLive(it) }.keys.toList() }
        for ((dev, fid) in POWER_FIDS.filter { it.second in missing }) {
            val outcome = runCatching { registrar(dev, fid, sink) }.getOrElse { describeRootCause(it) }
            val before = synchronized(lock) { registrations.put(fid, outcome) }
            // One line per change: a fid this firmware lacks is retried for the daemon's life.
            if (before != outcome) Log.i(TAG, "offreport: listen dev=$dev fid=$fid -> $outcome")
        }
        prime()
        val again = synchronized(lock) {
            val need = registrations.values.any { !isLive(it) } && !retryScheduled
            if (need) retryScheduled = true
            need
        }
        if (again) {
            schedule(REGISTER_RETRY_MS, Runnable {
                synchronized(lock) { retryScheduled = false }
                guardedWork { registerPending() }
            })
        }
    }

    /**
     * Worker: the listener only reports changes, so a daemon started on a running car learns it is
     * on from a direct read. A read of 0 never unprimes (see [PowerOffAutomaton.seed]), and reads
     * taken before a pushed event are stale and dropped ([PowerOffAutomaton.generation]).
     */
    private fun prime() {
        val generation = synchronized(lock) { automaton.generation }
        val seeds = POWER_FIDS.map { (dev, fid) -> fid to runCatching { reader(dev, fid) }.getOrNull() }
        val (before, primed, applied) = synchronized(lock) {
            val was = automaton.primed
            val fresh = automaton.generation == generation
            if (fresh) seeds.forEach { (fid, value) -> if (value != null) automaton.seed(fid, value) }
            Triple(was, automaton.primed, fresh)
        }
        if (before != primed || lastPrimeLogged == null || !applied) {
            lastPrimeLogged = primed
            val seedLine = seeds.joinToString(",") { "${it.first}:${it.second ?: "?"}" }
            Log.i(TAG, "offreport: primed=$primed seed=$seedLine${if (applied) "" else " stale=dropped"}")
        }
    }

    /** Worker thread only. */
    private var lastPrimeLogged: Boolean? = null

    private fun guardedWork(block: () -> Unit) {
        runCatching(block).onFailure { Log.w(TAG, "offreport: worker failed: ${it.javaClass.simpleName}") }
    }

    private fun isLive(outcome: String): Boolean = outcome == FID_PUSH_OK || outcome == FID_PUSH_SENT

    /** Test seam: a fresh daemon. */
    internal fun resetForTest() {
        synchronized(lock) {
            automaton = PowerOffAutomaton()
            registrations.clear()
            retryScheduled = false
        }
        devices.clear()
        lastPrimeLogged = null
    }

    /** Device, listener and register method per device, kept once built; worker thread only. */
    private class DeviceHandle(val device: Any, val listener: Any, val register: Method)
    private val devices = HashMap<Int, DeviceHandle>()

    /** One fid on the device's own listener, confirmed through the listener map like the registry does. */
    private fun registerPowerFid(dev: Int, fid: Int, sink: FidPushSink): String {
        val handle = devices[dev] ?: run {
            val className = FID_PUSH_DEVICE_CLASSES[dev] ?: error("no device class")
            val listener = pushListenerFor(dev, sink) ?: error("no listener class")
            val device = deviceInstance(className)
            DeviceHandle(device, listener, findListenerMethod(device, listener, "registerListener", withFeatureIds = true))
                .also { devices[dev] = it }
        }
        handle.register.invoke(handle.device, handle.listener, intArrayOf(fid))
        return confirmRegistration(handle.device, fid)
    }
}
