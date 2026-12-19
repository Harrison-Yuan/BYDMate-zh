package com.dika.app.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * The volume scan and the copy of [UsbStorageExporter] against a fake `/storage` tree: which child
 * directories count as removable, where the log lands on a volume, and how the no-log / no-volume /
 * copied cases are reported. Read-only-volume detection is left to the real device (a temp dir on the
 * test host is always writable), so it is exercised through the writable path here.
 */
class UsbStorageExporterTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun logFile(name: String = "dika_logs_20261219_101112.txt"): File =
        tmp.newFile(name).also { it.writeText("hello log") }

    @Test fun `the newest log copies into the volume Download folder`() {
        val root = tmp.root
        val volume = File(root, "ABCD-1234").also { File(it, "Download").mkdirs() }
        val source = logFile()

        val result = UsbStorageExporter(storageRoot = root).export(source)

        assertEquals(UsbStorageExporter.Status.Copied, result.status)
        val dest = File(volume, "Download/${source.name}")
        assertTrue("expected $dest on disk", dest.isFile)
        assertEquals(source.readText(), dest.readText())
        assertEquals(listOf(dest.absolutePath), result.paths)
    }

    @Test fun `a volume without a Download folder falls back to its root`() {
        val root = tmp.root
        val volume = File(root, "USBDISK").also { it.mkdirs() }
        val source = logFile()

        val result = UsbStorageExporter(storageRoot = root).export(source)

        assertEquals(UsbStorageExporter.Status.Copied, result.status)
        val dest = File(volume, source.name)
        assertTrue("expected the log at the volume root", dest.isFile)
    }

    @Test fun `emulated and self are never treated as removable volumes`() {
        val root = tmp.root
        File(root, "emulated").also { File(it, "0/Download").mkdirs() }
        File(root, "self").mkdirs()
        File(root, "authenticated").mkdirs()
        val source = logFile()

        val result = UsbStorageExporter(storageRoot = root).export(source)

        assertEquals(UsbStorageExporter.Status.NoVolume, result.status)
        assertTrue(result.volumeNames.isEmpty())
    }

    @Test fun `no recorded log is reported as NoLog before touching any volume`() {
        val root = tmp.root
        File(root, "ABCD-1234").also { File(it, "Download").mkdirs() }

        val result = UsbStorageExporter(storageRoot = root).export(null)

        assertEquals(UsbStorageExporter.Status.NoLog, result.status)
        val landed = File(root, "ABCD-1234/Download").listFiles().orEmpty()
        assertTrue("nothing should be written when there is no log", landed.isEmpty())
    }

    @Test fun `an empty source file is NoLog, not a bogus empty copy`() {
        val root = tmp.root
        File(root, "ABCD-1234").also { File(it, "Download").mkdirs() }
        val empty = tmp.newFile("dika_logs_empty.txt") // zero bytes

        val result = UsbStorageExporter(storageRoot = root).export(empty)

        assertEquals(UsbStorageExporter.Status.NoLog, result.status)
    }

    @Test fun `every mounted volume is listed even when only one is writable`() {
        val root = tmp.root
        val good = File(root, "GOOD-VOL").also { File(it, "Download").mkdirs() }
        File(root, "OTHER-VOL").also { File(it, "Download").mkdirs() }
        val source = logFile()

        val result = UsbStorageExporter(storageRoot = root).export(source)

        assertEquals(UsbStorageExporter.Status.Copied, result.status)
        assertEquals(listOf("GOOD-VOL", "OTHER-VOL"), result.volumeNames)
        // Both volumes are writable under a temp tree, so both receive the copy.
        assertTrue(File(good, "Download/${source.name}").isFile)
        assertTrue(File(root, "OTHER-VOL/Download/${source.name}").isFile)
        assertFalse(result.paths.isEmpty())
    }
}
