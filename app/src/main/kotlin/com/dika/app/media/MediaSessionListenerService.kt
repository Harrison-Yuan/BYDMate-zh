package com.dika.app.media

import android.content.ComponentName
import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.service.notification.NotificationListenerService
import android.util.Log
import com.dika.app.diagnostics.Trace
import com.dika.app.diagnostics.TraceArea
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Notification-listener foothold with one job: its mere enabled existence lets
 * MediaSessionManager.getActiveSessions() accept our component (Wave G, music playback), which is
 * what [activeControllers], [KnobPlayPause], the cluster music card and the media-key rerouter run
 * on. Listener access is self-granted through the helper daemon (see [MediaSessionGrant]).
 *
 * It used to mirror the navigator's ongoing notification into the guidance hub as well. That
 * mirror is gone with the foreign guidance source it parsed; [com.dika.app.navdata.NavPackages.GUIDANCE_SOURCES]
 * names no package today, and reviving the mirror is a data change (an AMap notification sample),
 * not a reason to read every app's notifications here.
 */
class MediaSessionListenerService : NotificationListenerService() {

    companion object {
        private const val TAG = "MediaSessionListener"

        /** The active MediaSessions in the system's priority order, asked through this listener's
         *  component; empty when the call fails (access not granted). */
        fun activeControllers(context: Context): List<MediaController> = runCatching {
            val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val component = ComponentName(context, MediaSessionListenerService::class.java)
            msm.getActiveSessions(component)
        }.getOrElse { emptyList() }

        private val _connected = MutableStateFlow(false)

        /** Reactive connection state observed by settings status UI. */
        val connected: StateFlow<Boolean> = _connected.asStateFlow()

        /** Bound and connected right now, process-wide (#325): approval alone does not mean the
         *  framework bound us. Same signal as SteeringWheelKeyService.isConnected. */
        var isConnected: Boolean
            get() = _connected.value
            internal set(value) {
                _connected.value = value
            }
    }

    // Bound and live, or let go by the framework: without these a dump showing
    // notif_listener_connected=false next to an enabled setting has no moment to point at.
    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
        Log.i(TAG, "listener connected")
        Trace.event(TraceArea.HUD, "notif-listener", "state" to "connected")
    }

    override fun onListenerDisconnected() {
        isConnected = false
        Log.i(TAG, "listener disconnected")
        Trace.event(TraceArea.HUD, "notif-listener", "state" to "disconnected")
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        isConnected = false
        super.onDestroy()
    }
}
