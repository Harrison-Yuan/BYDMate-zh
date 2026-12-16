package com.bydmate.app.media

import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo

/**
 * The Navigator's «Поехали» button — the one the driver presses to turn a built route into
 * active guidance — read and pressed through the a11y tree the HUD already walks.
 *
 * Matched by TEXT, never by the coordinates uiautomator reports: they move with the window
 * (split panes, cluster projection). The text node itself is not clickable on the 2026 build,
 * so the click goes to the nearest clickable ancestor.
 */
object NaviGoButton {

    /** Is the route-preview screen with «Поехали» on it right now? */
    fun visible(root: AccessibilityNodeInfo?): Boolean = root != null && node(root) != null

    /** Presses it; false when the button is not there or the framework refused the click. */
    fun click(root: AccessibilityNodeInfo?): Boolean {
        val target = root?.let { node(it) }
        if (target == null) {
            Log.i(TAG, "go button: not on screen")
            return false
        }
        var candidate: AccessibilityNodeInfo? = target
        var hops = 0
        while (candidate != null && !candidate.isClickable && hops < PARENT_HOPS) {
            candidate = runCatching { candidate?.parent }.getOrNull()
            hops++
        }
        val clickable = candidate ?: target
        val clicked = runCatching {
            clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }.getOrDefault(false)
        Log.i(TAG, "go button: click=$clicked hops=$hops clickable=${clickable.isClickable}")
        return clicked
    }

    /** The start-guidance text node, compared without case or spaces against every known label. */
    private fun node(root: AccessibilityNodeInfo): AccessibilityNodeInfo? =
        GO_TEXTS.firstNotNullOfOrNull { wanted ->
            runCatching { root.findAccessibilityNodeInfosByText(wanted) }.getOrNull()
                ?.firstOrNull { candidate ->
                    candidate.text?.toString()?.replace(" ", "")
                        ?.equals(wanted.replace(" ", ""), ignoreCase = true) == true
                }
        }

    private const val TAG = "NaviGoButton"

    /**
     * Labels of the start-guidance button on the route preview screen. Russian first: it is the
     * screen every released build was written against. The rest are additive candidates, so an
     * unknown label costs one failed lookup and never changes how «Поехали» is found.
     */
    private val GO_TEXTS = listOf("Поехали", "出发", "开始导航")

    /** How far up from the text node to look for the clickable button around it. */
    private const val PARENT_HOPS = 6
}
