package com.dika.app.data.automation

import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import com.dika.app.R
import com.dika.app.data.local.entity.ActionDef
import com.dika.app.util.AppStrings
import io.mockk.every
import io.mockk.mockk
import com.dika.app.split.SplitSessionManager
import com.dika.app.split.SplitSessionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

/**
 * An exception message spells out the whole intent (the link with its token, the coordinates),
 * so a step reason carries the exception class only, and a log line only what LinkRedaction
 * leaves of a link, a number or coordinates.
 */
// Robolectric for a real Intent: the android.jar stub hands back null from addFlags.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class ActionDispatcherExceptionReasonTest {
    private val context = mockk<Context>(relaxed = true) {
        every { getSystemService(Context.NOTIFICATION_SERVICE) } returns mockk<NotificationManager>(relaxed = true)
    }
    private val strings = mockk<AppStrings>(relaxed = true) {
        every { get(R.string.dispatch_no_handler_app, *anyVararg()) } answers { "no app: " + secondArg<Array<Any>>().joinToString() }
        every { get(R.string.dispatch_no_permission, *anyVararg()) } answers { "no permission: " + secondArg<Array<Any>>().joinToString() }
    }
    private val split = mockk<SplitSessionManager>(relaxed = true) {
        every { state } returns MutableStateFlow(SplitSessionState.Idle)
    }
    private val dispatcher = testDispatcher(context = context, splitSessionManager = split, appStrings = strings)

    private val url = ActionDef(command = "url", displayName = "u", kind = "url",
        payload = """{"url":"https://api.example.com/hook?token=SECRET"}""")

    @Test fun `no handler app gives the class name, not the intent`() = runBlocking {
        every { context.startActivity(any()) } throws
            ActivityNotFoundException("No Activity found to handle Intent { dat=https://api.example.com/hook?token=SECRET }")

        assertEquals("no app: ActivityNotFoundException", dispatcher.dispatch(url, null).reason)
    }

    @Test fun `a refused permission gives the class name`() = runBlocking {
        every { context.startActivity(any()) } throws SecurityException("Permission Denial: geo:53.9,27.5")

        assertEquals("no permission: SecurityException", dispatcher.dispatch(url, null).reason)
    }

    @Test fun `any other failure gives the class name`() = runBlocking {
        every { context.startActivity(any()) } throws IllegalStateException("yandexnavi://route?lat=53.9&token=SECRET")

        assertEquals("IllegalStateException", dispatcher.dispatch(url, null).reason)
    }

    // --- log lines: the label and the uri keep only the scheme and host of a link ---

    private fun dispatcherLog(): String {
        return ShadowLog.getLogsForTag("ActionDispatcher").joinToString("\n") { it.msg }
    }

    private fun failToStart() {
        ShadowLog.clear()
        every { context.startActivity(any()) } throws ActivityNotFoundException("no")
    }

    @Test fun `a url step logs the host of its link, not the token`() = runBlocking {
        failToStart()
        dispatcher.dispatch(url, null)

        val log = dispatcherLog()
        assertTrue(log, log.contains("url:https://api.example.com/hook?<redacted>: ActivityNotFoundException"))
        assertFalse(log, log.contains("SECRET"))
    }

    @Test fun `a call step logs no number`() = runBlocking {
        failToStart()
        dispatcher.dispatch(ActionDef("call", "c", "call", """{"phone":"+375291234567"}"""), null)

        val log = dispatcherLog()
        assertTrue(log, log.contains("dial:<phone>: ActivityNotFoundException"))
        assertFalse(log, log.contains("291234567"))
    }

    /** Dispatches [action] on a unit whose map answers [byd]/[amap], and returns the dispatcher's log. */
    private suspend fun navigateLog(action: ActionDef, byd: List<String> = emptyList(), amap: List<String> = emptyList()): String {
        val real = com.dika.app.navdata.NavigatorRegistry.resolveProbe
        com.dika.app.navdata.NavigatorRegistry.resolveProbe = { _, probe ->
            when {
                probe.startsWith("bydautomap://") -> byd
                probe.startsWith("androidamap://") -> amap
                else -> emptyList()
            }
        }
        try {
            failToStart()
            dispatcher.dispatch(action, null)
            return dispatcherLog()
        } finally {
            com.dika.app.navdata.NavigatorRegistry.resolveProbe = real
        }
    }

    @Test fun `a navigate step logs its deep link and label without coordinates`() = runBlocking {
        val log = navigateLog(
            ActionDef("navigate", "n", "navigate", """{"lat":53.9045,"lon":27.5615}"""),
            byd = listOf("com.byd.automap"),
        )

        assertTrue(log, log.contains("uri=bydautomap://route?<redacted>"))
        assertTrue(log, log.contains("label=navigate:<coords>"))
        assertFalse(log, log.contains("53.9045") || log.contains("27.5615"))
    }

    /** A standalone AMap build gets the amapuri dialect; an `app` left in an old payload changes nothing. */
    @Test fun `a standalone amap navigate step logs its deep link without coordinates`() = runBlocking {
        val log = navigateLog(
            ActionDef("navigate", "n", "navigate", """{"lat":53.9045,"lon":27.5615,"app":"maps"}"""),
            amap = listOf("com.autonavi.amapauto"),
        )

        assertTrue(log, log.contains("uri=amapuri://route/plan/?<redacted>"))
        assertTrue(log, log.contains("label=navigate:<coords>"))
        assertFalse(log, log.contains("53.9045") || log.contains("27.5615"))
    }
}
