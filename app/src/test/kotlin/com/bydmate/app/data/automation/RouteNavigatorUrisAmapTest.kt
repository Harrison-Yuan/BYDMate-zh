package com.bydmate.app.data.automation

import android.net.Uri
import com.bydmate.app.navdata.NavPackages
import com.bydmate.app.navdata.NavigatorRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * AMap takes GCJ-02 ("mars coordinates") where every other app on this list takes the WGS-84 the
 * GPS reports, and says so through `dev=0`. A raw hand-off would drop the pin a few hundred metres
 * from the destination with no error anywhere — the failure this file exists to make impossible.
 *
 * The offsets are asserted as a band rather than a fixed number: [com.bydmate.app.util.Gcj02Converter]
 * is a published formula, and pinning its exact output here would only re-test that formula.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class RouteNavigatorUrisAmapTest {

    /** Tiananmen, WGS-84 as stored by the app. */
    private val beijingLat = 39.90469
    private val beijingLon = 116.40717

    /** Moscow: outside China, where the converter must hand the pair straight through. */
    private val moscowLat = 55.7558
    private val moscowLon = 37.6173

    @Test fun `amap is a valid settings selection`() {
        assertEquals(RouteNavigatorUris.AMAP, RouteNavigatorUris.normalize("amap"))
        assertEquals("com.autonavi.amapauto", RouteNavigatorUris.packageOf(RouteNavigatorUris.AMAP))
    }

    /** An unset or misspelled value must never silently land on the Chinese navigator. */
    @Test fun `unknown values still default to yandex`() {
        assertEquals(RouteNavigatorUris.YANDEX, RouteNavigatorUris.normalize("gaode"))
        assertEquals(RouteNavigatorUris.YANDEX, RouteNavigatorUris.normalize(null))
    }

    @Test fun `view point sends gcj02 and declares dev zero`() {
        val uri = Uri.parse(RouteNavigatorUris.showPoint(RouteNavigatorUris.AMAP, beijingLat, beijingLon, "天安门"))
        assertEquals("androidamap", uri.scheme)
        assertEquals("viewMap", uri.host)
        assertEquals("0", uri.getQueryParameter("dev"))
        assertEquals("BYDMate", uri.getQueryParameter("sourceApplication"))
        assertEquals("天安门", uri.getQueryParameter("poiname"))
        assertShiftedToGcj02(
            uri.getQueryParameter("lat")!!.toDouble(),
            uri.getQueryParameter("lon")!!.toDouble(),
        )
    }

    @Test fun `route sends gcj02 and asks for a driving route`() {
        val uri = Uri.parse(RouteNavigatorUris.route(RouteNavigatorUris.AMAP, beijingLat, beijingLon))
        assertEquals("amapuri", uri.scheme)
        assertEquals("0", uri.getQueryParameter("dev"))
        assertEquals("0", uri.getQueryParameter("t"))
        assertShiftedToGcj02(
            uri.getQueryParameter("dlat")!!.toDouble(),
            uri.getQueryParameter("dlon")!!.toDouble(),
        )
    }

    @Test fun `search encodes chinese keywords`() {
        assertEquals(
            "amapuri://search/general?sourceApplication=BYDMate&keyword=%E5%85%85%E7%94%B5%E7%AB%99",
            RouteNavigatorUris.search(RouteNavigatorUris.AMAP, "充电站"),
        )
    }

    /** The GCJ-02 shift only exists inside China; a Russian pin must arrive untouched. */
    @Test fun `coordinates outside china are passed through unchanged`() {
        val uri = Uri.parse(RouteNavigatorUris.showPoint(RouteNavigatorUris.AMAP, moscowLat, moscowLon, null))
        assertEquals(moscowLat, uri.getQueryParameter("lat")!!.toDouble(), 0.0)
        assertEquals(moscowLon, uri.getQueryParameter("lon")!!.toDouble(), 0.0)
    }

    /** Every other dialect keeps reading the raw WGS-84 pair it always did. */
    @Test fun `other navigators keep their own coordinate order`() {
        assertEquals(
            "dgis://2gis.ru/geo/$moscowLon,$moscowLat",
            RouteNavigatorUris.showPoint(RouteNavigatorUris.DGIS, moscowLat, moscowLon, "x"),
        )
        assertEquals(
            "waze://?ll=$moscowLat,$moscowLon",
            RouteNavigatorUris.showPoint(RouteNavigatorUris.WAZE, moscowLat, moscowLon, null),
        )
    }

    /**
     * «открой навигатор» on a Chinese unit: BYD's own Automap build first, then the other BYD
     * names, then AMap Auto, and no Yandex tail — the Navigator is not installed there, so
     * appending it only adds a launch that cannot resolve.
     */
    @Test fun `amap launch order is byds build then amap auto, without yandex`() {
        assertEquals(
            listOf(
                "com.byd.automap", "com.byd.launchermap", "com.byd.map",
                "com.autonavi.amapauto", "com.autonavi.amapautolite", "com.autonavi.amapauto.pad",
            ),
            RouteNavigatorUris.launchPackages(RouteNavigatorUris.AMAP),
        )
        assertEquals(NavPackages.AMAP_UI.size, RouteNavigatorUris.launchPackages(RouteNavigatorUris.AMAP).size)
    }

    // --- Dialect follows the probe scheme the package answered with (verified 2026-12-16) ---

    @Test fun `byd automap search uses searchBase with the keyword`() {
        assertEquals(
            "bydautomap://searchBase?keyword=%E5%85%85%E7%94%B5%E7%AB%99",
            RouteNavigatorUris.search(RouteNavigatorUris.AMAP, "充电站", NavigatorRegistry.SCHEME_BYD),
        )
    }

    @Test fun `byd automap viewMap sends gcj02 coordinates and the label`() {
        val uri = Uri.parse(
            RouteNavigatorUris.showPoint(
                RouteNavigatorUris.AMAP, beijingLat, beijingLon, "天安门", NavigatorRegistry.SCHEME_BYD,
            ),
        )
        assertEquals("bydautomap", uri.scheme)
        assertEquals("viewMap", uri.host)
        assertEquals("天安门", uri.getQueryParameter("poiname"))
        assertEquals("0", uri.getQueryParameter("dev"))
        assertShiftedToGcj02(
            uri.getQueryParameter("lat")!!.toDouble(),
            uri.getQueryParameter("lon")!!.toDouble(),
        )
    }

    /** A pin without a caption still carries an empty poiname, never the literal "null". */
    @Test fun `byd automap viewMap without a label keeps poiname empty`() {
        val uri = Uri.parse(
            RouteNavigatorUris.showPoint(
                RouteNavigatorUris.AMAP, beijingLat, beijingLon, null, NavigatorRegistry.SCHEME_BYD,
            ),
        )
        assertEquals("", uri.getQueryParameter("poiname"))
    }

    @Test fun `byd automap route sends dname and gcj02 destination`() {
        val uri = Uri.parse(
            RouteNavigatorUris.route(
                RouteNavigatorUris.AMAP, beijingLat, beijingLon, "天安门", NavigatorRegistry.SCHEME_BYD,
            ),
        )
        assertEquals("bydautomap", uri.scheme)
        assertEquals("route", uri.host)
        assertEquals("天安门", uri.getQueryParameter("dname"))
        assertEquals("0", uri.getQueryParameter("dev"))
        assertShiftedToGcj02(
            uri.getQueryParameter("dlat")!!.toDouble(),
            uri.getQueryParameter("dlon")!!.toDouble(),
        )
    }

    @Test fun `byd automap home and work shortcuts use its launch_go links`() {
        assertEquals(
            "bydautomap://launch_go_home",
            RouteNavigatorUris.bydShortcut("home", NavigatorRegistry.SCHEME_BYD),
        )
        assertEquals(
            "bydautomap://launch_go_company",
            RouteNavigatorUris.bydShortcut("work", NavigatorRegistry.SCHEME_BYD),
        )
        assertEquals(null, RouteNavigatorUris.bydShortcut("other", NavigatorRegistry.SCHEME_BYD))
    }

    /** A standalone AMap Auto build has no bydautomap links and keeps the androidamap dialect. */
    @Test fun `standalone amap keeps androidamap dialect and has no byd shortcuts`() {
        assertEquals(
            "amapuri://search/general?sourceApplication=BYDMate&keyword=%E5%85%85%E7%94%B5%E7%AB%99",
            RouteNavigatorUris.search(RouteNavigatorUris.AMAP, "充电站", NavigatorRegistry.SCHEME_AMAP),
        )
        assertEquals(null, RouteNavigatorUris.bydShortcut("home", NavigatorRegistry.SCHEME_AMAP))
        assertEquals(null, RouteNavigatorUris.bydShortcut("home", null))
    }

    /**
     * A map that only answers the generic `geo:` probe gets plain Android map intents with the
     * stored WGS-84 — the geo convention is unencrypted coordinates, converting here would shift
     * the pin the GCJ-02 band all over again.
     */
    @Test fun `geo answering map falls back to plain geo links without conversion`() {
        assertEquals(
            "geo:0,0?q=%E5%85%85%E7%94%B5%E7%AB%99",
            RouteNavigatorUris.search(RouteNavigatorUris.AMAP, "充电站", NavigatorRegistry.SCHEME_GEO),
        )
        val show = Uri.parse(
            RouteNavigatorUris.showPoint(
                RouteNavigatorUris.AMAP, beijingLat, beijingLon, "天安门", NavigatorRegistry.SCHEME_GEO,
            ),
        )
        assertEquals("geo", show.scheme)
        assertEquals(beijingLat, show.schemeSpecificPart.substringBefore("?").substringBefore(',').toDouble(), 0.0)
        assertEquals(beijingLon, show.schemeSpecificPart.substringBefore("?").substringAfter(',').toDouble(), 0.0)
        assertEquals(
            "geo:0,0?q=$beijingLat,$beijingLon",
            RouteNavigatorUris.route(RouteNavigatorUris.AMAP, beijingLat, beijingLon, null, NavigatorRegistry.SCHEME_GEO),
        )
    }

    private fun assertShiftedToGcj02(lat: Double, lon: Double) {
        assertNotEquals(beijingLat, lat, 0.0)
        val dLat = kotlin.math.abs(lat - beijingLat)
        val dLon = kotlin.math.abs(lon - beijingLon)
        // The real correction around Beijing is ~150 m in latitude and ~600 m in longitude.
        assertTrue("latitude shift $dLat is outside the GCJ-02 band", dLat in 0.0005..0.005)
        assertTrue("longitude shift $dLon is outside the GCJ-02 band", dLon in 0.002..0.02)
    }
}
