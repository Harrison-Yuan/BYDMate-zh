package com.bydmate.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.R
import com.bydmate.app.data.local.entity.TripEntity
import com.bydmate.app.domain.BatteryThresholds
import com.bydmate.app.ui.theme.BydColors
import com.bydmate.app.ui.theme.BydTheme
import com.bydmate.app.ui.theme.DarkBydColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

// -- Helper functions --

fun socColor(soc: Int, colors: BydColors = DarkBydColors): Color = when {
    soc < BatteryThresholds.SOC_CRIT -> colors.socRed
    soc < BatteryThresholds.SOC_WARN -> colors.socYellow
    else -> colors.socGreen
}

data class ConsumptionThresholds(val good: Double, val bad: Double) {
    companion object {
        val Default = ConsumptionThresholds(good = 20.0, bad = 30.0)
    }
}

// Provided by MainActivity / WidgetController from SettingsRepository so user-edited
// thresholds in Settings actually recolor every screen and the floating widget.
val LocalConsumptionThresholds = compositionLocalOf { ConsumptionThresholds.Default }

// Pure helper — testable without Compose runtime.
fun consumptionColor(
    kwhPer100km: Double,
    good: Double,
    bad: Double,
    colors: BydColors = DarkBydColors,
): Color = when {
    kwhPer100km < good -> colors.consumptionGood
    kwhPer100km <= bad -> colors.consumptionMid
    else -> colors.consumptionBad
}

// Composable overload — reads thresholds and theme colors from CompositionLocals so existing
// `consumptionColor(value)` callsites pick up user-configured thresholds and active theme.
@Composable
@ReadOnlyComposable
fun consumptionColor(kwhPer100km: Double): Color {
    val t = LocalConsumptionThresholds.current
    return consumptionColor(kwhPer100km, t.good, t.bad, BydTheme.colors)
}

fun formatTime(ts: Long): String {
    val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
    return sdf.format(Date(ts))
}

/** [datePattern] is the per-locale short date (see `trip_row_date_pattern`), e.g. `dd.MM`. */
fun formatDateTime(ts: Long, datePattern: String = "dd.MM"): String {
    val sdf = SimpleDateFormat("$datePattern  HH:mm", Locale.getDefault())
    return sdf.format(Date(ts))
}

fun formatDuration(context: android.content.Context, startTs: Long, endTs: Long): String {
    val durationMs = endTs - startTs
    val hours = TimeUnit.MILLISECONDS.toHours(durationMs)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(durationMs) % 60
    return if (hours > 0) context.getString(R.string.common_duration_hours_minutes, hours.toInt(), minutes.toInt())
    else context.getString(R.string.common_duration_minutes, minutes.toInt())
}

// Language-neutral h:mm form (1:32, 0:05) for cells too narrow for formatDuration's words.
fun formatDurationCompact(startTs: Long, endTs: Long): String {
    val totalMin = ((endTs - startTs) / 60_000L).coerceAtLeast(0L)
    return "%d:%02d".format(totalMin / 60, totalMin % 60)
}

// Unified Switch style across the app, contrast-safe in both Dark and Light themes.
@Composable
fun bydSwitchColors(): SwitchColors {
    val colors = BydTheme.colors
    return SwitchDefaults.colors(
        checkedThumbColor = colors.onAccent,
        checkedTrackColor = colors.accentGreen,
        checkedBorderColor = Color.Transparent,
        uncheckedThumbColor = colors.cardSurface,
        uncheckedTrackColor = colors.cardBorder,
        uncheckedBorderColor = colors.textMuted,
    )
}

// ============================================================================
// SocGauge - Premium circular arc gauge with gradient and glow
// ============================================================================

private val SocGaugeStroke = 14.dp
private val SocGaugeIconSize = 18.dp
private val SocGaugeNumberSize = 32.sp
private val SocGaugeLabelSize = 12.sp
private const val SOC_GAUGE_LABEL = "SOC %"

@Composable
fun SocGauge(
    soc: Int,
    modifier: Modifier = Modifier,
    isCharging: Boolean = false,
) {
    val colors = BydTheme.colors
    val clampedSoc = soc.coerceIn(0, 100)
    val color = socColor(clampedSoc, colors)
    val startAngle = 150f
    val totalSweep = 240f
    val animatedSoc by animateFloatAsState(
        targetValue = clampedSoc / 100f,
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "socSweep"
    )
    val socSweep = totalSweep * animatedSoc
    val strokeWidth = SocGaugeStroke

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(120.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = Stroke(
                width = strokeWidth.toPx(),
                cap = StrokeCap.Round
            )
            val padding = strokeWidth.toPx() / 2f
            val arcSize = Size(
                width = size.width - strokeWidth.toPx(),
                height = size.height - strokeWidth.toPx()
            )
            val topLeft = Offset(padding, padding)

            // Subtle glow behind arc
            if (clampedSoc > 0) {
                val glowStroke = Stroke(width = strokeWidth.toPx() * 2.5f, cap = StrokeCap.Round)
                drawArc(
                    color = color.copy(alpha = if (colors.isLight) 0.14f else 0.1f),
                    startAngle = startAngle,
                    sweepAngle = socSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = glowStroke
                )
            }

            // Background track arc
            drawArc(
                color = colors.barTrack,
                startAngle = startAngle,
                sweepAngle = totalSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke
            )

            // Foreground SOC arc
            if (clampedSoc > 0) {
                drawArc(
                    color = color,
                    startAngle = startAngle,
                    sweepAngle = socSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (isCharging) {
                Icon(
                    imageVector = Icons.Outlined.Bolt,
                    contentDescription = stringResource(R.string.battery_health_charging_cd),
                    tint = colors.accentGreen,
                    modifier = Modifier.size(SocGaugeIconSize)
                )
            }
            Text(
                text = "$clampedSoc",
                color = colors.textPrimary,
                fontSize = SocGaugeNumberSize,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                style = TextStyle(fontFeatureSettings = "tnum"),
                textAlign = TextAlign.Center
            )
            Text(
                text = SOC_GAUGE_LABEL,
                color = colors.textMuted,
                fontSize = SocGaugeLabelSize,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** One row of SocGauge's centred content, px: layout height, ink top and bottom within it, width. */
internal data class GaugeContentRow(val height: Float, val inkTop: Float, val inkBottom: Float, val width: Float)

/**
 * Smallest square SocGauge can take before any row of its centred content reaches the arc's
 * inner edge, which lies [strokePx] inside half the square. Pure geometry, px in and out.
 */
internal fun socGaugeMinSizePx(rows: List<GaugeContentRow>, strokePx: Float): Float {
    var top = -rows.sumOf { it.height.toDouble() }.toFloat() / 2f
    var radius = 0f
    for (row in rows) {
        val reach = maxOf(kotlin.math.abs(top + row.inkTop), kotlin.math.abs(top + row.inkBottom))
        radius = maxOf(radius, kotlin.math.hypot(row.width / 2f, reach))
        top += row.height
    }
    return 2f * (radius + strokePx)
}

/**
 * Smallest SocGauge size that keeps «100», «SOC %» and, while charging, the bolt clear of the
 * arc at the current text scale (app setting times system font scale). Glyphs of the 32 sp
 * number are taller than the theme line height, so the ink comes from the platform paint.
 */
@Composable
fun rememberSocGaugeMinSize(isCharging: Boolean): Dp {
    val measurer = rememberTextMeasurer()
    val baseStyle = LocalTextStyle.current
    val density = LocalDensity.current
    return remember(measurer, baseStyle, density, isCharging) {
        with(density) {
            val rows = buildList {
                if (isCharging) {
                    val icon = SocGaugeIconSize.toPx()
                    add(GaugeContentRow(icon, 0f, icon, icon))
                }
                add(gaugeTextRow(measurer, "100",
                    baseStyle.merge(TextStyle(fontSize = SocGaugeNumberSize, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)),
                    android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD),
                    SocGaugeNumberSize.toPx()))
                add(gaugeTextRow(measurer, SOC_GAUGE_LABEL,
                    baseStyle.merge(TextStyle(fontSize = SocGaugeLabelSize, fontWeight = FontWeight.Medium)),
                    android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, FontWeight.Medium.weight, false),
                    SocGaugeLabelSize.toPx()))
            }
            // A lower bound: round up, or the arc could still touch the ink by a fraction of a px.
            kotlin.math.ceil(socGaugeMinSizePx(rows, SocGaugeStroke.toPx())).toDp()
        }
    }
}

// Row height and width as Compose lays the text out; ink bounds from the paint, on that baseline.
private fun gaugeTextRow(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    typeface: android.graphics.Typeface,
    textSizePx: Float,
): GaugeContentRow {
    val layout = measurer.measure(text, style, softWrap = false, maxLines = 1)
    val ink = android.graphics.Rect()
    android.graphics.Paint().apply {
        this.typeface = typeface
        textSize = textSizePx
    }.getTextBounds(text, 0, text.length, ink)
    return GaugeContentRow(
        height = layout.size.height.toFloat(),
        inkTop = layout.firstBaseline + ink.top,
        inkBottom = layout.firstBaseline + ink.bottom,
        width = layout.size.width.toFloat(),
    )
}

// ============================================================================
// TripCard
// ============================================================================

// Removed with the Trips and Dashboard screens. A trip row existed to be read off a table; the same
// numbers now reach the driver spoken, from the agent's query_trips / get_stats_summary tools.

