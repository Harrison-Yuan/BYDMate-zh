package com.dika.app.data.charging

/** Where a station list came from; [code] is what the model and the log see. */
enum class ChargerSource(val code: String) {
    /** OpenStreetMap via Overpass: stations only, no live occupancy. */
    OSM("openstreetmap"),
}

/** Occupancy of a whole station or of the car's connectors at it. */
enum class StationStatus(val code: String) { FREE("free"), BUSY("busy"), DOWN("unavailable") }

/** One connector as a source that reports them lists it. [standard] is the source's code
 *  (GBT_DC, CCS2, Type2...), [status] its raw occupancy (available, charging, occupied,
 *  unavailable, error). */
data class StationConnector(
    val standard: String,
    val powerKw: Double?,
    val status: String?,
    val pricePerKwh: Double?,
    val currency: String?,
)

/** Public domain alias for [StationConnector] in the reusable charging layer. */
typealias ChargerConnector = StationConnector

/** A charging station from any source. [connectors] is null when the source knows none (OpenStreetMap
 *  lists stations only), [status] is the whole-station occupancy of a source without connectors,
 *  [statusAtMs] when the source last refreshed the occupancy (epoch ms). */
data class ChargerStation(
    val name: String,
    val address: String?,
    val operator: String?,
    val lat: Double,
    val lon: Double,
    val connectors: List<StationConnector>? = null,
    val status: StationStatus? = null,
    val statusAtMs: Long? = null,
)
