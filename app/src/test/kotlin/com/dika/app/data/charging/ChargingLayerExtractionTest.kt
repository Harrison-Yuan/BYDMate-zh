package com.dika.app.data.charging

import com.dika.app.data.charging.ChargerConnector
import com.dika.app.data.charging.ChargerSearchClient
import com.dika.app.data.charging.ChargerSelection
import com.dika.app.data.charging.ChargerSource
import com.dika.app.data.charging.ChargerStation
import com.dika.app.data.charging.LatLon
import com.dika.app.data.charging.StationStatus
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Wave 5B RED tests: clean extraction of the charging data layer (Overpass, ChargerSearchClient,
 * ChargerStation, ChargerSelection) into com.dika.app.data.charging without agent-layer coupling.
 */
class ChargingLayerExtractionTest {

    private lateinit var overpassServer: MockWebServer
    private lateinit var client: ChargerSearchClient

    @Before
    fun setUp() {
        overpassServer = MockWebServer().apply { start() }
        client = ChargerSearchClient(OkHttpClient()).apply {
            endpoints = listOf(overpassServer.url("/api/interpreter").toString())
        }
    }

    @After
    fun tearDown() {
        overpassServer.shutdown()
    }

    @Test
    fun `domain models and clients instantiate inside data charging package`() {
        val connector = ChargerConnector(
            standard = "GBT_DC",
            powerKw = 60.0,
            status = "available",
            pricePerKwh = 1.20,
            currency = "CNY",
        )
        val station = ChargerStation(
            name = "深圳湾万象城",
            address = "深圳市南山区滨海大道 3001 号",
            operator = "小桔充电",
            lat = 22.5140,
            lon = 113.9420,
            connectors = listOf(connector),
            status = StationStatus.FREE,
            statusAtMs = 1_000L,
        )
        val point = LatLon(22.5128, 113.9405)
        val search = ChargerSearchClient(OkHttpClient())

        val summary = ChargerSelection.summarize(station.connectors.orEmpty(), ChargeConnector.GBT)
        assertEquals(1, summary?.free)
        assertEquals(StationStatus.FREE, summary?.status)
        assertEquals("openstreetmap", ChargerSource.OSM.code)
        assertEquals(22.5128, point.lat, 1e-6)
        assertTrue(search.endpoints.isNotEmpty())
    }

    @Test
    fun `findInArea returns typed Result Found with stations inside radius`() = runTest {
        overpassServer.enqueue(MockResponse().setBody(
            """{"elements":[{"type":"node","lat":53.933,"lon":27.651,"tags":{"name":"Dana Mall"}}]}"""))

        val result: Result<ChargerSearchClient.Found> =
            client.findInArea(53.9313, 27.6461, 1_000, ChargeConnector.GBT)
        val found = result.getOrThrow()

        assertEquals(ChargerSource.OSM, found.source)
        assertEquals(1, found.stations.size)
        val first: ChargerStation = found.stations.first()
        assertEquals("Dana Mall", first.name)
        assertEquals(53.933, first.lat, 1e-6)
        assertEquals(1, overpassServer.requestCount)
    }
}
