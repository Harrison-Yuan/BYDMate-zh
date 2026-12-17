package com.dika.app.navdata

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

/**
 * Works out which map application on this head unit can actually take a navigation deep link.
 *
 * Chinese DiLink units ship BYD's own AMap build, and its package name moves with the model year
 * ([NavPackages.BYD_MAP]); dealer and aftermarket installs use one of the AMap Auto variants
 * ([NavPackages.AMAP_AUTO]). Pinning a single package in [com.dika.app.data.automation.RouteNavigatorUris]
 * would therefore break on the units this exists for, so the package is resolved at launch from
 * what the firmware really has installed.
 *
 * Resolution is by capability, not by name: a package qualifies when it answers one of the probe
 * URIs below. That is what makes an unlisted build work too — it still handles `geo:`, the Android
 * map protocol every navigation app registers. Known names only decide the ORDER, BYD's own map
 * first because it is the one the driver sees on screen.
 *
 * A candidate carries WHICH scheme it answered with, and that scheme — not the package name —
 * decides the deep-link dialect in [com.dika.app.data.automation.RouteNavigatorUris]: BYD's
 * Automap only declares `bydautomap://`, while other BYD-branded builds (DiLink 5+ ships
 * `com.byd.launchermap`) answer the standalone `androidamap://` instead. Picking the dialect by
 * name would hand such a build a link its manifest does not have.
 *
 * Reads nothing beyond the package manager, and never stores a package list: an install, update or
 * uninstall between two navigate commands takes effect on the next one.
 */
object NavigatorRegistry {

    private const val TAG = "NavigatorRegistry"

    /** Deep-link dialect markers: the scheme a candidate answered with. */
    const val SCHEME_BYD = "bydautomap"
    const val SCHEME_AMAP = "androidamap"
    const val SCHEME_GEO = "geo"

    /** A map package that answered a probe, and the scheme it answered it with. */
    data class Candidate(val packageName: String, val scheme: String)

    /**
     * Probes in preference order. BYD's Automap scheme comes first — that is what the stock map
     * on a Chinese DiLink unit answers (verified on `com.byd.automap`, 2026-12-16; it declares no
     * `androidamap` or `geo` filter at all). AMap's own scheme comes next so a build that handles
     * one but rejects the other still loses to one that answers both; `geo:` is the fallback that
     * catches any map app at all. Coordinates are a fixed Beijing point — no driver location is
     * sent, and the value never affects which activity resolves.
     */
    private val PROBES = listOf(
        SCHEME_BYD to "bydautomap://viewMap?poiname=&lat=39.90469&lon=116.40717",
        SCHEME_AMAP to "androidamap://viewMap?sourceApplication=DiKa&poiname=&lat=39.90469&lon=116.40717&dev=0",
        SCHEME_GEO to "geo:0,0?q=39.90469,116.40717",
    )

    /**
     * The package to pin a navigate intent to, or null when no map app on this unit resolves a probe.
     * A null is not a failure: [com.dika.app.data.automation.ActionDispatcher] then sends an unpinned
     * `geo:` link, which hands the route to whatever map Android considers the system default instead
     * of pretending a package we never saw is installed.
     */
    fun preferredPackage(context: Context): String? {
        val first = candidates(context).firstOrNull()
        Log.i(TAG, "navigate: amap candidates=${first?.packageName}/${first?.scheme ?: "none"}")
        return first?.packageName
    }

    /**
     * Map packages that resolve a probe, ordered: BYD's map, then AMap Auto, then anything else
     * that answered, name-sorted so the result does not depend on the firmware's resolve order.
     * Each candidate answers with the highest-preference scheme it resolved.
     */
    fun candidates(context: Context): List<Candidate> {
        val answering = answeringSchemes(context)
        if (answering.isEmpty()) return emptyList()
        val prioritized = (NavPackages.BYD_MAP + NavPackages.AMAP_AUTO).filter { it in answering }
        val rest = answering.keys.filter { it !in prioritized }.sorted()
        return (prioritized + rest).map { Candidate(it, answering.getValue(it)) }
    }

    /** Package → the first (highest-preference) probe scheme it answered. */
    private fun answeringSchemes(context: Context): Map<String, String> {
        val answering = LinkedHashMap<String, String>()
        for ((scheme, probe) in PROBES) {
            for (pkg in runCatching { resolveProbe(context, probe) }.getOrDefault(emptyList())) {
                answering.putIfAbsent(pkg, scheme)
            }
        }
        return answering
    }

    /**
     * Test seam for the package-manager lookup, the same shape [com.dika.app.agent.SettlementSearchClient]
     * uses for its endpoints: the ordering rules below are what regresses, not the framework call.
     */
    internal var resolveProbe: (Context, String) -> List<String> = { context, probe ->
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(probe))
        context.packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }
    }
}
