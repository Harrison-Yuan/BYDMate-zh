package com.dika.app.service

import com.dika.app.data.autoservice.AutoserviceClient
import com.dika.app.data.nativestack.VehicleKind
import com.dika.app.data.nativestack.VehicleKindMonitor
import com.dika.app.data.remote.DiParsData
import com.dika.app.data.remote.WebhookTelemetryClient
import com.dika.app.data.repository.SettingsRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

/**
 * The user's webhook is the only telemetry sink left, so it has to stand on its own: a tick with
 * `webhook_enabled` and a URL builds the same JSON the two-sink pipeline used to build, and POSTs
 * it. Guards against removing the second sink taking the shared payload and cadence with it.
 */
class LiveTelemetrySenderWebhookTest {

    private lateinit var server: MockWebServer
    private lateinit var settings: SettingsRepository
    private lateinit var autoservice: AutoserviceClient

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        settings = mockk()
        coEvery { settings.getBatteryCapacity() } returns 72.9
        coEvery { settings.getString(SettingsRepository.KEY_WEBHOOK_SECRET, "") } returns "s3cret"
        coEvery { settings.getString(SettingsRepository.KEY_WEBHOOK_SEND_LOCATION, "false") } returns "false"
        coEvery { settings.getString(SettingsRepository.KEY_CAR_MODEL_NAME, "") } returns ""
        autoservice = mockk(relaxed = true)
    }

    @After fun tearDown() { server.shutdown() }

    private fun newSender(webhookEnabled: Boolean, webhookUrl: String): LiveTelemetrySender {
        coEvery { settings.getString(SettingsRepository.KEY_WEBHOOK_ENABLED, "false") } returns
            webhookEnabled.toString()
        coEvery { settings.getString(SettingsRepository.KEY_WEBHOOK_URL, "") } returns webhookUrl
        val kindMonitor = mockk<VehicleKindMonitor> {
            every { this@mockk.kind } returns MutableStateFlow(VehicleKind.EV)
        }
        return LiveTelemetrySender(
            settingsRepository = settings,
            // A real dispatcher: the send itself runs on Dispatchers.IO inside the client.
            serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            autoserviceClient = autoservice,
            vehicleKindMonitor = kindMonitor,
            webhookTelemetryClient = WebhookTelemetryClient(OkHttpClient()),
        )
    }

    /** A driving EV snapshot with every field the payload prints populated. */
    @Suppress("LongParameterList") // mirrors the fields of one driving sample
    private fun drivingData(
        soc: Int? = 73,
        speed: Int? = 60,
        power: Double? = 12.5,
        chargeGunState: Int? = 1,
        gear: Int? = 4,
        acTemp: Int? = 22,
        hvVoltage: Int? = 396,
        hvCurrent: Double? = 63.5,
    ): DiParsData = DiParsData(
        soc = soc, speed = speed, mileage = 12345.0, power = power,
        chargeGunState = chargeGunState,
        maxBatTemp = 28, avgBatTemp = 26, minBatTemp = 24,
        chargingStatus = 0, batteryCapacityKwh = 72.9,
        totalElecConsumption = null,
        voltage12v = 12.6, maxCellVoltage = 3.31, minCellVoltage = 3.30,
        exteriorTemp = 18, gear = gear, powerState = 2, insideTemp = 22,
        acStatus = 1, acTemp = acTemp, fanLevel = 2, acCirc = 0,
        doorFL = 0, doorFR = 0, doorRL = 0, doorRR = 0,
        windowFL = 0, windowFR = 0, windowRL = 0, windowRR = 0,
        sunroof = 0, trunk = 0, hood = 0, seatbeltFL = 1, lockFL = 2,
        tirePressFL = 240, tirePressFR = 241, tirePressRL = 239, tirePressRR = 242,
        driveMode = 1, workMode = 1, autoPark = 0, rain = 0,
        lightLow = 0, drl = 1,
        hvVoltage = hvVoltage, hvCurrent = hvCurrent,
    )

    @Test
    fun `one tick posts the full telemetry snapshot to the webhook alone`() {
        server.enqueue(MockResponse().setResponseCode(200))
        val snapshotMs = 1_700_000_000_000L
        val sender = newSender(webhookEnabled = true, webhookUrl = server.url("/hook").toString())

        sender.maybeSendTelemetry(drivingData(), snapshotMs)

        val recorded = server.takeRequest(5, TimeUnit.SECONDS)
        assertNotNull("an enabled webhook with a URL must get the tick's sample", recorded)
        assertEquals("POST", recorded!!.method)
        assertEquals("/hook", recorded.path)
        assertEquals("Bearer s3cret", recorded.getHeader("Authorization"))

        val json = JSONObject(recorded.body.readUtf8())
        // The exact field set the pre-removal pipeline sent: the snapshot builder's output plus
        // WebhookHybridFields, which adds only aux_voltage here (every DM-i reading is null).
        assertEquals(
            setOf(
                "utc", "soc", "speed", "power", "voltage", "current", "hvac_setpoint",
                "batt_temp", "ext_temp", "capacity", "odometer", "cabin_temp",
                "tire_pressure_fl", "tire_pressure_fr", "tire_pressure_rl", "tire_pressure_rr",
                "is_charging", "is_parked", "aux_voltage",
            ),
            json.keys().asSequence().toSet(),
        )
        assertEquals(snapshotMs / 1000L, json.getLong("utc"))
        assertEquals(73, json.getInt("soc"))
        assertEquals(60, json.getInt("speed"))
        // The tick's own ENG_POW reading (data.power, truncated to an Int) outranks DiPars power.
        assertEquals(12.0, json.getDouble("power"), 0.001)
        assertEquals(396, json.getInt("voltage"))
        assertEquals(63.5, json.getDouble("current"), 0.001)
        assertEquals(72.9, json.getDouble("capacity"), 0.001)
        assertEquals(12.6, json.getDouble("aux_voltage"), 0.001)
        assertEquals(0, json.getInt("is_charging"))
        assertEquals(0, json.getInt("is_parked"))
        // GPS stays out behind its own opt-in toggle.
        assertFalse(json.has("lat"))
        assertFalse(json.has("lon"))
        assertFalse(json.has("heading"))
    }

    @Test
    fun `a disabled webhook gets no request`() {
        val sender = newSender(webhookEnabled = false, webhookUrl = server.url("/hook").toString())

        sender.maybeSendTelemetry(drivingData(), 1_700_000_000_000L)

        assertNull("nothing may leave the car while the switch is off",
            server.takeRequest(700, TimeUnit.MILLISECONDS))
    }

    @Test
    fun `an enabled webhook with a blank URL gets no request`() {
        val sender = newSender(webhookEnabled = true, webhookUrl = "   ")

        sender.maybeSendTelemetry(drivingData(), 1_700_000_000_000L)

        assertNull("a blank URL means nowhere to send",
            server.takeRequest(700, TimeUnit.MILLISECONDS))
    }
}
