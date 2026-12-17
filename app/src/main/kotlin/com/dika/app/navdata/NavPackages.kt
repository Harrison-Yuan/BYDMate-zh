package com.dika.app.navdata

/**
 * Packages the app treats as a map / navigation counterpart: the AMap family Chinese DiLink units
 * ship, and the builds an owner can install over them.
 */
object NavPackages {

    /**
     * The stock map app of a Chinese DiLink 3/4 unit, confirmed on a 2026 firmware
     * (`13.1.22.2605270.1`): it presents itself as BYD's Automap build and answers the
     * `bydautomap://` scheme, not `androidamap://`.
     */
    const val BYD_AUTOMAP_PACKAGE = "com.byd.automap"

    /** The map a DiLink 3/4+ car ships with: the default target for projection, launch and the widget. */
    const val STOCK_MAP_PACKAGE = BYD_AUTOMAP_PACKAGE

    /**
     * BYD's own map: an AMap build rebranded per model year, so the package differs across
     * firmwares (`com.byd.automap` on the Android 10 DiLink units confirmed 2026-12-16;
     * `com.byd.launchermap` and `com.byd.map` seen under other names). Listed first because it is
     * the navigator a Chinese owner actually sees on screen.
     */
    val BYD_MAP = setOf(
        BYD_AUTOMAP_PACKAGE,
        "com.byd.launchermap",
        "com.byd.map",
    )

    /** Standalone AMap Auto builds: the car edition, its low-memory lite variant and the tablet one. */
    val AMAP_AUTO = setOf(
        "com.autonavi.amapauto",
        "com.autonavi.amapautolite",
        "com.autonavi.amapauto.pad",
    )

    /**
     * Every package that presents an AMap UI. Used for deep links, the setup pre-check and the
     * diagnostic package tables; NOT the HUD receiver — `com.byd.amapservice` has no window and
     * lives in [com.dika.app.hud.HudAmapBroadcaster.RECEIVER_PACKAGES] instead.
     */
    val AMAP_UI = BYD_MAP + AMAP_AUTO

    /**
     * Packages the guidance reader is allowed to open a window of, and whose navigation
     * notifications it mirrors — in short, the apps that can feed the HUD's turn arrows, the
     * instrument-cluster card and the «导航还有多久» voice answer.
     *
     * EMPTY. The reader matches widgets by an app's private view ids, so admitting a package
     * without a known layout would hand the HUD a silently empty route instead of no route. The
     * only layout this build ever had was a foreign navigator's, and that reader is gone; AMap
     * Auto and BYD's Automap have no dumped window structure yet, so nothing can be admitted
     * honestly.
     *
     * This is the ONLY missing piece: [NavGuidanceHub], the HUD output channels, the cluster card,
     * `NaviGoButton` and the voice question all still work and are written for a populated source.
     * A real `uiautomator dump` (plus a navigation notification sample) from a Chinese head unit
     * yields the AMap view-id table; adding those packages here revives the whole chain.
     */
    val GUIDANCE_SOURCES: Set<String> = emptySet()
}
