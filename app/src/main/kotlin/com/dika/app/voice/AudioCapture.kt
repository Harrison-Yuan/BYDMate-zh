package com.dika.app.voice

import android.content.SharedPreferences
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.dika.app.diagnostics.Trace
import com.dika.app.diagnostics.TraceArea
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.onCompletion
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

class AudioCapture(
    private val audioManager: AudioManager,
    private val prefs: SharedPreferences,
    // Owns the media duck while a firmware voice duck lease is live (#353).
    private val autoVoiceDuck: AutoVoiceDuck = AutoVoiceDuck.OFF,
    // Test seam: platform AEC attachment for the active AudioRecord session.
    private val aecFactory: (AudioRecord) -> AcousticEchoSession? = ::attachAndroidAcousticEcho,
) {

    companion object {
        private const val SAMPLE_RATE = 16000
        // 100 ms of mono PCM16 @ 16 kHz. Reading in small fixed chunks (not minBuf/2 ~ 500 ms) gives
        // the recognizer ~10 partials/sec, which is what makes early-fire feel instant.
        private const val READ_CHUNK = 1600
        internal const val READ_CHUNK_MS = READ_CHUNK * 1000L / SAMPLE_RATE
        // Frames spoken while a cloud recognition request runs wait here (trySend drops the
        // newest once it is full): 15 s outlasts the 10 s request cap plus the VAD's closing
        // silence. The default of 64 frames held only 6.4 s.
        internal const val CAPTURE_BUFFER_FRAMES = 150
        // VOICE_COMMUNICATION first: it is the source Android routes through the platform
        // AEC/NS chain, so the standard AcousticEchoCanceler has the best chance to be active.
        // VOICE_RECOGNITION and the rest stay as fallbacks for head units with no voip path.
        private val SOURCES = intArrayOf(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,  // 7
            MediaRecorder.AudioSource.VOICE_RECOGNITION,    // 6
            MediaRecorder.AudioSource.MIC,                  // 1
            MediaRecorder.AudioSource.UNPROCESSED,          // 9
            MediaRecorder.AudioSource.DEFAULT,              // 0
        )
        internal const val DUCK_VOLUME_INDEX = 1
        // Only one thing holds the microphone at a time. A listen window is that owner, and the
        // always-on wake stream yields to it; the window waits a bounded beat for the handover so
        // the two AudioRecords never compete (the wake loop notices in its 100 ms read chunks).
        internal const val WAKE_HANDOVER_WAIT_MS = 400L
        private const val WAKE_POLL_MS = 20L
        private const val TAG = "AudioCapture"
        // Pre-duck media volume survives process death here; restoreStuckDuck() reads it
        // at service start (stuck-quiet media after a crash / APK update mid session).
        internal const val KEY_PRE_DUCK_VOLUME = "pre_duck_volume"
    }

    // Depth of nested active ducks (session-level duck, per-listen-window ducks, speak
    // ducks - strictly LIFO in practice). Non-zero = a live duck in THIS process owns the
    // volume and a restore is still coming. A single boolean cannot model this: the inner
    // window restore would drop ownership while the outer session duck still awaits its
    // restore, so an explicit set landing between them would never register and the
    // teardown would revert it. Resets to 0 on process death - which is exactly the only
    // case where the persisted marker should be acted on by restoreStuckDuck().
    // Guarded by duckLock.
    private var duckDepth = 0

    // The volume the active duck stack will ultimately restore. Seeded by every acting
    // duckMusic(), replaced by applyExplicitVolume() when the user explicitly sets a
    // volume mid-session, read by every restore but cleared only by the OUTERMOST one
    // (depth back to 0) - inner window restores must not rob the session teardown of the
    // user's latest level. Guarded by duckLock.
    private var pendingRestore: Int? = null

    // Serializes duckMusic / restoreMusic / applyExplicitVolume / pendingRestoreVolume.
    // Without it, a session teardown racing an explicit volume command can interleave
    // between the command's setStreamVolume and its restore-target registration and
    // silently revert the user's choice.
    private val duckLock = Any()

    /** True while this capture session has the platform AEC effect enabled. VoiceController uses
     *  it to let frames through during TTS playback (the AEC removes the agent's own voice);
     *  false keeps the conservative playback gate + [SelfEchoFilter] fallback. */
    @Volatile
    internal var aecActive: Boolean = false
        private set

    // Live listen windows. The wake stream reads this to know the mic is spoken for and ends itself.
    private val micWindows = AtomicInteger(0)

    // Set while a wakeSession() holds an AudioRecord, so captureSession can wait for the handover.
    private val wakeActive = AtomicBoolean(false)

    // Serialises "a window claimed the mic" with "the wake stream claimed the mic". Without it the two
    // checks below can each read the other's flag as free — captureSession increments before it ever
    // looks at wakeActive, and wakeSession reads micWindows before it sets its own flag — and both
    // streams open an AudioRecord on one input, which on DiLink means one of them silently gets zeros.
    private val micLock = Any()

    // No caller-side endpointing: end-of-speech is decided by the recognizer's VAD (GigaAmAsrEngine), not
    // an energy/silence heuristic here. The old RMS gate closed the window ~800 ms in if the user
    // hadn't started talking loudly yet, cutting them off mid-phrase. [maxMs] is only a safety
    // backstop so the mic can't stay open forever (e.g. continuous noise with no VAD endpoint).
    // [mark] runs on the capture thread right after each read, with the samples just read, so it
    // describes the moment the audio was captured -- frames can wait in the channel while the
    // consumer blocks (a decode).
    fun <T> captureSession(maxMs: Long = 8000, mark: (ShortArray) -> T): Flow<MicFrame<T>> = callbackFlow {
        // Claim the mic before touching the volume: the wake stream polls this count and lets the
        // record go, and two AudioRecords on the same input would either fail to init or fight over
        // the samples. Counted, because a follow-up listen window can open before the last closes.
        synchronized(micLock) { micWindows.incrementAndGet() }
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(SAMPLE_RATE) // ~0.5s

        // Duck background media FIRST so it drops the instant the user triggers voice. DiLink's
        // media player ignores audio-focus ducking, so the MAY_DUCK request below is not enough —
        // we lower STREAM_MUSIC directly and restore it on every exit path. duckedFrom holds the
        // pre-duck volume to restore, or null if nothing was ducked (no music / already low).
        // Ducking must precede openRecord(): that iterates up to 5 mic sources and would otherwise
        // delay the volume drop by a perceptible beat. While a firmware duck lease is live, the
        // duck goes through AutoVoiceDuck: STREAM_MUSIC stays put once the firmware ducks (on
        // external-amp cars its volume is the amp's), and a late apply restores it (#353).
        val nested = autoVoiceDuck.nest(::duckMusic, ::restoreMusic)
        val duckedFrom = if (nested == null) duckMusic() else null
        if (nested != null) Log.i(TAG, "captureSession: media duck left to the firmware voice duck lease")
        val restoreDuck = { if (nested != null) autoVoiceDuck.deactivate(nested) else restoreMusic(duckedFrom) }

        // If the mic cannot open, restore the volume we just ducked before bailing — otherwise
        // media would stay stuck at the duck level with no listen window to justify it.
        // Only NOW wait for the wake stream to release its record. The handover used to sit above the
        // duck, which put up to 400 ms between the key press and the volume drop — and the duck is the
        // first thing the driver feels. openRecord() is still the last thing before the record exists,
        // so the two streams never hold the input at the same time.
        awaitWakeHandover()
        val record = openRecord(minBuf) ?: run {
            restoreDuck()
            close(IllegalStateException("mic unavailable"))
            return@callbackFlow
        }

        // Fix C — release the already-initialized AudioRecord and abandon focus if
        // requestAudioFocus or startRecording throw (otherwise both resources leak
        // because awaitClose has not been registered yet at this point).
        try {
            audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            record.startRecording()
        } catch (t: Throwable) {
            runCatching { record.release() }
            runCatching { audioManager.abandonAudioFocus(null) }
            restoreDuck()
            close(t)
            return@callbackFlow
        }

        // Standard platform AEC is the first line of echo suppression; when the head unit
        // lacks it (or enabling fails), aecActive stays false and the controller keeps its
        // playback gate + SelfEchoFilter fallback.
        val aec = runCatching { aecFactory(record) }.getOrNull()
        aecActive = aec != null
        Log.i(TAG, "echo cancellation: ${if (aec != null) "platform AEC enabled" else "platform AEC unavailable; software fallback"}")
        Trace.event(TraceArea.VOICE, "aec", "mode" to if (aec != null) "platform" else "software")

        val worker = thread(name = "voice-capture") {
            val buf = ShortArray(READ_CHUNK)
            val start = System.nanoTime()
            try {
                while (!isClosedForSend) {
                    val n = record.read(buf, 0, buf.size)
                    if (n > 0) buf.copyOf(n).let { pcm -> trySend(MicFrame(pcm, mark(pcm))) }
                    if ((System.nanoTime() - start) / 1_000_000 >= maxMs) break
                }
            } finally {
                close()
            }
        }

        awaitClose {
            runCatching { aec?.release() }
            aecActive = false
            runCatching { record.stop() }
            runCatching { record.release() }
            // Each cleanup step is independent: a throw in one must not skip the
            // volume restore below (otherwise media stays ducked at 15%).
            runCatching { audioManager.abandonAudioFocus(null) }
            restoreDuck()
            worker.interrupt()
        }
    }
        .buffer(CAPTURE_BUFFER_FRAMES)
        // The window gives the mic back on every exit path — end of the listen window, a mic that
        // never opened, a cancelled collector — including the early returns that never reach
        // awaitClose. onCompletion runs exactly once per collection.
        .onCompletion { micWindows.decrementAndGet() }

    /**
     * The always-on wake capture: microphone frames with no media duck and no audio focus.
     *
     * A listen window (push-to-talk, the steering-wheel key) owns the mic and the volume, so this
     * flow ends by itself the moment one opens; the caller restarts it once the window is gone.
     * Nothing here ducks media on purpose: [captureSession]'s duck is window-scoped, and holding it
     * for a whole ignition would leave the car apparently broken (and would leak the pre-duck
     * volume across the restore path).
     *
     * Cold and single-subscriber: a second collection while one is live returns nothing rather than
     * opening a competing AudioRecord.
     */
    fun wakeSession(): Flow<ShortArray> = callbackFlow {
        // Both halves of the claim under one lock, atomically: a window that lands between "is the mic
        // free" and "I own the wake stream" would otherwise be missed by both sides at once.
        val owns = synchronized(micLock) {
            micWindows.get() == 0 && wakeActive.compareAndSet(false, true)
        }
        if (!owns) {
            close()
            return@callbackFlow
        }
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(SAMPLE_RATE)
        val record = openRecord(minBuf) ?: run {
            Log.w(TAG, "wakeSession: mic unavailable")
            wakeActive.set(false)
            close()
            return@callbackFlow
        }
        val worker = thread(name = "wake-capture") {
            val buf = ShortArray(READ_CHUNK)
            try {
                record.startRecording()
                while (!isClosedForSend && micWindows.get() == 0) {
                    val n = record.read(buf, 0, buf.size)
                    if (n > 0) trySend(buf.copyOf(n))
                }
            } catch (t: Throwable) {
                Log.w(TAG, "wakeSession: stopped: ${t.javaClass.simpleName}")
            } finally {
                runCatching { record.stop() }
                close()
            }
        }
        awaitClose {
            runCatching { record.release() }
            worker.interrupt()
            wakeActive.set(false)
        }
    }

    /** Bounded wait for [wakeSession] to hand the mic over after a window claimed it. */
    private suspend fun awaitWakeHandover() {
        var waited = 0L
        while (wakeActive.get() && waited < WAKE_HANDOVER_WAIT_MS) {
            delay(WAKE_POLL_MS)
            waited += WAKE_POLL_MS
        }
        if (waited > 0) {
            Log.i(TAG, "captureSession: waited ${waited}ms for the wake stream to release the mic")
        }
    }

    /** Lower background media so it doesn't drown out the speaker / force the user to
     *  shout into the mic. Only acts when music is actually playing and louder than the
     *  duck target. Returns the pre-duck volume to restore later, or null if nothing
     *  was changed (so restoreMusic is a no-op and never bumps volume up unexpectedly). */
    // internal for direct unit tests
    internal fun duckMusic(): Int? = synchronized(duckLock) {
        if (!audioManager.isMusicActive) return null
        val saved = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        // Near-zero, not 15%: DiLink's MUSIC scale is 0..39, so 15% (~index 5) is still clearly
        // audible over the mic and over the agent's own replies (field defect APK 336). Index 1
        // keeps playback alive (position keeps advancing) while being effectively silent.
        val target = DUCK_VOLUME_INDEX
        if (saved <= target) return null
        val applied = runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }.isSuccess
        if (!applied) return null
        duckDepth++
        pendingRestore = saved
        prefs.edit().putInt(KEY_PRE_DUCK_VOLUME, saved).apply()
        Log.i(TAG, "duckMusic: $saved -> $target")
        return saved
    }

    /** Restore the media volume captured by duckMusic(), or the explicit mid-session override. No-op if nothing was ducked. */
    // internal for direct unit tests
    internal fun restoreMusic(saved: Int?): Unit = synchronized(duckLock) {
        saved ?: return
        duckDepth = (duckDepth - 1).coerceAtLeast(0)
        val target = pendingRestore ?: saved
        val restored = runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }.isSuccess
        if (duckDepth == 0) {
            pendingRestore = null
            // Volume first, marker second: if the process dies in between, the marker is
            // still there for restoreStuckDuck(). And if the physical restore failed, the
            // kept marker is the only remaining chance to unstick the volume at next start.
            if (restored) prefs.edit().remove(KEY_PRE_DUCK_VOLUME).apply()
        }
        Log.i(TAG, "restoreMusic: -> $target (depth $duckDepth, restored=$restored)")
    }

    /** The volume the live duck will restore, or null when no duck is active. Lets
     *  media_volume commands resolve "+N"/"-N" against the volume the USER perceives
     *  (the pre-duck one), not the near-zero duck level. */
    fun pendingRestoreVolume(): Int? = synchronized(duckLock) {
        if (duckDepth > 0) pendingRestore else null
    }

    /** Explicitly set the media volume on behalf of the user (agent/automation
     *  media_volume). Atomic with the duck lifecycle: when a live duck owns the volume,
     *  the level also becomes the value every later restore returns to (and the
     *  persisted stuck-duck marker, so a crash mid-session restores the user's choice
     *  too). Setting the stream and registering the restore target under one lock closes
     *  the race where a session teardown lands between the two and reverts the set. */
    fun applyExplicitVolume(level: Int): Unit = synchronized(duckLock) {
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0)
        if (duckDepth > 0) {
            pendingRestore = level
            prefs.edit().putInt(KEY_PRE_DUCK_VOLUME, level).apply()
            Log.i(TAG, "applyExplicitVolume: -> $level (registered as duck restore target)")
        } else {
            Log.i(TAG, "applyExplicitVolume: -> $level")
        }
    }

    /**
     * One-shot recovery at service start: if the process died between duckMusic() and
     * restoreMusic(), media volume is stuck near zero and no later session can raise it
     * back (duckMusic() no-ops at or below the duck level). Restores the persisted
     * pre-duck volume, but only while the current volume is still at/below the duck
     * level — a volume the user already raised by hand always wins.
     */
    fun restoreStuckDuck() {
        // The persisted marker is only trustworthy after a real process death. When the
        // service is recreated inside a living process (task swiped from recents ->
        // WorkManager restart) an active voice session may still own the duck — restoring
        // here would blast music mid-reply; the session's own restoreMusic() handles it.
        if (synchronized(duckLock) { duckDepth > 0 }) {
            Log.i(TAG, "restoreStuckDuck: skipped, duck owned by a live session in this process")
            return
        }
        val saved = prefs.getInt(KEY_PRE_DUCK_VOLUME, -1)
        if (saved < 0) return
        val cur = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrNull()
        if (cur != null && cur <= DUCK_VOLUME_INDEX) {
            runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, saved, 0) }
            Log.i(TAG, "restoreStuckDuck: volume stuck at $cur, restored to $saved")
        } else {
            Log.i(TAG, "restoreStuckDuck: pending $saved dropped (current volume $cur)")
        }
        prefs.edit().remove(KEY_PRE_DUCK_VOLUME).apply()
    }

    private fun openRecord(minBuf: Int): AudioRecord? {
        for (src in SOURCES) {
            val r = runCatching {
                AudioRecord(src, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf)
            }.getOrNull()
            if (r != null && r.state == AudioRecord.STATE_INITIALIZED) return r
            r?.release()
        }
        return null
    }
}

/** One mic read and the caller's [AudioCapture.captureSession] mark taken when it was captured. */
class MicFrame<T>(val pcm: ShortArray, val mark: T)
