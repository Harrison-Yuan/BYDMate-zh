package com.dika.app.voice

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.dika.app.data.repository.SettingsRepository
import com.dika.app.data.vehicle.AssistantTakeover
import com.dika.app.data.vehicle.HelperBootstrap
import com.dika.app.data.vehicle.HelperClient
import com.dika.app.service.TrackingService
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The always-on wake path: what "open the app and it listens, close it and the stock assistant comes
 * back" means in code. One component owns the whole chain — the microphone stream, the keyword spotter,
 * the stock assistant held down, and the daemon guard that hands it back if this process dies.
 *
 * Two clocks, deliberately. The long one is [start]'s loop: it evaluates the gates (suspend reads, the
 * takeover through the daemon) and then suspends inside one microphone stream. The short one is
 * [stillWanted], re-read for every 100 ms frame: it is what makes the driver flipping a switch in
 * Settings land at once instead of whenever the current stream happens to end. It reads only the
 * synchronous preferences mirror, exactly like [VoiceGate] does.
 *
 * A microphone stream is not permanent by design: [AudioCapture.wakeSession] ends itself the moment a
 * push-to-talk or steering-wheel session opens, because those own the mic and duck the media. The loop
 * notices and opens a new stream once the window closes.
 */
@Singleton
@Suppress("TooManyFunctions") // one lifecycle component: start/stop/gate/stream, splitting it moves state
class WakeWordRuntime @Inject @Suppress("LongParameterList") constructor(
    private val audioCapture: AudioCapture,
    private val voiceController: VoiceController,
    private val voiceGate: VoiceGate,
    private val ttsEngine: TtsEngine,
    private val helperClient: HelperClient,
    private val helperBootstrap: HelperBootstrap,
    private val settings: SettingsRepository,
    @ApplicationContext private val context: Context,
) {
    private val voicePrefs: SharedPreferences =
        context.getSharedPreferences("voice", Context.MODE_PRIVATE)

    private var loopJob: Job? = null
    /** Owned by the stream coroutine only: the spotter is not thread safe, so nothing here besides that
     *  coroutine's own bookkeeping may start, feed or release it. */
    private var detector: WakeWordDetector? = null
    private var detectorWordId: String? = null

    @Volatile private var streamOpen = false
    @Volatile private var regate = false
    @Volatile private var takeoverHeld = false
    @Volatile private var reason = REASON_IDLE
    // Opening four model files on every gate pass buys nothing: an APK's assets cannot change at runtime.
    @Volatile private var assetsSeen: Boolean? = null

    /** Wake hits the loop reported, for the settings row and the diagnostic dump. */
    internal var wakes = 0
        private set

    val listening: Boolean get() = streamOpen

    /** Why the loop is not listening right now, for the readiness panel. */
    val statusReason: String get() = reason

    /**
     * Runs the wake loop until [stop]. Idempotent: a service recreated inside a living process must not
     * end up with two spotters feeding on one microphone.
     */
    fun start(scope: CoroutineScope) {
        if (loopJob?.isActive == true) return
        loopJob = scope.launch {
            while (isActive) {
                val streamed = runCatching { listenOnce() }.getOrElse {
                    if (it is CancellationException) throw it
                    Log.w(TAG, "wake: stream failed: ${it.javaClass.simpleName}")
                    false
                }
                // A stream that ended at once (a listen window holds the mic, or the takeover did not go
                // through) must not be retried in a tight loop.
                delay(if (streamed) RESTART_MS else RETRY_MS)
            }
        }
        Log.i(TAG, "wake: runtime started")
    }

    /**
     * The service is going away: stop listening and give the car its assistant back. The handback runs on
     * a scope of its own because [android.app.Service.onDestroy] is on the main thread and the release is
     * three `pm` spawns through the daemon. A process killed outright never gets here, which is what the
     * daemon-side guard is for.
     */
    fun stop() {
        val running = loopJob ?: return
        loopJob = null
        running.cancel()
        streamOpen = false
        val held = takeoverHeld
        takeoverHeld = false
        reason = REASON_STOPPED
        // The spotter is deliberately left alone: only the stream coroutine may release a native
        // spotter, and cancelling that coroutine does not mean it already finished feeding. Keeping it
        // alive costs one model instance, and the next start re-uses it instead of building a second.
        if (held) {
            CoroutineScope(Dispatchers.IO).launch { releaseAssistant("stop") }
        }
        Log.i(TAG, "wake: runtime stopped, assistant handback=$held")
    }

    /**
     * The assistant channel came back. Its guard died with the old daemon, so end the current stream: the
     * loop re-evaluates and re-arms. Nothing else may touch the spotter — its only owner is the stream
     * thread, which rebuilds it as it ends.
     */
    fun rearm() {
        regate = true
        streamOpen = false
    }

    /** One gate pass. True when a frame stream actually ran, false when something is keeping us quiet. */
    private suspend fun listenOnce(): Boolean {
        val word = wakeWord(voicePrefs)
        val blocked = haltReason(
            enabled = wakeEnabled(voicePrefs),
            voiceEnabled = voiceGate.isEnabled(),
            assets = kwsPresent(),
            powerOn = ignitionOn(),
        )
        if (blocked != null) {
            reason = blocked
            retireDetector()
            if (takeoverHeld) {
                // Wake off means the driver wants the stock voice back, in his own words.
                takeoverHeld = false
                releaseAssistant(blocked)
            }
            regate = false
            return false
        }
        if (regate) {
            regate = false
            retireDetector()
        }
        if (detectorWordId != word.id) retireDetector()
        if (!takeoverHeld && !takeOverAssistant()) return false
        val det = detector ?: startDetector(word) ?: run {
            reason = REASON_SPOTTER
            return false
        }
        reason = REASON_LISTENING
        streamOpen = true
        try {
            stream(det, word)
        } finally {
            streamOpen = false
            if (regate) {
                regate = false
                // The guard was lost with the daemon: the next pass re-takes over from the top.
                takeoverHeld = false
                retireDetector()
            }
        }
        return true
    }

    /** Streams microphone frames into the spotter until a listen window takes the mic. */
    private suspend fun stream(det: WakeWordDetector, word: WakeWord) {
        val loop = WakeWordLoop(
            feed = det::feed,
            preRoll = WakeWordLoop.newPreRoll(),
            onWake = { preRoll -> woke(preRoll) },
            allowed = { stillWanted(word) },
            // Our own reply on the speakers must not wake us again.
            selfSpeaking = { runCatching { ttsEngine.audible() }.getOrDefault(false) },
        )
        loop.run(audioCapture.wakeSession().takeWhile { stillWanted(word) })
        if (loop.wakeCount > 0) {
            wakes += loop.wakeCount
            recordHits(loop.wakeCount)
        }
    }

    /** The running total the settings row shows: how often this car has woken DiKa by voice. */
    private suspend fun recordHits(hits: Int) {
        runCatching { settings.setWakeWordHits(settings.getWakeWordHits() + hits) }
            .onFailure { Log.w(TAG, "wake: hit count not saved: ${it.javaClass.simpleName}") }
    }

    private fun woke(preRoll: ShortArray) {
        Log.i(TAG, "wake: hit pre_roll=${preRoll.size} wakes=$wakes")
        detector?.suppressUntil(System.currentTimeMillis() + SUPPRESS_AFTER_WAKE_MS)
        voiceController.onWakeWord(preRoll)
    }

    /** The per-frame half of the gates: synchronous, cheap, and the reason a switch lands at once. */
    private fun stillWanted(word: WakeWord): Boolean =
        streamOpen && wakeEnabled(voicePrefs) && wakeWord(voicePrefs).id == word.id &&
            voiceGate.isEnabled() && ignitionOn()

    private suspend fun takeOverAssistant(): Boolean {
        if (!helperBootstrap.ensureRunning()) {
            reason = REASON_HELPER
            return false
        }
        val ok = AssistantTakeover.engage(helperClient, context.packageManager, userChoseNativeOff())
        takeoverHeld = ok
        reason = if (ok) REASON_LISTENING else REASON_TAKEOVER
        if (!ok) Log.w(TAG, "wake: the stock assistant is still awake, staying silent")
        return ok
    }

    private suspend fun releaseAssistant(cause: String) {
        runCatching { AssistantTakeover.release(helperClient, context.packageManager, userChoseNativeOff()) }
            .onSuccess { Log.i(TAG, "wake: assistant released ($cause) confirmed=$it") }
            .onFailure { Log.w(TAG, "wake: assistant release failed ($cause): ${it.javaClass.simpleName}") }
    }

    private suspend fun userChoseNativeOff(): Boolean =
        settings.getString(SettingsRepository.KEY_DISABLE_NATIVE_ASSISTANT, "") == "true"

    private fun startDetector(word: WakeWord): WakeWordDetector? {
        val keywords = runCatching { KwsAssets.writeKeywords(File(context.filesDir, KwsAssets.DIR), word) }
            .getOrNull() ?: return null
        val det = WakeWordDetector(context.assets, keywords.path, word)
        if (!det.start()) return null
        detector = det
        detectorWordId = word.id
        return det
    }

    /** The spotter belongs to the stream coroutine; every caller waits for that coroutine to finish. */
    private fun retireDetector() {
        detector?.release()
        detector = null
        detectorWordId = null
    }

    private fun kwsPresent(): Boolean {
        assetsSeen?.let { return it }
        val present = runCatching { KwsAssets.isPresent(context.assets) }.getOrDefault(false)
        assetsSeen = present
        if (!present) Log.w(TAG, "wake: no ${KwsAssets.DIR} model in this build")
        return present
    }

    /** One line for the diagnostic dump: what the wake loop is doing, and if not, why. */
    internal fun debugLine(): String =
        "wake_word: listening=$streamOpen takeover=$takeoverHeld wakes=$wakes blocked=${detector?.blockedCount ?: 0} reason=$reason"

    companion object {
        private const val TAG = "WakeWord"
        /** Frames are 100 ms apart, so this is also the worst-case latency of turning the wake word off. */
        private const val RESTART_MS = 300L
        /** A refused gate (no model, ignition off, assistant not released yet) is retried at 5 s. */
        private const val RETRY_MS = 5_000L
        /** A wake reply is spoken inside the cooldown; a long one must still not wake us again. */
        internal const val SUPPRESS_AFTER_WAKE_MS = 5_000L

        internal const val REASON_IDLE = "idle"
        internal const val REASON_OFF = "off"
        internal const val REASON_VOICE_OFF = "voice_off"
        internal const val REASON_MODEL = "model_missing"
        internal const val REASON_IGNITION = "ignition_off"
        internal const val REASON_HELPER = "helper_down"
        internal const val REASON_TAKEOVER = "takeover_failed"
        internal const val REASON_SPOTTER = "spotter_failed"
        internal const val REASON_LISTENING = "listening"
        internal const val REASON_STOPPED = "stopped"

        /**
         * The gate table as a pure function: the first reason the loop is silent, or null when it may
         * listen. A missing model, a car that is off and an assistant the driver switched off all mean
         * the same thing to him — DiKa stays quiet — but not to support, so the reason is kept.
         */
        internal fun haltReason(
            enabled: Boolean,
            voiceEnabled: Boolean,
            assets: Boolean,
            powerOn: Boolean,
        ): String? = when {
            !enabled -> REASON_OFF
            !voiceEnabled -> REASON_VOICE_OFF
            !assets -> REASON_MODEL
            !powerOn -> REASON_IGNITION
            else -> null
        }

        /** The mirror reads, kept away from Android so the defaults stay testable. */
        internal fun wakeEnabled(prefs: SharedPreferences): Boolean =
            prefs.getBoolean(SettingsRepository.KEY_WAKE_WORD_ENABLED, SettingsRepository.DEFAULT_WAKE_WORD_ENABLED)

        internal fun wakeWord(prefs: SharedPreferences): WakeWord =
            WakeWords.byId(prefs.getString(SettingsRepository.KEY_WAKE_WORD_ID, null))

        /**
         * Ignition, from whichever vehicle snapshot the service happens to hold. No snapshot yet means
         * listen: DiLink sleeps with the car anyway, and a wake word that stays dead because one CAN
         * field was unreadable is the worse failure.
         */
        internal fun ignitionOn(powerState: Int?): Boolean = (powerState ?: 1) >= 1
    }

    private fun ignitionOn(): Boolean = ignitionOn(TrackingService.lastData.value?.powerState)
}
