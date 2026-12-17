package com.dika.app.media

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The notification listener's only remaining job is being a foothold: the framework hands out live
 * MediaSessions — playback control, the cluster music card, the media-key rerouter — only to a
 * component that is a bound NotificationListenerService. The navigator mirror it used to run is gone
 * with the foreign guidance source, so what is left to pin is that the binding is reported.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class MediaSessionListenerServiceTest {

    private val service = MediaSessionListenerService()

    @After
    fun release() {
        service.onDestroy()
    }

    @Test
    fun `a bound listener is reported as connected and a released one is not`() {
        MediaSessionListenerService.isConnected = false
        assertFalse(MediaSessionListenerService.connected.value)

        service.onListenerConnected()
        assertTrue(MediaSessionListenerService.isConnected)
        assertTrue(MediaSessionListenerService.connected.value)

        service.onListenerDisconnected()
        assertFalse(MediaSessionListenerService.isConnected)
        assertFalse(MediaSessionListenerService.connected.value)

        service.onListenerConnected()
        service.onDestroy()
        assertFalse("onDestroy must not leave a stale connected flag", MediaSessionListenerService.isConnected)
    }

    /** Without listener access the call must answer "no sessions" rather than throw: the media
     *  bridge and the cluster card fall back on an empty list. */
    @Test
    fun `active controllers answers empty when the session service refuses`() {
        val context: Context = ApplicationProvider.getApplicationContext<Application>()
        assertEquals(emptyList<android.media.session.MediaController>(), MediaSessionListenerService.activeControllers(context))
        assertEquals(emptyList<android.media.session.MediaController>(), MediaSessionListenerService.activeControllers(mockk(relaxed = true)))
    }
}
