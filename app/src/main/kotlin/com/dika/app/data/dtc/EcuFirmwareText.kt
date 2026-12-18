package com.dika.app.data.dtc

import com.dika.app.helper.dtc.EcuFirmware

/** The section headers of the firmware window, in the app language. */
interface FirmwareLabels {
    /** The section headers take the row count: `Перепрошились (3)`. */
    fun updated(count: Int): String
    fun unchanged(count: Int): String
    fun first(count: Int): String
    fun silent(count: Int): String
    /** Empty for a block without a known name: the address alone is shown. */
    fun blockName(name: DtcBlockName): String
}

/** The rows of one check sorted into what the window shows, in this order; each by address. */
class FirmwareSections(all: List<FirmwareRow>) {
    private val rows = all.sortedBy { it.addr }
    val updated = rows.filter { it.change == FirmwareChange.UPDATED }
    val unchanged = rows.filter { it.change == FirmwareChange.UNCHANGED }
    val first = rows.filter { it.change == FirmwareChange.FIRST }
    /** Answered before and not now, or never: the address only. */
    val silent = rows.filter { it.change == FirmwareChange.GONE || it.change == FirmwareChange.SILENT }
}

object EcuFirmwareText {
    /** `0x720`, the address as every diagnostic screen writes it. */
    fun addr(addr: Int): String = "0x%X".format(addr)

    /** `10.09.2026` from the parser's ISO date; null without a date. */
    fun date(fw: EcuFirmware?): String? = fw?.date?.split('-')?.takeIf { it.size == 3 }?.let { (y, m, d) -> "$d.$m.$y" }

    /** `4.00.10 → 4.00.12 · 10.09.2026` for a reflashed block, `4.00.12 · 10.09.2026` for the rest. */
    fun versionLine(row: FirmwareRow): String {
        val after = row.after
        val version = if (row.change == FirmwareChange.UPDATED) {
            "${row.before?.version ?: "?"} → ${after?.version ?: "?"}"
        } else {
            after?.version ?: row.before?.version.orEmpty()
        }
        return listOfNotNull(version.ifEmpty { null }, date(after)).joinToString(" · ")
    }
}
