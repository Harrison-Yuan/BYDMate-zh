package com.dika.app.voice

import android.media.AudioRecord
import android.media.audiofx.AcousticEchoCanceler
import android.util.Log

/**
 * Thin seam over the platform AEC effect so [AudioCapture] can enable it on the active
 * AudioRecord session and release it on teardown, with a graceful fall back to the playback
 * gate + [SelfEchoFilter] when the head unit does not provide the effect.
 */
interface AcousticEchoSession {
    fun release()
}

/**
 * Attaches Android's standard [AcousticEchoCanceler] to [record]'s audio session. Returns null
 * when the platform has no AEC (or creating/enabling it fails) so callers degrade instead of
 * crashing. All failures are swallowed: echo suppression is best-effort, recognition is not.
 */
fun attachAndroidAcousticEcho(record: AudioRecord): AcousticEchoSession? = try {
    val sessionId = record.audioSessionId
    if (sessionId == 0 || !AcousticEchoCanceler.isAvailable()) {
        null
    } else {
        val effect = AcousticEchoCanceler.create(sessionId)
        if (effect == null) {
            null
        } else {
            effect.enabled = true
            if (!effect.enabled) {
                runCatching { effect.release() }
                null
            } else {
                object : AcousticEchoSession {
                    override fun release() {
                        runCatching { effect.enabled = false }
                        runCatching { effect.release() }
                    }
                }
            }
        }
    }
} catch (t: Throwable) {
    Log.w("AudioCapture", "platform AEC unavailable: ${t.message}")
    null
}
