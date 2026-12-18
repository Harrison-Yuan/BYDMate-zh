package com.dika.app.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.dika.app.data.local.LocalePreferences

val LocalBydColors = compositionLocalOf { DarkBydColors }

object BydTheme {
    val colors: BydColors
        @Composable
        @ReadOnlyComposable
        get() = LocalBydColors.current
}

/**
 * 官网风格的页面背景：近黑竖向渐变 + 顶部靛蓝/左侧青蓝柔光。
 * 白昼主题用更轻的靛蓝柔光，保持浅灰底的通透感。
 */
@Composable
fun Modifier.bydScreenBackground(): Modifier {
    val colors = LocalBydColors.current
    val topGlow = if (colors.isLight) {
        colors.brand.copy(alpha = 0.10f)
    } else {
        colors.brandGradientStart.copy(alpha = 0.30f)
    }
    val sideGlow = colors.brandGradientMid.copy(alpha = if (colors.isLight) 0.06f else 0.14f)
    return drawBehind {
        drawRect(Brush.verticalGradient(listOf(colors.navyDark, colors.navyDeep)))
        drawRect(
            Brush.radialGradient(
                colors = listOf(topGlow, Color.Transparent),
                center = Offset(size.width * 0.78f, 0f),
                radius = maxOf(size.width, size.height) * 0.78f,
            )
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(sideGlow, Color.Transparent),
                center = Offset(size.width * 0.05f, size.height * 0.28f),
                radius = size.width * 0.85f,
            )
        )
    }
}

private fun BydColors.toDarkColorScheme(): ColorScheme = darkColorScheme(
    background = navyDark,
    surface = cardSurface,
    surfaceVariant = cardSurfaceElevated,
    primary = brand,
    secondary = accentBlue,
    tertiary = brand,
    error = socRed,
    onBackground = textPrimary,
    onSurface = textPrimary,
    onSurfaceVariant = textSecondary,
    onPrimary = onBrand,
    onSecondary = onBrand,
    onTertiary = onBrand,
    onError = onDanger,
    outline = cardBorder,
    outlineVariant = divider,
    surfaceTint = Color.Transparent,
)

private fun BydColors.toLightColorScheme(): ColorScheme = lightColorScheme(
    background = navyDark,
    surface = cardSurface,
    surfaceVariant = cardSurfaceElevated,
    primary = brand,
    secondary = accentBlue,
    tertiary = brand,
    error = socRed,
    onBackground = textPrimary,
    onSurface = textPrimary,
    onSurfaceVariant = textSecondary,
    onPrimary = onBrand,
    onSecondary = onBrand,
    onTertiary = onBrand,
    onError = onDanger,
    outline = cardBorder,
    outlineVariant = divider,
    surfaceTint = Color.Transparent,
)

private val DarkColorScheme = DarkBydColors.toDarkColorScheme()
private val LightColorScheme = LightBydColors.toLightColorScheme()

/** 官网设计标准的圆角尺度：卡片 20/28dp 级别，匹配 landing page 的 Apple-like 大圆角。 */
private val DiKaShapes = androidx.compose.material3.Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
)

/** Multiplies only the sp scale; dp sizes stay put. Returns [base] itself for 1f. */
internal fun scaledDensity(base: Density, fontScale: Float): Density =
    if (fontScale == 1f) base else Density(base.density, base.fontScale * fontScale)

/** In-app text size multiplier, so nested windows (dialogs, popups) can re-apply it. */
val LocalAppFontScale = compositionLocalOf { 1f }

/**
 * Applies the in-app text size setting on top of the system font scale.
 * Always the same group (no branch on 1f): switching the setting must not remount the subtree.
 */
@Composable
fun WithAppFontScale(fontScale: Float, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalDensity provides scaledDensity(LocalDensity.current, fontScale),
        content = content
    )
}

/**
 * Dialog and popup windows re-provide LocalDensity from their own window, dropping the
 * theme-level override; wrap their content in this to re-apply the setting.
 */
@Composable
fun ScaledDialogContent(content: @Composable () -> Unit) =
    WithAppFontScale(LocalAppFontScale.current, content)

@Composable
fun DiKaTheme(
    darkTheme: Boolean = true,
    fontScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    val bydColors = if (darkTheme) DarkBydColors else LightBydColors
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    CompositionLocalProvider(
        LocalBydColors provides bydColors,
        LocalAppFontScale provides fontScale,
    ) {
        WithAppFontScale(fontScale) {
            MaterialTheme(
                colorScheme = colorScheme,
                typography = DiKaTypography,
                shapes = DiKaShapes,
                content = content,
            )
        }
    }
}

/**
 * Theme wrapper for standalone system ComposeView overlays (floating widget, voice pill/dialog,
 * notification banner, split pill/picker, automation confirm overlay). Observes live theme changes
 * from [ThemeModeController.isDark] and optionally tracks the in-app font scale preference.
 */
@Composable
fun DiKaOverlayTheme(
    context: Context,
    applyFontScale: Boolean = true,
    content: @Composable () -> Unit,
) {
    val isDark by ThemeModeController.isDark.collectAsState()
    val effectiveScale = if (applyFontScale) {
        val appCtx = context.applicationContext ?: context
        val prefs = remember(appCtx) {
            appCtx.getSharedPreferences(LocalePreferences.FILE, Context.MODE_PRIVATE)
        }
        var fontScale by remember(prefs) { mutableFloatStateOf(LocalePreferences.readFontScale(prefs)) }
        DisposableEffect(prefs) {
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
                if (key == LocalePreferences.KEY_FONT_SCALE || key == null) {
                    fontScale = LocalePreferences.readFontScale(p)
                }
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }
        fontScale
    } else {
        1f
    }

    DiKaTheme(darkTheme = isDark, fontScale = effectiveScale, content = content)
}
