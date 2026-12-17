package com.dika.app.data.automation

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.dika.app.navdata.NavPackages
import com.dika.app.navdata.NavigatorRegistry
import com.dika.app.util.AppStrings
import com.dika.app.data.local.LocalePreferences
import com.dika.app.data.local.entity.ActionDef
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Which deep link leaves the app, and to which package it is pinned. The dialect follows the scheme
 * [NavigatorRegistry] saw the unit's map answer with — BYD's Automap declares `bydautomap://` only,
 * a standalone AMap build `androidamap://`/`amapuri://`, and a unit with neither still gets an
 * unpinned `geo:` handoff instead of a silent no-op.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class ActionDispatcherNavigateTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val dispatcher = testDispatcher(context = app, appStrings = AppStrings(app))

    /** Captured before any test replaces the seam: JUnit builds a fresh instance per test. */
    private companion object {
        private val realResolver = NavigatorRegistry.resolveProbe
    }

    init {
        // The fallback reason below is asserted in Russian; another test may leave its language set.
        LocalePreferences(app).setLanguage("ru")
    }

    @After
    fun restoreResolver() {
        NavigatorRegistry.resolveProbe = realResolver
    }

    /** Answers only the probes it is given; the rest resolve to nothing. */
    private fun answering(byd: List<String> = emptyList(), amap: List<String> = emptyList()) {
        NavigatorRegistry.resolveProbe = { _, probe ->
            when {
                probe.startsWith("bydautomap://") -> byd
                probe.startsWith("androidamap://") -> amap
                else -> emptyList()
            }
        }
    }

    private fun actionDef(payload: String) =
        ActionDef(command = "", displayName = "navi", kind = "navigate", payload = payload)

    /** Dispatches [payload] and returns the result with the activity it started, if any. */
    private suspend fun open(payload: String): Pair<DispatchResult, Intent?> =
        dispatcher.dispatch(actionDef(payload), null) to shadowOf(app).nextStartedActivity

    @Test fun `a byd unit gets its own dialect, pinned, for every kind of command`() = runTest {
        answering(byd = listOf(NavPackages.BYD_AUTOMAP_PACKAGE))

        open("""{"shortcut":"home"}""").let { (res, intent) ->
            assertTrue("home: success", res.success)
            assertEquals("home: uri", "bydautomap://launch_go_home", intent!!.dataString)
            assertEquals("home: package", NavPackages.BYD_AUTOMAP_PACKAGE, intent.`package`)
            assertTrue("home: new task", intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        }
        open("""{"shortcut":"work"}""").let { (_, intent) ->
            assertEquals("work: uri", "bydautomap://launch_go_company", intent!!.dataString)
        }
        open("""{"shortcut":"dacha"}""").let { (res, intent) ->
            assertFalse("unknown shortcut: fails", res.success)
            assertEquals("unknown shortcut: no activity", null, intent)
        }
        open("""{"show":true,"lat":55.75,"lon":37.62,"label":"Кафе"}""").let { (res, intent) ->
            assertTrue("show point: success", res.success)
            assertEquals("show point: action", Intent.ACTION_VIEW, intent!!.action)
            assertTrue("show point: uri", intent.dataString!!.startsWith("bydautomap://viewMap?"))
            assertTrue("show point: label", intent.dataString!!.contains("poiname="))
        }
        open("""{"lat":57.0,"lon":36.0}""").let { (res, intent) ->
            assertTrue("route: success", res.success)
            assertEquals("route: uri", "bydautomap://route?dlat=57.0&dlon=36.0&dev=0", intent!!.dataString)
        }
        open("""{"query":"аэропорт Сочи"}""").let { (_, intent) ->
            assertEquals(
                "search: uri",
                "bydautomap://searchBase?keyword=${Uri.encode("аэропорт Сочи")}",
                intent!!.dataString,
            )
        }
    }

    @Test fun `a standalone amap unit keeps the androidamap dialect`() = runTest {
        answering(amap = listOf("com.autonavi.amapauto"))

        open("""{"lat":57.0,"lon":36.0}""").let { (res, intent) ->
            assertTrue("route: success", res.success)
            assertEquals("route: package", "com.autonavi.amapauto", intent!!.`package`)
            assertTrue("route: uri", intent.dataString!!.startsWith("amapuri://route/plan/"))
            assertEquals("route: reason", null, res.reason)
        }
        open("""{"query":"кафе"}""").let { (_, intent) ->
            assertTrue("search: uri", intent!!.dataString!!.startsWith("amapuri://search/general?"))
        }
        open("""{"show":true,"lat":55.75,"lon":37.62}""").let { (_, intent) ->
            assertTrue("show: uri", intent!!.dataString!!.startsWith("androidamap://viewMap?"))
        }
    }

    /**
     * A unit whose map we have never seen: the command still leaves the app as an unpinned `geo:`
     * intent the system default map can answer, and the result says the AMap build was missing.
     */
    @Test fun `no known amap package hands the link to the system map unpinned`() = runTest {
        answering()
        open("""{"lat":57.0,"lon":36.0}""").let { (res, intent) ->
            assertTrue("success: ${res.reason}", res.success)
            assertEquals("uri", "geo:0,0?q=57.0,36.0", intent!!.dataString)
            assertEquals("not pinned", null, intent.`package`)
            assertTrue("reason: ${res.reason}", res.reason!!.contains("Amap"))
        }
        open("""{"show":true,"lat":55.75,"lon":37.62}""").let { (_, intent) ->
            assertEquals("show uri", "geo:55.75,37.62", intent!!.dataString)
        }
    }

    /** Home/Work is saved inside BYD's map only; elsewhere the command opens the map unpinned. */
    @Test fun `a shortcut without any byd automap opens the map instead of doing nothing`() = runTest {
        answering(amap = listOf("com.autonavi.amapauto"))
        open("""{"shortcut":"home"}""").let { (res, intent) ->
            assertTrue("success: ${res.reason}", res.success)
            // The bare form is "show me where I am". With a ?q= the same numbers become a SEARCH at
            // 0,0 — Null Island in the Gulf of Guinea — and the driver gets empty results.
            assertEquals("uri", "geo:0,0", intent!!.dataString)
            assertEquals("no query, so not a search", null, Uri.parse(intent.dataString).query)
            assertEquals("not pinned", null, intent.`package`)
        }
    }

    /** The start button lives in a window this build cannot read yet, so nothing ever waits for it. */
    @Test fun `auto go is never supported`() {
        assertFalse(dispatcher.autoGoSupported(org.json.JSONObject("""{"shortcut":"home"}""")))
        assertFalse(dispatcher.autoGoSupported(org.json.JSONObject("""{"lat":57.0,"lon":36.0,"go":true}""")))
        assertFalse(dispatcher.autoGoWillRun(org.json.JSONObject("""{"lat":57.0,"lon":36.0,"go":true}""")))
    }

    /** AgentTools waits for the package the intent was pinned to, so this must agree with the routing. */
    @Test fun `willOpenPinned follows the routing`() {
        answering()
        assertEquals(null, dispatcher.willOpenPinned(org.json.JSONObject("""{"lat":57.0,"lon":36.0}""")))
        assertEquals(null, dispatcher.willOpenPinned(org.json.JSONObject("""{"shortcut":"home"}""")))

        answering(amap = listOf("com.autonavi.amapauto"))
        assertEquals("com.autonavi.amapauto", dispatcher.willOpenPinned(org.json.JSONObject("""{"lat":57.0,"lon":36.0}""")))
        // Only Automap resolves its own saved addresses, so a shortcut pins only to a BYD candidate.
        assertEquals(null, dispatcher.willOpenPinned(org.json.JSONObject("""{"shortcut":"home"}""")))

        answering(byd = listOf(NavPackages.BYD_AUTOMAP_PACKAGE))
        assertEquals(
            NavPackages.BYD_AUTOMAP_PACKAGE,
            dispatcher.willOpenPinned(org.json.JSONObject("""{"shortcut":"home"}""")),
        )
    }
}
