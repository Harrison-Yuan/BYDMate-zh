package com.dika.app.data.automation

import com.dika.app.data.backup.BackupManager
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What a fork upgrade leaves behind. There is no navigator to choose any more — every deep link
 * addresses the AMap family — but a unit installed before this change still holds the retired
 * selector's value ("yandex"/"dgis"/"maps"/"waze") under `route_navigator` in the "voice"
 * preferences, and so does an archive exported from it. Nothing reads that key, which makes the
 * guarantee worth pinning the one below: a backup must not carry a dead foreign choice back onto
 * the unit.
 *
 * Robolectric because the query encoder is android.net.Uri.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class RouteNavigatorUrisTest {

    @Test fun `the retired navigator key never comes back through a backup`() {
        assertEquals("voice", RouteNavigatorUris.PREFS_NAME)
        val excluded = BackupManager.EXCLUDED_PREFS_KEYS["voice"].orEmpty()
        assertEquals(true, "route_navigator" in excluded)
    }

    @Test fun `the deep link names are the three kinds the dispatcher sends`() {
        assertEquals("search", RouteNavigatorUris.MODE_SEARCH)
        assertEquals("show", RouteNavigatorUris.MODE_SHOW)
        assertEquals("route", RouteNavigatorUris.MODE_ROUTE)
    }
}
