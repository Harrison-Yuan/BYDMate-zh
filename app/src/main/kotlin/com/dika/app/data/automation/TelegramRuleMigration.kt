package com.dika.app.data.automation

import android.util.Log
import androidx.room.withTransaction
import com.dika.app.data.local.dao.RuleDao
import com.dika.app.data.local.database.AppDatabase
import com.dika.app.data.local.entity.ActionDef
import com.dika.app.data.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One-shot cleanup of saved rules that still carry the removed «Отчёт в Telegram» action.
 *
 * Telegram support is gone, so the action cannot run: a rule holding it failed that step on every
 * fire. It is dropped from every rule, and a rule left without any action is removed — the editor
 * cannot save an action-less rule, and a switched-off empty one would only confuse. Same shape as
 * [PowerStateRuleMigration], with its own done-flag; the flag belongs to the settings part of a
 * backup, so an archive saved before it existed is cleaned again after a restore.
 */
@Singleton
class TelegramRuleMigration @Inject constructor(
    private val ruleDao: RuleDao,
    private val settings: SettingsRepository,
    private val db: AppDatabase,
) {

    /** Returns the number of rules rewritten or removed (0 when already migrated or nothing matched). */
    @Suppress("TooGenericExceptionCaught") // any failure leaves the flag unset for a retry
    suspend fun runOnce(): Int {
        if (settings.isTelegramRuleMigrationDone()) return 0
        return try {
            var trimmed = 0
            var emptied = 0
            db.withTransaction {
                for (rule in ruleDao.getAllList()) {
                    val actions = ActionDef.listFromJson(rule.actions)
                    // An unparseable list comes back empty: writing it back would destroy it.
                    if (actions.none { it.kind == ACTION_KIND }) continue
                    val kept = actions.filterNot { it.kind == ACTION_KIND }
                    if (kept.isEmpty()) {
                        ruleDao.delete(rule)
                        emptied++
                    } else {
                        ruleDao.update(rule.copy(actions = ActionDef.listToJson(kept)))
                        trimmed++
                    }
                }
            }
            settings.setTelegramRuleMigrationDone()
            Log.i(TAG, "Telegram rule migration: $trimmed rule(s) trimmed, $emptied removed")
            trimmed + emptied
        } catch (e: Exception) {
            // Flag stays unset: the next start retries.
            Log.w(TAG, "Telegram rule migration failed: ${e.message}")
            0
        }
    }

    companion object {
        private const val TAG = "TelegramRuleMigration"

        /** The action kind this build no longer has: it never dispatches, only fails. */
        const val ACTION_KIND = "telegram_report"
    }
}
