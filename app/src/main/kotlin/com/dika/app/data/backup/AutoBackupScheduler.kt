package com.dika.app.data.backup

import android.content.Context
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.dika.app.data.repository.SettingsRepository
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decides at ignition whether an automatic backup is due and hands it to [AutoBackupWorker].
 *
 * There is deliberately no periodic WorkManager job: the head unit sleeps most of the day, so a
 * periodic job would drift and fire at random wake-ups. "Daily" means "at the first ignition after
 * 24 h have passed since the last successful export"; weekly and monthly work the same way.
 */
@Singleton
class AutoBackupScheduler @Inject constructor(
    private val settingsRepository: SettingsRepository,
) {
    companion object {
        private const val TAG = "AutoBackup"
        const val WORK_NAME = "auto_backup"
        /** Lets the head unit finish its own start-up (sync, modem) before the zip is built. */
        private const val START_DELAY_MIN = 2L
    }

    /** Called from TrackingService.onCreate; enqueues the worker only when a backup is due. */
    suspend fun enqueueIfDue(context: Context) {
        val period = settingsRepository.getAutoBackupPeriod()
        val lastTs = settingsRepository.getAutoBackupLastTs()
        val due = isAutoBackupDue(period, lastTs, System.currentTimeMillis())
        Log.i(TAG, "due period=${period.key} last=$lastTs → ${if (due) "run" else "skip"}")
        if (!due) return
        val request = OneTimeWorkRequestBuilder<AutoBackupWorker>()
            .setInitialDelay(START_DELAY_MIN, TimeUnit.MINUTES)
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request.build())
    }

    /** «Выкл»: drops a scheduled run that is still waiting. */
    fun cancelScheduled(context: Context) {
        Log.i(TAG, "scheduled run cancelled")
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}

/**
 * A backup is due when the period is on and the interval has elapsed.
 * A last run in the future (clock set back) counts as due, otherwise backups would stop until then.
 */
internal fun isAutoBackupDue(period: AutoBackupPeriod, lastTs: Long, now: Long): Boolean {
    if (period == AutoBackupPeriod.OFF) return false
    return lastTs > now || now - lastTs >= period.intervalMs
}
