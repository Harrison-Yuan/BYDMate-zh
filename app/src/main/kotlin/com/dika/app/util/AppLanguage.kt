package com.dika.app.util

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.dika.app.data.automation.AutomationEngine
import com.dika.app.data.local.LocalePreferences
import com.dika.app.service.TrackingService
import com.dika.app.ui.overlay.ListeningOverlay
import com.dika.app.ui.widget.WidgetController

/**
 * App UI languages as (code, native name); shared by the Settings picker and the cold-start default.
 *
 * Chinese and English only: this fork serves Chinese owners, and the four upstream translations
 * (ru default, pt, es, pl, be) were dropped rather than left as unselectable dead weight. Adding a
 * language means a resource folder, so it is deliberately the single place to change.
 */
val APP_LANGUAGES: List<Pair<String, String>> = listOf(
    "zh" to "简体中文",
    "en" to "English",
)

/**
 * Persists [lang] and applies it at runtime. MainActivity listens to [LocalePreferences]
 * and recomposes without Activity.recreate().
 */
fun applyAppLanguage(appContext: Context, localePreferences: LocalePreferences, lang: String) {
    localePreferences.setLanguage(lang)
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang))
    // Force overlay teardown so the next attach picks up the new locale.
    // applicationContext keeps a stale Configuration after setApplicationLocales,
    // which leaves the floating widget rendering against the old language.
    WidgetController.relocale(appContext)  // C-5: pass context from VM, not from widgetView
    // The voice orb dialog may be on screen: swap its captions in place.
    ListeningOverlay.relocale(appContext)
    // Channel names live in the system settings: re-register them under the new language.
    val strings = appContext.localizedContext(lang)
    TrackingService.NotificationChannels.create(appContext, strings)
    AutomationEngine.createConfirmChannel(appContext, strings)
}
