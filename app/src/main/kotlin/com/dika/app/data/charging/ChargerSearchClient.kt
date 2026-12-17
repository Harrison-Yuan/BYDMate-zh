package com.dika.app.data.charging

import android.util.Log
import com.dika.app.diagnostics.Trace
import com.dika.app.diagnostics.TraceArea
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reusable EV charging station client: OpenStreetMap via Overpass, which answers wherever a Chinese
 * unit roams. It lists stations and their operators, never live occupancy, so the answers carry no
 * connector status and [com.dika.app.agent.AgentTools] tells the model as much. The whole search
 * answers within [totalTimeoutMs].
 */
@Singleton
class ChargerSearchClient @Inject constructor(private val http: OkHttpClient) {

    /** What [find] / [findInArea] found: the stations within the radius and the source that answered. */
    data class Found(val source: ChargerSource, val stations: List<ChargerStation>)

    /** Test seam so unit tests point at MockWebServer. Tried in order; first clean answer wins.
     *  Measured from the head unit 28.09: overpass.openstreetmap.fr answered 4 of 4 small queries
     *  in 0.5-1.4 s, overpass-api.de gave a 504 after 7.5 s and a 200 after 17.9 s. The
     *  maps.mail.ru mirror is gone: the head unit lacks its TLS root (Android 12). */
    internal var endpoints = listOf(
        "https://overpass.openstreetmap.fr/api/interpreter",
        "https://overpass-api.de/api/interpreter",
    )

    /** Test seams. One Overpass server may take [callTimeoutMs], so a slow first one leaves the
     *  second its turn; [find] as a whole never takes longer than [totalTimeoutMs]. */
    internal var callTimeoutMs = 4_000L
    internal var totalTimeoutMs = 10_000L

    /** Stations within [radiusM] of the point. [connector] only shapes the log line (how many have
     *  the car's connector, how many are free). */
    suspend fun find(lat: Double, lon: Double, radiusM: Int, connector: ChargeConnector): Result<Found> =
        withContext(Dispatchers.IO) {
            // withTimeoutOrNull turns only its own deadline into null; a cancelled voice turn
            // still unwinds as CancellationException.
            withTimeoutOrNull(totalTimeoutMs) {
                overpass(lat, lon, radiusM).fold(
                    onSuccess = { stations ->
                        logCounts(connector, stations)
                        Result.success(Found(ChargerSource.OSM, stations))
                    },
                    onFailure = { Result.failure(it) },
                )
            } ?: run {
                Log.w(TAG, "find: no answer within ${totalTimeoutMs}ms")
                Result.failure(IOException("серверы зарядок не ответили за ${totalTimeoutMs / 1000} с"))
            }
        }

    /** Area query for map UI and route planners: stations within [radiusM] of ([lat], [lon]). */
    suspend fun findInArea(
        lat: Double,
        lon: Double,
        radiusM: Int,
        connector: ChargeConnector = ChargeConnector.GBT,
    ): Result<Found> = find(lat, lon, radiusM, connector)

    /** OpenStreetMap stations within [radiusM] of the point, via Overpass alone. */
    internal suspend fun search(lat: Double, lon: Double, radiusM: Int): Result<List<ChargerStation>> =
        withContext(Dispatchers.IO) { overpass(lat, lon, radiusM) }

    /** Counts only, never a place, a name or a coordinate. Overpass lists stations without any live
     *  occupancy, so there is nothing here to report as free or as the car's connector type. */
    private suspend fun logCounts(connector: ChargeConnector, found: List<ChargerStation>) {
        Log.i(TAG, "chain ${ChargerSource.OSM.code}: found=${found.size} connector=${connector.key} free=-")
        Trace.event(TraceArea.NET, "chargers", "source" to ChargerSource.OSM.code, "found" to found.size,
            "connector" to connector.key, by = Trace.cause())
    }

    private suspend fun overpass(lat: Double, lon: Double, radiusM: Int): Result<List<ChargerStation>> {
        val query = "[out:json][timeout:10];" +
            "nwr[\"amenity\"=\"charging_station\"](around:$radiusM,$lat,$lon);" +
            "out center $OVERPASS_LIMIT;"
        val formBody = FormBody.Builder().add("data", query).build()
        val overpassHttp = http.newBuilder().callTimeout(callTimeoutMs, TimeUnit.MILLISECONDS).build()
        var lastError: IOException? = null
        for (ep in endpoints) {
            val host = ep.toHttpUrl().host
            val startMs = monotonicMs()
            try {
                val request = Request.Builder().url(ep).header("User-Agent", MAP_USER_AGENT).post(formBody).build()
                val stations = overpassHttp.newCall(request).awaitRead { resp -> parse(host, resp.body?.string().orEmpty()) }
                Log.i(TAG, "overpass $host: ok, ${stations.size} stations, ${monotonicMs() - startMs}ms")
                Trace.call("overpass", host, monotonicMs() - startMs)
                return Result.success(stations)
            } catch (e: IOException) {
                // A cancel that raced the failure: stop here instead of trying the next server.
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "overpass $host: ${mapOutcome(e)}, ${monotonicMs() - startMs}ms")
                Trace.call("overpass", host, monotonicMs() - startMs, e, mapOutcome(e))
                lastError = e
            } catch (e: CancellationException) {
                Log.i(TAG, "overpass $host: cancelled or out of time after ${monotonicMs() - startMs}ms, in-flight call dropped")
                throw e
            }
        }
        return Result.failure(IOException("зарядочные серверы недоступны: ${lastError?.let(::mapOutcome)}"))
    }

    /** Overpass reports runtime errors (timeout, out of memory) inside a 200 answer via
     *  `remark`: that is a failed server, not "nothing around". A body that is not JSON at all
     *  ends as "bad JSON" in [awaitRead]. */
    private fun parse(host: String, body: String): List<ChargerStation> {
        val json = JSONObject(body)
        val remark = json.optString("remark")
        if (remark.isNotEmpty()) Log.i(TAG, "overpass $host remark: $remark")
        if (remark.contains("error", ignoreCase = true)) throw MapBadAnswer("remark error")
        val elements = json.optJSONArray("elements") ?: throw MapBadAnswer("no elements array")
        return (0 until elements.length()).mapNotNull { i ->
            val e = elements.optJSONObject(i) ?: return@mapNotNull null
            // Nodes carry lat/lon directly; ways/relations via "center". optDouble returns NaN
            // (not null) for an absent key, so a malformed "center" is caught by the NaN check.
            val center = e.optJSONObject("center")
            val cLat = if (e.has("lat")) e.optDouble("lat") else center?.optDouble("lat") ?: Double.NaN
            val cLon = if (e.has("lon")) e.optDouble("lon") else center?.optDouble("lon") ?: Double.NaN
            if (cLat.isNaN() || cLon.isNaN()) return@mapNotNull null
            val tags = e.optJSONObject("tags")
            val operator = tags?.text("operator")
            val address = listOfNotNull(tags?.text("addr:city"), tags?.text("addr:street"), tags?.text("addr:housenumber"))
                .joinToString(", ").ifEmpty { null }
            ChargerStation(tags?.text("name") ?: operator ?: DEFAULT_STATION_NAME, address, operator, cLat, cLon)
        }
    }

    companion object {
        private const val TAG = "ChargerSearchClient"
        // Enough to sort by distance ourselves: Overpass has no "nearest first".
        private const val OVERPASS_LIMIT = 100

        /** Factory on companion so callers importing via [com.dika.app.agent.ChargerSearchClient]
         *  typealias can still invoke `ChargerSearchClient.Found(source, stations)`. */
        @Suppress("FunctionNaming")
        fun Found(source: ChargerSource, stations: List<ChargerStation>): Found =
            com.dika.app.data.charging.ChargerSearchClient.Found(source, stations)
    }
}
