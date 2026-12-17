package com.dika.app.ui.settings

import com.dika.app.data.local.entity.VehicleWriteLogEntity
import com.dika.app.navdata.NavGuidanceHub
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class RecordingDumpFormatTest {

    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    @Test fun `app versions name the installed build or absent`() {
        val installed = mapOf(
            "ru.yandex.music" to ("1.2.3" to 45L),
            // BYD ships Automap under a different package per model year; the first installed one wins.
            "com.byd.launchermap" to (null to 7L),
        )

        assertEquals(
            "apps: music=1.2.3/45 spotify=absent amap=?/7(com.byd.launchermap)",
            RecordingDumpFormat.appVersionsLine { installed[it] },
        )
    }

    /** The leading candidate is the plain one: no variant is named when the first package answers. */
    @Test fun `the first installed candidate names no variant`() {
        val installed = mapOf("com.byd.automap" to ("1.2.3" to 45L))
        assertEquals(
            "apps: music=absent spotify=absent amap=1.2.3/45",
            RecordingDumpFormat.appVersionsLine { installed[it] },
        )
    }

    @Test fun `vehicle writes are oldest first with status and readback`() {
        val rows = listOf(
            VehicleWriteLogEntity(2, fmt.parse("2026-10-06 10:00:05")!!.time, "ac_on", 1000, 7, 1, null, -1, "timeout", true),
            VehicleWriteLogEntity(1, fmt.parse("2026-10-06 10:00:01")!!.time, "doors_lock", 1001, 9, 2, 2, 0, null, false),
        )

        assertEquals(
            listOf(
                "2026-10-06 10:00:01 doors_lock dev=1001 fid=9 req=2 rb=2 ok unvalidated",
                "2026-10-06 10:00:05 ac_on dev=1000 fid=7 req=1 rb=- fail err=timeout",
            ),
            RecordingDumpFormat.vehicleWriteLines(rows),
        )
        assertEquals(listOf("(none)"), RecordingDumpFormat.vehicleWriteLines(emptyList()))
    }

    @Test fun `hub snapshot keeps byte counts and the road's script, not the data`() {
        val s = NavGuidanceHub.Snapshot(
            active = true, road = "Ленина ул", maneuverPng = ByteArray(300) { 7 }, cameraIconPng = ByteArray(5),
        )

        val text = RecordingDumpFormat.hubSnapshot(s)

        assertTrue(text, text.contains("png=<300 bytes>"))
        assertTrue(text, text.contains("cameraIconPng=<5 bytes>"))
        assertTrue(text, text.contains("road_script=cyrillic road_len=9,"))
        assertFalse(text, text.contains("Ленина"))
        assertFalse(text, text.contains("7, 7"))
        assertTrue(text, text.contains("active=true"))
    }

    @Test fun `since keeps journal lines from the recording's start second on`() {
        val start = fmt.parse("2026-10-06 10:00:05")!!.time + 400
        val lines = listOf(
            "2026-10-06 10:00:04 old",
            "2026-10-06 10:00:05 same second",
            "2026-10-06 10:01:00 later",
            "garbage",
        )

        assertEquals(listOf("2026-10-06 10:00:05 same second", "2026-10-06 10:01:00 later"), RecordingDumpFormat.since(lines, start))
    }

    @Test fun `rule lines lose the name and the trigger snapshot`() {
        assertEquals(
            "2026-10-06 10:00:05 rule=4 ok=false steps=[param:fail(timeout)]",
            RecordingDumpFormat.ruleLineById(
                "2026-10-06 10:00:05 rule=4 \"Домой к маме\" ok=false steps=[param:fail(timeout)] trig=place:Дом",
            ),
        )
        assertEquals("(journal empty)", RecordingDumpFormat.ruleLineById("(journal empty)"))
    }
}
