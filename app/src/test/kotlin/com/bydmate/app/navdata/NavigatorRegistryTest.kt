package com.bydmate.app.navdata

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The AMap package moves with the DiLink model year, so "which map app do we launch" is answered at
 * runtime from what resolves a deep link. What is pinned here is the ORDER: BYD's own build first
 * (it is the navigator a Chinese owner sees), then AMap Auto, then any other map that answered —
 * name-sorted so the firmware's resolve order cannot shuffle it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class NavigatorRegistryTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    /**
     * Captured once when the class loads, before any test replaces the seam: JUnit builds a fresh
     * instance per test, so an instance field would capture whatever the previous test left behind.
     */
    private companion object {
        private val realResolver = NavigatorRegistry.resolveProbe
    }

    @After
    fun restoreResolver() {
        NavigatorRegistry.resolveProbe = realResolver
    }

    /** Answers only the probes it is given; the rest return nothing. */
    private fun answering(
        byd: List<String> = emptyList(),
        amap: List<String> = emptyList(),
        geo: List<String> = emptyList(),
    ) {
        NavigatorRegistry.resolveProbe = { _, probe ->
            when {
                probe.startsWith("bydautomap://") -> byd
                probe.startsWith("androidamap://") -> amap
                probe.startsWith("geo:") -> geo
                else -> emptyList()
            }
        }
    }

    /** The stock map on a Chinese DiLink unit declares bydautomap:// only (verified 2026-12-16). */
    @Test fun `the stock automap is found through its own scheme`() {
        answering(byd = listOf(NavPackages.BYD_AUTOMAP_PACKAGE))
        assertEquals(NavPackages.BYD_AUTOMAP_PACKAGE, NavigatorRegistry.preferredPackage(context))
    }

    @Test fun `automap outranks a standalone amap auto that also answered`() {
        answering(byd = listOf(NavPackages.BYD_AUTOMAP_PACKAGE), amap = listOf("com.autonavi.amapauto"))
        assertEquals(NavPackages.BYD_AUTOMAP_PACKAGE, NavigatorRegistry.preferredPackage(context))
    }

    @Test fun `byds own build wins over the standalone amap auto`() {
        answering(amap = listOf("com.autonavi.amapauto", "com.byd.launchermap"))
        assertEquals("com.byd.launchermap", NavigatorRegistry.preferredPackage(context))
    }

    @Test fun `an unlisted map app still works when it answers geo`() {
        answering(geo = listOf("com.example.weirdmap"))
        assertEquals("com.example.weirdmap", NavigatorRegistry.preferredPackage(context))
    }

    @Test fun `known names outrank an unknown one that also answered`() {
        answering(amap = listOf("com.autonavi.amapautolite"), geo = listOf("com.example.weirdmap"))
        assertEquals(
            listOf("com.autonavi.amapautolite", "com.example.weirdmap"),
            NavigatorRegistry.candidates(context),
        )
    }

    /** The lite and pad variants are lower priority than the full car build, whatever order the PM returns. */
    @Test fun `amap variants keep their declared priority`() {
        answering(amap = listOf("com.autonavi.amapauto.pad", "com.autonavi.amapautolite", "com.autonavi.amapauto"))
        assertEquals(
            listOf("com.autonavi.amapauto", "com.autonavi.amapautolite", "com.autonavi.amapauto.pad"),
            NavigatorRegistry.candidates(context),
        )
    }

    /** Unknown packages are sorted: two identical units must resolve to the same first candidate. */
    @Test fun `unknown candidates are name-sorted`() {
        answering(geo = listOf("com.zz.map", "com.aa.map"))
        assertEquals(listOf("com.aa.map", "com.zz.map"), NavigatorRegistry.candidates(context))
    }

    @Test fun `a unit with no map app at all has no candidate`() {
        answering(amap = emptyList(), geo = emptyList())
        assertEquals(emptyList<String>(), NavigatorRegistry.candidates(context))
        assertNull(NavigatorRegistry.preferredPackage(context))
    }
}
