package com.dika.app.data.backup

import com.dika.app.data.local.LocalePreferences
import com.dika.app.data.local.dao.FakeSettingsDao
import com.dika.app.data.repository.SettingsRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AutoBackupRunnerTest {

    @get:Rule val tmp = TemporaryFolder()

    private lateinit var dir: File
    private lateinit var settings: SettingsRepository
    private val backupManager: BackupManager = mockk()
    private var now = 1_000_000_000_000L
    private var exportCount = 0

    @Before fun setUp() {
        dir = tmp.newFolder("Download")
        settings = SettingsRepository(FakeSettingsDao(), mockk<LocalePreferences>(relaxed = true))
        runBlocking { settings.setAutoBackupPeriod(AutoBackupPeriod.DAILY) }
        every { backupManager.export(any()) } answers {
            exportCount++
            File(dir, "dika_backup_20260923_1000${exportCount.toString().padStart(2, '0')}.zip").apply {
                writeBytes(ByteArray(2048))
                setLastModified(now)
            }
        }
    }

    private fun runner() = AutoBackupRunner(backupManager, settings) { now }

    // --- due decision ---

    @Test fun `off is never due`() {
        assertFalse(isAutoBackupDue(AutoBackupPeriod.OFF, 0L, now))
        assertFalse(isAutoBackupDue(AutoBackupPeriod.OFF, now - 1L, now))
    }

    @Test fun `never run before is due for every enabled period`() {
        for (period in listOf(AutoBackupPeriod.DAILY, AutoBackupPeriod.WEEKLY, AutoBackupPeriod.MONTHLY)) {
            assertTrue(period.name, isAutoBackupDue(period, 0L, now))
        }
    }

    @Test fun `each period is due exactly once its interval has passed`() {
        val hour = 60L * 60 * 1000
        val day = 24 * hour
        val cases = mapOf(
            AutoBackupPeriod.DAILY to day,
            AutoBackupPeriod.WEEKLY to 7 * day,
            AutoBackupPeriod.MONTHLY to 30 * day,
        )
        for ((period, interval) in cases) {
            assertFalse(period.name, isAutoBackupDue(period, now - interval + hour, now))
            assertTrue(period.name, isAutoBackupDue(period, now - interval, now))
        }
    }

    @Test fun `last run in the future after a clock reset is due`() {
        assertTrue(isAutoBackupDue(AutoBackupPeriod.MONTHLY, now + 1000L, now))
    }

    @Test fun `unknown stored period falls back to off`() {
        assertEquals(AutoBackupPeriod.OFF, AutoBackupPeriod.fromKey("hourly"))
        assertEquals(AutoBackupPeriod.OFF, AutoBackupPeriod.fromKey(null))
        assertEquals(AutoBackupPeriod.WEEKLY, AutoBackupPeriod.fromKey("weekly"))
    }

    // --- export, rename, rotation ---

    @Test fun `export is renamed to the auto name and records the local result`() = runTest {
        val outcome = runner().run()

        assertEquals(RunOutcome.SUCCESS, outcome)
        val names = dir.list()!!.toList()
        assertEquals(listOf("dika_backup_auto_20260923_100001.zip"), names)
        assertEquals(now, settings.getAutoBackupLastTs())
        assertEquals(AutoBackupRunner.RESULT_LOCAL_ONLY, settings.getAutoBackupLastResult())
    }

    @Test fun `rotation keeps the five newest auto backups and never touches manual exports`() = runTest {
        val manual = File(dir, "dika_backup_20200101_000000.zip").apply {
            writeBytes(ByteArray(1)); setLastModified(now - 1_000_000)
        }
        val other = File(dir, "notes.zip").apply { writeBytes(ByteArray(1)); setLastModified(now - 1_000_000) }
        val oldAuto = (1..6).map { i ->
            File(dir, "dika_backup_auto_2026090${i}_000000.zip").apply {
                writeBytes(ByteArray(1)); setLastModified(now - (10 - i) * 60_000L)
            }
        }

        runner().run()

        val autoLeft = dir.listFiles()!!.filter { it.name.startsWith(AutoBackupRunner.AUTO_PREFIX) }.map { it.name }.toSet()
        assertEquals(AutoBackupRunner.KEEP_LOCAL, autoLeft.size)
        assertTrue("dika_backup_auto_20260923_100001.zip" in autoLeft)
        // The two oldest of the six pre-existing auto files are gone, the four newest stay.
        assertFalse(oldAuto[0].exists())
        assertFalse(oldAuto[1].exists())
        assertTrue(oldAuto.drop(2).all { it.exists() })
        assertTrue(manual.exists())
        assertTrue(other.exists())
    }

    @Test fun `fresh export survives rotation even when older files carry later timestamps`() = runTest {
        val skewed = (1..6).map { i ->
            File(dir, "dika_backup_auto_2030010${i}_000000.zip").apply {
                writeBytes(ByteArray(1)); setLastModified(now + i * 60_000L)
            }
        }

        runner().run()

        assertTrue(File(dir, "dika_backup_auto_20260923_100001.zip").exists())
        assertEquals(AutoBackupRunner.KEEP_LOCAL, dir.list()!!.size)
        assertFalse(skewed[0].exists())
        assertFalse(skewed[1].exists())
        assertTrue(skewed.drop(2).all { it.exists() })
    }

    @Test fun `rotation leaves a directory with an auto backup name alone`() = runTest {
        val folder = File(dir, "dika_backup_auto_20200101_000000.zip").apply { mkdir(); setLastModified(now - 1_000_000) }
        (1..5).forEach { i ->
            File(dir, "dika_backup_auto_2026090${i}_000000.zip").apply {
                writeBytes(ByteArray(1)); setLastModified(now - (10 - i) * 60_000L)
            }
        }

        runner().run()

        assertTrue(folder.isDirectory)
        assertEquals(AutoBackupRunner.KEEP_LOCAL, dir.listFiles()!!.count { it.isFile })
    }

    // --- period switched off after enqueueing ---

    @Test fun `scheduled run with the period off does nothing`() = runTest {
        settings.setAutoBackupPeriod(AutoBackupPeriod.OFF)

        assertEquals(RunOutcome.SUCCESS, runner().run())

        verify(exactly = 0) { backupManager.export(any()) }
        assertEquals("", settings.getAutoBackupLastResult())
    }

    // --- export failure ---

    @Test fun `export failure keeps the last timestamp so the next ignition retries`() = runTest {
        settings.setAutoBackupLastTs(123L)
        every { backupManager.export(any()) } throws IllegalStateException("База данных занята")

        assertEquals(RunOutcome.FAILURE, runner().run())

        assertEquals(123L, settings.getAutoBackupLastTs())
        assertEquals(AutoBackupRunner.RESULT_EXPORT_ERROR, settings.getAutoBackupLastResult())
    }

    // --- parts (#238) ---

    @Test fun `auto save exports tables and settings until the parts are chosen, then the stored parts`() = runTest {
        runner().run()
        verify(exactly = 1) { backupManager.export(setOf(BackupPart.TABLES, BackupPart.SETTINGS)) }

        settings.setAutoBackupParts(setOf(BackupPart.TABLES, BackupPart.KEYS))
        now += 2L * 24 * 60 * 60 * 1000
        runner().run()
        verify(exactly = 1) { backupManager.export(setOf(BackupPart.TABLES, BackupPart.KEYS)) }
    }

    @Test fun `manual save exports the chosen parts and returns the file without rename or rotation`() = runTest {
        settings.setAutoBackupLastTs(123L)
        settings.setAutoBackupLastResult("previous")
        val manual = File(dir, "dika_backup_auto_20200101_000000.zip").apply { writeBytes(ByteArray(1)) }

        val file = runner().saveManual(setOf(BackupPart.KEYS))

        verify(exactly = 1) { backupManager.export(setOf(BackupPart.KEYS)) }
        assertEquals("dika_backup_20260923_100001.zip", file.name)
        assertTrue(file.exists())
        assertFalse(File(dir, "dika_backup_auto_20260923_100001.zip").exists())
        assertTrue(manual.exists())
        assertEquals("previous", settings.getAutoBackupLastResult())
        assertEquals(123L, settings.getAutoBackupLastTs())
    }
}
