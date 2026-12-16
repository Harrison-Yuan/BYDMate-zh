package com.bydmate.app.navdata

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

/**
 * Works out which map application on this head unit can actually take a navigation deep link.
 *
 * Chinese DiLink units ship BYD's own AMap build, and its package name moves with the model year
 * ([NavPackages.BYD_MAP]); dealer and aftermarket installs use one of the AMap Auto variants
 * ([NavPackages.AMAP_AUTO]). Pinning a single package in [com.bydmate.app.data.automation.RouteNavigatorUris]
 * would therefore break on the units this exists for, so the package is resolved at launch from
 * what the firmware really has installed.
 *
 * Resolution is by capability, not by name: a package qualifies when it answers one of the probe
 * URIs below. That is what makes an unlisted build work too — it still handles `geo:`, the Android
 * map protocol every navigation app registers. Known names only decide the ORDER, BYD's own map
 * first because it is the one the driver sees on screen.
 *
 * Reads nothing beyond the package manager, and never stores a package list: an install, update or
 * uninstall between two navigate commands takes effect on the next one.
 */
object NavigatorRegistry {

    private const val TAG = "NavigatorRegistry"

    /**
     * Probes in preference order. BYD's Automap scheme comes first — that is what the stock map
     * on a Chinese DiLink unit answers (verified on `com.byd.automap`, 2026-12-16; it declares no
     * `androidamap` or `geo` filter at all). AMap's own scheme comes next so a build that handles
     * one but rejects the other still loses to one that answers both; `geo:` is the fallback that
     * catches any map app at all. Coordinates are a fixed Beijing point — no driver location is
     * sent, and the value never affects which activity resolves.
     */
    private val PROBES = listOf(
        "bydautomap://viewMap?poiname=&lat=39.90469&lon=116.40717",
        "androidamap://viewMap?sourceApplication=BYDMate&poiname=&lat=39.90469&lon=116.40717&dev=0",
        "geo:0,0?q=39.90469,116.40717",
    )

    /**
     * The package to pin a navigate intent to, or null when no map app on this unit resolves a
     * probe. Callers fall back to [com.bydmate.app.data.automation.RouteNavigatorUris.packageOf],
     * which keeps working for a unit where the chosen navigator is installed but the package
     * manager refuses to say so.
     */
    fun preferredPackage(context: Context): String? {
        val candidates = candidates(context)
        Log.i(TAG, "navigate: amap candidates=${candidates.size}")
        return candidates.firstOrNull()
    }

    /**
     * Map packages that resolve a probe, ordered: BYD's map, then AMap Auto, then anything else
     * that answered, name-sorted so the result does not depend on the firmware's resolve order.
     */
    fun candidates(context: Context): List<String> {
        val answering = answeringPackages(context)
        if (answering.isEmpty()) return emptyList()
        val prioritized = (NavPackages.BYD_MAP + NavPackages.AMAP_AUTO).filter { it in answering }
        val rest = answering.filter { it !in prioritized }.sorted()
        return prioritized + rest
    }

    /** Packages that resolve at least one probe URI, in probe order. */
    private fun answeringPackages(context: Context): Set<String> {
        val answering = linkedSetOf<String>()
        for (probe in PROBES) {
            answering.addAll(runCatching { resolveProbe(context, probe) }.getOrDefault(emptyList()))
        }
        return answering
    }

    /**
     * Test seam for the package-manager lookup, the same shape [com.bydmate.app.agent.SettlementSearchClient]
     * uses for its endpoints: the ordering rules below are what regresses, not the framework call.
     */
    internal var resolveProbe: (Context, String) -> List<String> = { context, probe ->
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(probe))
        context.packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }
    }
}
