package com.bydmate.app.ui.navigation

/**
 * DiLink is a landscape head unit: past this width the tabs become a left rail, because a bottom bar
 * eats vertical space the readiness panel and the round card need more.
 */
const val VERTICAL_RAIL_MIN_WIDTH_DP = 720

fun useVerticalNavRail(screenWidthDp: Int): Boolean =
    screenWidthDp >= VERTICAL_RAIL_MIN_WIDTH_DP
