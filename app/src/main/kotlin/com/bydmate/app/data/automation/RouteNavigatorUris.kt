package com.bydmate.app.data.automation

import android.net.Uri
import com.bydmate.app.navdata.NavPackages
import com.bydmate.app.util.Gcj02Converter

/**
 * Deep links of the map apps the `navigate` action can open (#190, #200, #305): Yandex Navigator
 * (default), 2GIS, Yandex Maps, Waze or AMap, chosen by the user in settings.
 *
 * The schemes disagree on everything except the intent action: Yandex takes named `lat`/`lon`
 * parameters, 2GIS takes a path segment with the LONGITUDE first, and AMap wants GCJ-02 instead of
 * the WGS-84 the GPS produces. Keeping all of that here means the dispatcher branches once on the
 * app and never on the coordinate order or the datum.
 */
@Suppress("TooManyFunctions") // one pair per app dialect: the whole object is a lookup table of links
object RouteNavigatorUris {

    /** SharedPreferences file the voice/agent settings already live in. */
    const val PREFS_NAME = "voice"
    const val KEY_ROUTE_NAVIGATOR = "route_navigator"

    const val YANDEX = "yandex"
    const val DGIS = "dgis"

    /**
     * Third settings value (#200): the same yandexmaps:// dialect that `app="maps"` reaches
     * per-command (see below) is now also a persisted "Навигатор для маршрутов" choice, so
     * routes/search/points without an explicit `app` land here too.
     */
    const val MAPS = "maps"

    /** Fourth settings value (#305): Waze, `waze://` with the latitude first. */
    const val WAZE = "waze"

    /**
     * Fifth settings value: the AMap family (高德) that Chinese DiLink units ship as the stock
     * navigator. One dialect covers BYD's build and the standalone AMap Auto apps, which differ
     * only by package name — the package itself is resolved per launch by
     * [com.bydmate.app.navdata.NavigatorRegistry], never assumed from this constant.
     */
    const val AMAP = "amap"

    const val YANDEX_PACKAGE = "ru.yandex.yandexnavi"
    const val DGIS_PACKAGE = "ru.dublgis.dgismobile"
    const val WAZE_PACKAGE = "com.waze"

    /** Only a last-resort pin: AMap units answer [com.bydmate.app.navdata.NavigatorRegistry] first. */
    const val AMAP_PACKAGE = "com.autonavi.amapauto"

    /** AMap requires a `sourceApplication` caller label on its viewMap link; it shows in their UI. */
    private const val AMAP_SOURCE = "BYDMate"

    /** Log/diagnostic names of the three deep links. */
    const val MODE_SEARCH = "search"
    const val MODE_SHOW = "show"
    const val MODE_ROUTE = "route"

    /** Stored value normalised: anything unset or unknown is the Yandex Navigator default. */
    fun normalize(value: String?): String = when (value) {
        DGIS -> DGIS
        MAPS -> MAPS
        WAZE -> WAZE
        AMAP -> AMAP
        else -> YANDEX
    }

    fun packageOf(navigator: String): String = when (normalize(navigator)) {
        DGIS -> DGIS_PACKAGE
        WAZE -> WAZE_PACKAGE
        AMAP -> AMAP_PACKAGE
        else -> YANDEX_PACKAGE
    }

    /**
     * Packages «навигатор» launches, tried in order (#334, #416): the app chosen in «Навигатор для
     * маршрутов» ([chosen] is the stored value), then the Yandex Navigator, so a chosen app that is
     * not installed falls back the way routes do. AMap is the exception: on a Chinese unit the
     * Yandex Navigator is simply absent, and its five-package list is already the whole search.
     */
    fun launchPackages(chosen: String?): List<String> = when (chosen) {
        AMAP -> NavPackages.AMAP_UI.toList()
        MAPS -> NavPackages.YANDEX_MAPS.toList() + YANDEX_PACKAGE
        DGIS, WAZE -> listOf(packageOf(chosen), YANDEX_PACKAGE)
        else -> listOf(YANDEX_PACKAGE)
    }

    /** Free-text search on the map ("найди кафе"). */
    fun search(navigator: String, query: String): String = when (normalize(navigator)) {
        DGIS -> "dgis://2gis.ru/search/${Uri.encode(query)}"
        WAZE -> "waze://?q=${Uri.encode(query)}"
        AMAP -> "amapuri://search/general?sourceApplication=$AMAP_SOURCE" +
            "&keyword=${Uri.encode(query)}"
        else -> "yandexnavi://map_search?text=${Uri.encode(query)}"
    }

    /**
     * Pin without a route. [label] is the pin caption — Yandex and AMap carry one, the 2GIS and
     * Waze links take none.
     */
    fun showPoint(navigator: String, lat: Double, lon: Double, label: String?): String = when (normalize(navigator)) {
        DGIS -> "dgis://2gis.ru/geo/$lon,$lat"
        WAZE -> "waze://?ll=$lat,$lon"
        AMAP -> amapViewPoint(lat, lon, label)
        else -> buildString {
            append("yandexnavi://show_point_on_map?lat=$lat&lon=$lon&zoom=14")
            if (label != null) append("&desc=${Uri.encode(label)}")
        }
    }

    /** Car route to the point. */
    fun route(navigator: String, lat: Double, lon: Double): String = when (normalize(navigator)) {
        DGIS -> "dgis://2gis.ru/routeSearch/rsType/car/to/$lon,$lat"
        WAZE -> "waze://?ll=$lat,$lon&navigate=yes"
        AMAP -> amapRoute(lat, lon)
        else -> "yandexnavi://build_route_on_map?lat_to=$lat&lon_to=$lon"
    }

    /**
     * AMap's pin view. `dev=0` declares the coordinates ALREADY GCJ-02, which is why the pair is
     * converted here: the app stores WGS-84 everywhere, so sending it raw would land the pin
     * 100-700 m off. [Gcj02Converter] returns the input untouched outside China, so a Russian
     * coordinate is unaffected either way.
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

    /**
     * Waze's own saved Home or Work, route started (#334). [shortcut] is "home" or "work", the
     * two favorites Waze's public deep-link docs name.
     */
    fun wazeFavorite(shortcut: String): String = "waze://?favorite=$shortcut&navigate=yes"

    /**
     * Yandex Maps' own dialect (#200), reached either per command with `app="maps"` or, since
     * the setting grew a third value, when [MAPS] is the chosen navigator — Maps is a separate
     * app from the Navigator and speaks `yandexmaps://`. The route form leaves the start point
     * empty (`rtext=~to`, "from me"); that form is absent from Yandex' public docs but is what
     * current Maps builds honour.
     */
    fun mapsSearch(query: String): String = "yandexmaps://maps.yandex.ru/?text=${Uri.encode(query)}"

    /** Pin without a route. The `pt` dialect carries no caption, so the label stays in the log. */
    fun mapsShowPoint(lat: Double, lon: Double): String = "yandexmaps://maps.yandex.ru/?pt=$lat,$lon&z=14"

    fun mapsRoute(lat: Double, lon: Double): String = "yandexmaps://maps.yandex.ru/?rtext=~$lat,$lon&rtt=auto"
}
