package com.dika.app.data.automation

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dika.app.data.local.dao.RuleDao
import com.dika.app.data.local.database.AppDatabase
import com.dika.app.data.local.entity.ActionDef
import com.dika.app.data.local.entity.RuleEntity
import com.dika.app.data.local.entity.TriggerDef
import com.dika.app.data.repository.SettingsRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Telegram support is gone, so a saved rule holding the «Отчёт в Telegram» action failed that step
 * on every fire. The one-shot migration drops the action, removes the rules it left empty, once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class TelegramRuleMigrationTest {

    private lateinit var db: AppDatabase
    private lateinit var ruleDao: RuleDao
    private val settings: SettingsRepository = mockk()

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        ruleDao = db.ruleDao()
        coEvery { settings.isTelegramRuleMigrationDone() } returns false
        coEvery { settings.setTelegramRuleMigrationDone() } returns Unit
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun action(kind: String, command: String = "") = ActionDef(
        command = command, displayName = kind, kind = kind, payload = if (kind == "notification") """{"title":"t"}""" else null,
    )

    private suspend fun insert(vararg actions: ActionDef, enabled: Boolean = true): Long = ruleDao.insert(
        RuleEntity(
            name = "rule",
            enabled = enabled,
            triggers = TriggerDef.listToJson(listOf(TriggerDef("SOC", "", "<", "20", "SOC"))),
            actions = ActionDef.listToJson(actions.toList()),
        ),
    )

    private suspend fun actionsOf(id: Long): List<ActionDef>? =
        ruleDao.getById(id)?.let { ActionDef.listFromJson(it.actions) }

    private fun migration() = TelegramRuleMigration(ruleDao, settings, db)

    @Test fun `drops the report action and keeps the rule's other actions`() = runTest {
        val id = insert(action("notification"), action(TelegramRuleMigration.ACTION_KIND), action("param", "天窗打开0"))

        assertEquals(1, migration().runOnce())

        assertEquals(listOf("notification", "param"), actionsOf(id)?.map { it.kind })
    }

    @Test fun `removes a rule the report was the only action of`() = runTest {
        val id = insert(action(TelegramRuleMigration.ACTION_KIND), enabled = false)

        assertEquals(1, migration().runOnce())

        assertNull(actionsOf(id))
    }

    @Test fun `leaves rules without the report action as they are`() = runTest {
        val plain = insert(action("notification"), action("param", "天窗打开0"))
        val empty = insert()

        assertEquals(0, migration().runOnce())

        assertEquals(2, actionsOf(plain)?.size)
        assertEquals(emptyList<ActionDef>(), actionsOf(empty))
    }

    @Test fun `an unparseable actions string is not rewritten`() = runTest {
        val id = ruleDao.insert(
            RuleEntity(
                name = "rule",
                triggers = TriggerDef.listToJson(listOf(TriggerDef("SOC", "", "<", "20", "SOC"))),
                actions = "{not json",
            ),
        )

        assertEquals(0, migration().runOnce())

        assertEquals("{not json", ruleDao.getById(id)!!.actions)
    }

    @Test fun `runs once`() = runTest {
        coEvery { settings.isTelegramRuleMigrationDone() } returns true
        val id = insert(action(TelegramRuleMigration.ACTION_KIND))

        assertEquals(0, migration().runOnce())

        assertEquals(1, actionsOf(id)?.size)
    }
}
