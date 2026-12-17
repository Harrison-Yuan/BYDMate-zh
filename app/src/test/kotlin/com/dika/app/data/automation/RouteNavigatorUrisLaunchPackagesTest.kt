package com.dika.app.data.automation

import com.dika.app.navdata.NavPackages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * «Открой навигатор» launches the AMap family and nothing else. A retired stored choice —
 * "yandex", "dgis", "waze" — must not leak a tail into this list: a package no Chinese unit has
 * installed only adds a launch that cannot resolve (#416).
 */
class RouteNavigatorUrisLaunchPackagesTest {

    private val foreign = listOf(
        "ru.yandex.yandexnavi", "ru.yandex.yandexnavi.inhouse", "ru.yandex.yandexnavi.rustore",
        "ru.yandex.yandexmaps", "ru.yandex.yandexmaps.beta", "ru.yandex.yandexmaps.inhouse",
        "ru.yandex.yandexmaps.rustore", "ru.dublgis.dgismobile", "com.waze",
    )

    @Test fun `the list is exactly every amap ui package`() {
        assertEquals(NavPackages.AMAP_UI.toList(), RouteNavigatorUris.launchPackages())
    }

    @Test fun `no foreign navigator or maps package is ever offered`() {
        foreign.forEach { assertFalse("the launch list grew $it", it in RouteNavigatorUris.launchPackages()) }
    }

    /** BYD's own map comes first: it is the one the driver sees on screen. */
    @Test fun `byds build leads the list`() {
        assertEquals(NavPackages.BYD_AUTOMAP_PACKAGE, RouteNavigatorUris.launchPackages().first())
    }
}
