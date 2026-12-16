package com.bydmate.app.navdata

/**
 * Packages the app treats as a map / navigation counterpart: the Yandex guidance apps the feature
 * was built against (donor YANDEX_PKGS split into two sets), and the AMap family Chinese DiLink
 * units ship instead.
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

    val YANDEX_NAVI = setOf(
        "ru.yandex.yandexnavi",
        "ru.yandex.yandexnavi.inhouse",
        "ru.yandex.yandexnavi.rustore",
    )

    val YANDEX_MAPS = setOf(
        "ru.yandex.yandexmaps",
        "ru.yandex.yandexmaps.beta",
        "ru.yandex.yandexmaps.inhouse",
        "ru.yandex.yandexmaps.rustore",
    )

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
     * lives in [com.bydmate.app.hud.HudAmapBroadcaster.RECEIVER_PACKAGES] instead.
     */
    val AMAP_UI = BYD_MAP + AMAP_AUTO

    /**
     * All packages treated as guidance sources (a11y feed, notification mirror, HUD).
     *
     * Deliberately still Yandex-only: the guidance reader looks up view-ids and notification
     * fields by the donor app's private names ([com.bydmate.app.navdata.NavA11yExtractor]), so
     * admitting an AMap package here would parse its window with Yandex's ids and hand the HUD a
     * silently empty route instead of no route. Widening this is a data change, not a code change:
     * it needs a real `uiautomator dump` plus a navigation notification sample from the head unit
     * first, which yields either an AMap [com.bydmate.app.navdata.NavA11yExtractor] layout or the
     * `Notification.CATEGORY_NAVIGATION` gate that would make the package list unnecessary.
     */
    val GUIDANCE_SOURCES = YANDEX_NAVI + YANDEX_MAPS
}
