package com.bydmate.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationHandoffTest {

    @Test
    fun `VERTICAL_RAIL_MIN_WIDTH_DP is 720`() {
        assertEquals(720, VERTICAL_RAIL_MIN_WIDTH_DP)
    }

    @Test
    fun `useVerticalNavRail returns true at or above 720 dp`() {
        val wideWidths = listOf(720, 840, 1280, 1920)
        for (widthDp in wideWidths) {
            assertTrue("expected vertical rail at $widthDp dp", useVerticalNavRail(widthDp))
        }
    }

    @Test
    fun `useVerticalNavRail returns false below 720 dp`() {
        val narrowWidths = listOf(719, 600, 420, 0, -1)
        for (widthDp in narrowWidths) {
            assertFalse("expected bottom bar at $widthDp dp", useVerticalNavRail(widthDp))
        }
    }
}
