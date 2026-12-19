package com.dika.app

import com.dika.app.data.local.resolveUiLanguage
import com.dika.app.data.repository.SettingsRepository
import com.dika.app.navdata.NavPackages
import com.dika.app.ui.widget.WidgetPreferences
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
        assertEquals("com.byd.automap", Region.PROJECTION_TARGET_PACKAGE)
        assertEquals("zh", resolveUiLanguage(null))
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
        assertEquals(Region.PROJECTION_TARGET_PACKAGE, com.dika.app.cluster.NAVI_PACKAGE)
        assertEquals(Region.WIDGET_LEFT_TAP_PACKAGE, WidgetPreferences.DEFAULT_LEFT_TAP_APP_PKG)
    }

    /** Every region target is a map app this fork knows about, and none of them is a leftover
     *  foreign navigator or maps package the upstream build defaulted to. */
    @Test fun `region packages are amap, never a leftover foreign default`() {
        assertTrue(NavPackages.AMAP_UI.contains(Region.PROJECTION_TARGET_PACKAGE))
        assertTrue(NavPackages.AMAP_UI.contains(Region.WIDGET_LEFT_TAP_PACKAGE))
        val foreign = listOf("ru.yandex.yandexnavi", "ru.yandex.yandexmaps", "ru.dublgis.dgismobile", "com.waze")
        assertFalse("projection target regressed to a foreign map", Region.PROJECTION_TARGET_PACKAGE in foreign)
        assertFalse("widget target regressed to a foreign map", Region.WIDGET_LEFT_TAP_PACKAGE in foreign)
    }
}
