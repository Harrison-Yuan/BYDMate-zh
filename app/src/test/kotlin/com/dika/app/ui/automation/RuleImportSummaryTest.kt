package com.dika.app.ui.automation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.dika.app.R
import com.dika.app.data.automation.ActionDispatcher
import com.dika.app.data.automation.OneShotTrigger
import com.dika.app.data.automation.testDispatcher
import com.dika.app.data.automation.SharedRule
import com.dika.app.data.local.LocalePreferences
import com.dika.app.data.local.entity.ActionDef
import com.dika.app.data.local.entity.TriggerDef
import com.dika.app.util.appLocalizedContext
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId

/** What the import preview says an action does, checked against the real dispatcher. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class RuleImportSummaryTest {

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Before fun setUp() { LocalePreferences(ctx).setLanguage("ru") }

    @Test fun `import preview shows the trigger logic and what navigate, music and split really run`() {
        val lc = ctx.appLocalizedContext()
        val rule = SharedRuleFixture.withActions(
            ActionDef("", "Дача", "navigate", """{"lat":54.1,"lon":27.2,"name":"Дача","shortcut":"home","go":true}"""),
            ActionDef("", "Музыка", "yandex_music", """{"mode":"search","query":"Queen","minimize":true}"""),
            ActionDef("", "Сплит", "split_screen", """{"narrow":"a.b","wide":"c.d","side":"right"}"""),
            ActionDef("", "Поиск", "navigate", """{"query":"АЗС","show":true,"go":true,"app":"maps"}"""),
        )
        val autoGo = realDispatcher()::autoGoWillRun
        val preview = RuleImportSummary.preview(rule.copy(triggerLogic = "OR"), ctx, autoGo)
        assertEquals(lc.getString(R.string.automation_import_logic_any), preview.logic)
        assertEquals(lc.getString(R.string.automation_import_logic_all), RuleImportSummary.preview(rule, ctx, autoGo).logic)

        val home = preview.actions[0]
        val music = preview.actions[1]
        val split = preview.actions[2]
        val search = preview.actions[3]
        assertTrue(home, home.contains(lc.getString(R.string.automation_import_nav_home)))
        // AMap's start button lives in a window this build cannot read yet, so no step promises
        // «Поехали»: the dispatcher builds the route and the driver taps the button.
        assertFalse(home, home.contains(lc.getString(R.string.automation_import_nav_go)))
        assertFalse(home, home.contains("54.1"))
        assertTrue(music, music.contains("search «Queen»"))
        assertTrue(music, music.contains(lc.getString(R.string.automation_import_minimize)))
        assertTrue(split, split.contains(lc.getString(R.string.split_action_side_right)))
        assertTrue(search, search.contains(lc.getString(R.string.automation_import_nav_search, "АЗС")))
        // "show" and "app" in an imported payload select nothing: a query opens the search, and an
        // `app` left over from an older rule is ignored.
        assertFalse(search, search.contains(lc.getString(R.string.automation_import_nav_go)))
        assertFalse(search, search.contains(lc.getString(R.string.automation_import_nav_show)))
    }

    @Test fun `import preview names the app a close step closes`() {
        val rule = SharedRuleFixture.withActions(
            ActionDef("", "x", "app_close", """{"packageName":"com.example.radio","appLabel":"Радио"}"""),
        )
        val preview = RuleImportSummary.preview(rule, ctx, realDispatcher()::autoGoWillRun)
        assertEquals("Закрыть приложение: com.example.radio", preview.actions[0])
    }

    @Test fun `import preview names the media key`() {
        val rule = SharedRuleFixture.withActions(
            ActionDef("", "x", "media_key", "play"),
            ActionDef("", "x", "media_key", "pause"),
        )
        val preview = RuleImportSummary.preview(rule, ctx, realDispatcher()::autoGoWillRun)
        assertEquals(listOf("Медиа: играть", "Медиа: пауза"), preview.actions)
    }

    @Test fun `import preview names the screen step`() {
        val rule = SharedRuleFixture.withActions(
            ActionDef("screen", "x", "screen", "0"),
            ActionDef("screen", "x", "screen", "1"),
        )
        val preview = RuleImportSummary.preview(rule, ctx, realDispatcher()::autoGoWillRun)
        assertEquals(listOf("Центральный экран: выключить", "Центральный экран: включить"), preview.actions)
    }

    /** The preview promises «Поехали» exactly where the dispatcher says it will press it, and nowhere
     *  else: today [com.dika.app.data.automation.ActionDispatcher.autoGoWillRun] answers false for
     *  every payload, because AMap's start button lives in a window this build cannot read yet. */
    @Test fun `import preview promises «Поехали» only where the dispatcher presses it`() {
        val lc = ctx.appLocalizedContext()
        val go = lc.getString(R.string.automation_import_nav_go)
        val show = lc.getString(R.string.automation_import_nav_show)
        val rule = SharedRuleFixture.withActions(
            ActionDef("", "Дача", "navigate", """{"lat":54.1,"lon":27.2,"name":"Дача","go":true}"""),
            ActionDef("", "Дача", "navigate", """{"lat":54.1,"lon":27.2,"name":"Дача","go":true,"show":true}"""),
        )
        // A stand-in for the dispatcher's answer: only the first payload would press the button.
        val autoGo: (org.json.JSONObject) -> Boolean = { !it.optBoolean("show", false) }
        val preview = RuleImportSummary.preview(rule, ctx, autoGo)
        assertTrue(preview.actions[0], preview.actions[0].contains(go))
        // A point shown is not a route started: no «Поехали» promise, and the show flag is there.
        assertFalse(preview.actions[1], preview.actions[1].contains(go))
        assertTrue(preview.actions[1], preview.actions[1].contains(show))
    }

    @Test fun `import preview shows a delay as a readable duration`() {
        val rule = SharedRuleFixture.withActions(
            ActionDef("", "x", "delay", "300000"),
            ActionDef("", "x", "delay", "5000"),
        )
        val preview = RuleImportSummary.preview(rule, ctx, realDispatcher()::autoGoWillRun)
        assertEquals(listOf("Пауза: 5 мин", "Пауза: 5 с"), preview.actions)
    }

    // A shared one-shot rule was shown as the raw «OnceAt == 2026-11-11T08:00».
    @Test fun `import preview words a one-shot trigger the way the rule card does`() {
        val lc = ctx.appLocalizedContext()
        val zone = ZoneId.of("Europe/Minsk")
        val now = LocalDateTime.of(2026, 11, 10, 12, 0).atZone(zone).toInstant().toEpochMilli()
        val trigger = oneShot("2026-11-11T08:00")

        val line = RuleImportSummary.trigger(trigger, ctx, now, zone)

        val at = OneShotTrigger.momentMs("2026-11-11T08:00", zone)!!
        assertEquals(lc.getString(R.string.auto_ui_phrase_once, whenText(at, lc, now, zone)), line)
        assertEquals(conditionText(trigger, lc, now, zone), line)
        assertFalse(line, line.contains("2026-11-11T08:00"))
    }

    // The label in the file is never shown (a file can call anything anything): an unreadable
    // moment appears as it is written.
    @Test fun `import preview shows an unreadable one-shot moment as written`() {
        val line = RuleImportSummary.trigger(oneShot("2026-02-30 8:30"), ctx, 0L, ZoneId.of("Europe/Minsk"))
        assertEquals("2026-02-30 8:30", line)
    }

    private fun oneShot(moment: String) =
        TriggerDef(OneShotTrigger.PARAM, "单次", "==", moment, "label from the file", kind = OneShotTrigger.KIND)

    private fun realDispatcher() = testDispatcher(context = ctx, appStrings = com.dika.app.util.AppStrings(ctx))

    private object SharedRuleFixture {
        fun withActions(vararg actions: ActionDef) = SharedRule(
            name = "Navi", triggerLogic = "AND",
            triggers = listOf(TriggerDef("Speed", "车速", ">", "7", "Скорость")),
            actions = actions.toList(), cooldownSeconds = 60, requirePark = false,
            confirmBeforeExecute = false, fireOncePerTrip = false, playSound = false,
        )
    }
}
