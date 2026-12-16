package com.bydmate.app

import com.bydmate.app.data.automation.RouteNavigatorUris
import com.bydmate.app.data.local.decideLanguage
import com.bydmate.app.data.repository.SettingsRepository
import com.bydmate.app.navdata.NavPackages
import com.bydmate.app.ui.widget.WidgetPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The region assumptions of this fork, in one place.
 *
 * These are not behaviour tests — they are a fence. Every value here was once a Russian or
 * Belarusian default living in an unrelated file, and the pairings drifting apart is what produced
 * bugs like "assistant language Chinese, route navigator Yandex". If a default changes by accident,
 * this fails and points straight at Region.kt instead of at a half-migrated install.
 */
class RegionTest {

    @Test fun `an install that never chose anything lands on the region settings`() {
        assertEquals("zh", Region.UI_LANGUAGE)
        assertEquals("CNY", Region.CURRENCY)
        assertEquals("amap", Region.MAP_TILE_SOURCE)
        assertEquals(RouteNavigatorUris.AMAP, Region.ROUTE_NAVIGATOR)
        assertEquals("com.byd.launchermap", Region.PROJECTION_TARGET_PACKAGE)
        assertEquals("zh", decideLanguage(setupCompleted = true))
    }

    /** Tariffs are quoted in CNY per kWh; these are the bands the owner reported for home and DC. */
    @Test fun `tariff defaults are parseable and inside the Chinese price bands`() {
        val home = Region.HOME_TARIFF.toDouble()
        val dc = Region.DC_TARIFF.toDouble()
        assertTrue("home tariff $home off the residential band", home in 0.2..0.8)
        assertTrue("dc tariff $dc off the public fast-charging band", dc in 0.8..2.6)
        assertTrue("public DC must cost more than home charging", dc > home)
    }

    /** SettingsRepository must not keep its own copy of any of these. */
    @Test fun `settings defaults read from the region object`() {
        assertEquals(Region.CURRENCY, SettingsRepository.DEFAULT_CURRENCY)
        assertEquals(Region.HOME_TARIFF, SettingsRepository.DEFAULT_HOME_TARIFF)
        assertEquals(Region.DC_TARIFF, SettingsRepository.DEFAULT_DC_TARIFF)
        assertEquals(Region.MAP_TILE_SOURCE, SettingsRepository.DEFAULT_MAP_TILE_SOURCE)
        assertEquals(Region.PROJECTION_TARGET_PACKAGE, com.bydmate.app.cluster.NAVI_PACKAGE)
        assertEquals(Region.WIDGET_LEFT_TAP_PACKAGE, WidgetPreferences.DEFAULT_LEFT_TAP_APP_PKG)
    }

    /** Every region target is a map app this fork knows about, and none of them is a Yandex package. */
    @Test fun `region packages are amap, never a leftover yandex default`() {
        assertTrue(NavPackages.AMAP_UI.contains(Region.PROJECTION_TARGET_PACKAGE))
        assertTrue(NavPackages.AMAP_UI.contains(Region.WIDGET_LEFT_TAP_PACKAGE))
        val yandex = NavPackages.YANDEX_NAVI + NavPackages.YANDEX_MAPS
        assertFalse("projection target regressed to Yandex", Region.PROJECTION_TARGET_PACKAGE in yandex)
        assertFalse("widget target regressed to Yandex", Region.WIDGET_LEFT_TAP_PACKAGE in yandex)
    }

    /** A stored choice still wins over the region default; the region only fills the unset case. */
    @Test fun `an explicit yandex choice survives the region default`() {
        assertEquals(RouteNavigatorUris.YANDEX, RouteNavigatorUris.normalize(RouteNavigatorUris.YANDEX))
        assertEquals(RouteNavigatorUris.AMAP, RouteNavigatorUris.normalize(Region.ROUTE_NAVIGATOR))
    }
}
