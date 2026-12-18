package com.dika.app.data.dtc

/** The code the ADAS block sets when it did not see the key; the scan dialog shows its hint. */
object DtcKeyCode {
    const val CODE = "U1166-87"
    const val BLOCK_CLASS = "ADAS"

    /** True for U1166-87 of the ADAS block, whatever its description. */
    fun matches(f: DtcFound): Boolean = f.row.code == CODE && DtcBlockClass.of(f.block) == BLOCK_CLASS
}
