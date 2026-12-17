package com.dika.app

import com.dika.app.data.automation.RouteNavigatorUris
import com.dika.app.navdata.NavPackages

/**
 * Everything this fork assumes about where the car is sold.
 *
 * The upstream project targets Russian and Belarusian owners; this build is for Chinese owners and
 * does not attempt to serve anyone else. Most values below are a DEFAULT, never a restriction: the
 * Yandex/2GIS/Waze deep links, the OSM tiles and the other assistant languages all stay in the app
 * and stay selected-able, because deleting them buys nothing (the speech models are downloaded at
 * runtime, not bundled) and keeping them is what lets this fork still pull upstream commits.
 *
 * The interface language is the exception: only Chinese and English are offered, so the four other
 * upstream translations are gone from the picker rather than merely unfavoured.
 *
 * They live in one file on purpose. Scattered across SettingsRepository, ActionDispatcher and the
 * widget code, these choices drift apart and quietly combine into broken pairs — a Chinese default
 * language next to a Yandex default navigator makes "导航回家" launch an app the car does not have.
 * A single file also concentrates every upstream merge conflict in one place.
 */
object Region {

    /**
     * Interface language of an install that never chose one. Upstream keeps Russian for its own
     * installed base; there is none here, so a fresh install and an upgraded one agree (LocaleBootstrap).
     */
    const val UI_LANGUAGE = "zh"

    /** The assistant language default is NOT here: it lives with the enum, VoiceLanguage.DEFAULT. */

    /** Renminbi; every tariff the app ships a default for is quoted in it. */
    const val CURRENCY = "CNY"

    /**
     * Home (AC) charging, CNY per kWh. Chinese residential rates are time-of-use; the flat 平段
     * figure is the honest single number, and the off-peak night rate (about 0.2361) belongs in
     * Settings → tariff periods, where a dated table overrides this.
     */
    const val HOME_TARIFF = "0.5464"

    /**
     * Public DC charging, CNY per kWh, energy plus service fee. Real prices start near 0.81 and the
     * common band is 1.39-2.39 depending on city, operator and hour; the lower middle of that band
     * is used so a first cost figure reads plausible rather than inflated.
     */
    const val DC_TARIFF = "1.60"

    /** OpenStreetMap tiles are unreachable and unmapped enough in China that a fresh install must
     *  not start on them; AMap's road tiles need no API key and work on the head unit's network. */
    const val MAP_TILE_SOURCE = "amap"

    /** «Навигатор для маршрутов» / 路线导航应用 of a fresh install. Resolved to a real package at
     *  launch by [com.dika.app.navdata.NavigatorRegistry], so BYD's build and AMap Auto both work. */
    const val ROUTE_NAVIGATOR = RouteNavigatorUris.AMAP

    /**
     * App the instrument-cluster projection moves to the cluster display, and the app the widget's
     * left tap opens. Projection only relocates a window — it reads no guidance data — so pointing it
     * at BYD's map works today; the HUD's turn arrows still do not, because the guidance reader is
     * gated on NavPackages.GUIDANCE_SOURCES (Yandex-only until a head-unit dump supplies AMap's ids).
     */
    val PROJECTION_TARGET_PACKAGE = NavPackages.STOCK_MAP_PACKAGE

    /** Same package behind the home-screen widget's left button. */
    val WIDGET_LEFT_TAP_PACKAGE = NavPackages.STOCK_MAP_PACKAGE
}
