package com.dika.app.data.automation

import android.net.Uri
import com.dika.app.navdata.NavPackages
import com.dika.app.navdata.NavigatorRegistry
import com.dika.app.util.Gcj02Converter

/**
 * Deep links of the AMap family (高德) — the only navigation apps this build addresses.
 *
 * The family speaks three dialects, and which one to use follows the scheme
 * [com.dika.app.navdata.NavigatorRegistry] saw the package ANSWER with, never a name assumption:
 * BYD's stock Automap declares `bydautomap://` only (it has no `androidamap`/`amapuri`/`geo`
 * filter at all, confirmed on `com.byd.automap` 2026-12-16); the standalone AMap builds answer
 * `androidamap://`/`amapuri://`; and a build that answers nothing else still speaks `geo:`, the
 * Android map protocol, which is also the last resort when the unit has no AMap package we know.
 *
 * AMap wants GCJ-02 instead of the WGS-84 the GPS produces, and the conversion belongs here rather
 * than at the call sites, so the dispatcher never branches on the datum or the coordinate order.
 */
@Suppress("TooManyFunctions") // one pair per dialect: the whole object is a lookup table of links
object RouteNavigatorUris {

    /** SharedPreferences file the voice/agent settings already live in. */
    const val PREFS_NAME = "voice"

    /** AMap requires a `sourceApplication` caller label on its viewMap link; it shows in their UI. */
    private const val AMAP_SOURCE = "DiKa"

    /** Log/diagnostic names of the three deep links. */
    const val MODE_SEARCH = "search"
    const val MODE_SHOW = "show"
    const val MODE_ROUTE = "route"

    /**
     * Packages «导航» launches: every build that presents an AMap UI, tried in the order
     * [NavPackages.AMAP_UI] lists them (BYD's own map first, because it is the one on screen).
     */
    fun launchPackages(): List<String> = NavPackages.AMAP_UI.toList()

    /**
     * Free-text search on the map ("找一下附近的加油站").
     *
     * [scheme] is the probe scheme [com.dika.app.navdata.NavigatorRegistry] saw the resolved
     * package answer with, and it picks the dialect; null keeps the standalone AMap links.
     */
    fun search(query: String, scheme: String? = null): String = when (scheme) {
        NavigatorRegistry.SCHEME_BYD -> bydSearch(query)
        NavigatorRegistry.SCHEME_GEO -> "geo:0,0?q=${Uri.encode(query)}"
        else -> "amapuri://search/general?sourceApplication=$AMAP_SOURCE" +
            "&keyword=${Uri.encode(query)}"
    }

    /**
     * Pin without a route. [label] is the pin caption; the `geo:` dialect carries none, so it is
     * dropped there. [scheme] chooses the dialect, see [search].
     */
    fun showPoint(
        lat: Double,
        lon: Double,
        label: String?,
        scheme: String? = null,
    ): String = when (scheme) {
        NavigatorRegistry.SCHEME_BYD -> bydViewPoint(lat, lon, label)
        // geo: carries plain WGS-84 by convention — the receiving app applies its own
        // datum handling, so no conversion here (unlike the GCJ-02 AMap dialects).
        NavigatorRegistry.SCHEME_GEO -> "geo:$lat,$lon"
        else -> amapViewPoint(lat, lon, label)
    }

    /** Car route to the point. [scheme] chooses the dialect, see [search]. */
    fun route(
        lat: Double,
        lon: Double,
        label: String? = null,
        scheme: String? = null,
    ): String = when (scheme) {
        NavigatorRegistry.SCHEME_BYD -> bydRoute(lat, lon, label)
        // A geo: query of "lat,lon" asks the map to route to that point (Android intent
        // convention); plain WGS-84, see the note in [showPoint].
        NavigatorRegistry.SCHEME_GEO -> "geo:0,0?q=$lat,$lon"
        else -> amapRoute(lat, lon)
    }

    /**
     * BYD Automap's saved Home or Work destination ([shortcut] is "home" or "work"), or null for a
     * dialect that has no such link. Verified on a DiLink unit 2026-12-16: the link plans the route
     * to the map's own saved address and lands on the route preview.
     */
    fun bydShortcut(shortcut: String, scheme: String?): String? =
        if (scheme != NavigatorRegistry.SCHEME_BYD) null
        else when (shortcut) {
            "home" -> "bydautomap://launch_go_home"
            "work" -> "bydautomap://launch_go_company"
            else -> null
        }

    /**
     * BYD Automap (`bydautomap://`, verified on a DiLink unit 2026-12-16): `searchBase` opens the
     * keyword search results and needs no coordinates, unlike `viewMap`/`route` which take
     * `dlat`/`dlon` (or `lat`/`lon`) and are converted to GCJ-02 for the same reason as AMap.
     */
    private fun bydSearch(query: String): String =
        "bydautomap://searchBase?keyword=${Uri.encode(query)}"

    /**
     * `dev=0` states the coordinates are ALREADY GCJ-02 — the parameter AMap's URI API marks as
     * required. Automap is a rebrand of AMap's build and plausibly parses it; its default when the
     * parameter is absent is undocumented, and a wrong assumption there puts the pin 100-700 m off.
     * Sending it explicitly is correct under the AMap convention and inert if Automap ignores
     * unknown parameters, so it strictly beats omitting the parameter (no head-unit test needed).
     */
    private fun bydViewPoint(lat: Double, lon: Double, label: String?): String {
        val (gLat, gLon) = Gcj02Converter.wgs84ToGcj02(lat, lon)
        return buildString {
            append("bydautomap://viewMap?poiname=")
            if (label != null) append(Uri.encode(label))
            append("&lat=$gLat&lon=$gLon&dev=0")
        }
    }

    /**
     * `route` opens the route preview; `navi` (a separate authority of the same handler) would
     * start guidance directly. Keeping `route` matches what the standalone AMap links do: the
     * driver sees the route before starting it. [dev=0][bydViewPoint] declares the GCJ-02
     * destination the same way the AMap route link does.
     */
    private fun bydRoute(lat: Double, lon: Double, label: String?): String {
        val (gLat, gLon) = Gcj02Converter.wgs84ToGcj02(lat, lon)
        return buildString {
            append("bydautomap://route?")
            if (!label.isNullOrBlank()) append("dname=${Uri.encode(label)}&")
            append("dlat=$gLat&dlon=$gLon&dev=0")
        }
    }

    /**
     * AMap's pin view. `dev=0` declares the coordinates ALREADY GCJ-02, which is why the pair is
     * converted here: the app stores WGS-84 everywhere, so sending it raw would land the pin
     * 100-700 m off. [Gcj02Converter] is the identity for coordinates outside China, so a point
     * that is not on the Chinese grid passes through unchanged.
     */
    private fun amapViewPoint(lat: Double, lon: Double, label: String?): String {
        val (gLat, gLon) = Gcj02Converter.wgs84ToGcj02(lat, lon)
        return buildString {
            append("androidamap://viewMap?sourceApplication=$AMAP_SOURCE")
            if (label != null) append("&poiname=${Uri.encode(label)}")
            append("&lat=$gLat&lon=$gLon&dev=0")
        }
    }

    /** AMap car route (`t=0`), from the driver's position to a GCJ-02 destination. */
    private fun amapRoute(lat: Double, lon: Double): String {
        val (gLat, gLon) = Gcj02Converter.wgs84ToGcj02(lat, lon)
        return "amapuri://route/plan/?sourceApplication=$AMAP_SOURCE" +
            "&sname=&dlat=$gLat&dlon=$gLon&dev=0&t=0"
    }
}
