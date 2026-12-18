package com.dika.app.data.backup

import android.util.Log
import com.dika.app.data.repository.SettingsRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

enum class RunOutcome { SUCCESS, FAILURE }

/**
 * One automatic backup run (#237): export → rename to the `_auto_` name → rotate. Pure of
 * WorkManager so it can be unit-tested; [AutoBackupWorker] only maps the [RunOutcome].
 *
 * Auto files keep the `dika_backup_` prefix so the restore picker lists them; the `_auto_`
 * infix keeps rotation away from the user's manual exports.
 */
class AutoBackupRunner(
    private val backupManager: BackupManager,
    private val settingsRepository: SettingsRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    companion object {
        private const val TAG = "AutoBackup"
        const val KEEP_LOCAL = 5
        private const val BACKUP_PREFIX = "dika_backup_"
        const val AUTO_PREFIX = "dika_backup_auto_"
        private const val ZIP_SUFFIX = ".zip"

        // last_result keys; Settings translates them, the dump prints them as is.
        const val RESULT_LOCAL_ONLY = "local_only"
        const val RESULT_EXPORT_ERROR = "export_error"

        /** One run at a time across workers (scheduled + manual): rotation is shared. */
        private val runLock = Mutex()
    }

    /** A scheduled run: re-reads the period first and stops when it was switched off after enqueueing. */
    suspend fun run(): RunOutcome = runLock.withLock {
        if (settingsRepository.getAutoBackupPeriod() == AutoBackupPeriod.OFF) {
            Log.i(TAG, "period is off, run skipped")
            return@withLock RunOutcome.SUCCESS
        }
        exportAndRotate()?.let { RunOutcome.SUCCESS } ?: RunOutcome.FAILURE
    }

    /** Exports, renames to the auto name and rotates; null (with last_result set) when export failed. */
    private suspend fun exportAndRotate(): File? {
        // export() throws a mix of IllegalStateException, IOException and SQLite errors; all of
        // them mean "no backup this time" and the next ignition retries (last_ts stays old).
        val parts = settingsRepository.getAutoBackupParts()
        val exported = runCatching { backupManager.export(parts) }.getOrElse { e ->
            Log.w(TAG, "export failed: ${e.javaClass.simpleName}: ${e.message}")
            settingsRepository.setAutoBackupLastResult(RESULT_EXPORT_ERROR)
            return null
        }
        val file = renameToAuto(exported)
        Log.i(TAG, "exported ${file.name} ${file.length()} parts=${BackupPart.toCsv(parts)}")
        settingsRepository.setAutoBackupLastTs(clock())
        settingsRepository.setAutoBackupLastResult(RESULT_LOCAL_ONLY)
        rotate(file)
        return file
    }

    private fun renameToAuto(exported: File): File {
        if (!exported.name.startsWith(BACKUP_PREFIX)) return exported
        val target = File(exported.parentFile, AUTO_PREFIX + exported.name.removePrefix(BACKUP_PREFIX))
        if (exported.renameTo(target)) return target
        Log.w(TAG, "rename to ${target.name} failed, keeping ${exported.name}")
        return exported
    }

    /**
     * Keeps the newest [KEEP_LOCAL] auto backups next to [fresh]; manual exports are never touched.
     * [fresh] itself always survives, even if a skewed clock gave older files a later mtime.
     */
    private fun rotate(fresh: File) {
        val autoFiles = fresh.parentFile?.listFiles { file ->
            file.isFile && file.name.startsWith(AUTO_PREFIX) && file.name.endsWith(ZIP_SUFFIX) && file.name != fresh.name
        } ?: return
        val deleted = autoFiles.sortedByDescending { it.lastModified() }
            .drop(KEEP_LOCAL - 1)
            .count { it.delete() }
        Log.i(TAG, "rotation deleted $deleted")
    }

    /**
     * «Сохранить» in Settings: exports [parts] to Download and returns the file.
     * Outside the auto backup flow: no rename, rotation or last run. Throws when the export fails.
     */
    suspend fun saveManual(parts: Set<BackupPart>): File {
        val file = backupManager.export(parts)
        Log.i(TAG, "manual save ${file.name} ${file.length()} parts=${BackupPart.toCsv(parts)}")
        return file
    }
}
