package com.dika.app.data.remote

import com.dika.app.data.autoservice.BatteryReading
import com.dika.app.data.autoservice.ChargingReading
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Payload coverage of the live telemetry snapshot — the JSON a tick hands to the user's webhook.
 */
class TelemetrySnapshotTest {

    /** Minimal DiParsData with the most common driving fields populated. */
    @Suppress("LongParameterList") // mirrors the fields a driving snapshot carries
    private fun drivingData(
        soc: Int? = 73,
        speed: Int? = 60,
        power: Double? = 12.5,
        chargeGunState: Int? = 1,
        chargingStatus: Int? = 0,
        gear: Int? = 4,
        acTemp: Int? = 22,
        hvVoltage: Int? = null,
        hvCurrent: Double? = null,
    ): DiParsData = DiParsData(
        soc = soc, speed = speed, mileage = 12345.0, power = power,
        chargeGunState = chargeGunState,
        maxBatTemp = 28, avgBatTemp = 26, minBatTemp = 24,
        chargingStatus = chargingStatus, batteryCapacityKwh = 72.9,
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

    /** build() with the arguments nearly every test repeats: nominal capacity 72.9, no car model, EV. */
    @Suppress("LongParameterList") // mirrors the parameters of TelemetrySnapshot.build
    private fun snapshot(
        data: DiParsData = drivingData(),
        battery: BatteryReading? = null,
        charging: ChargingReading? = null,
        enginePowerKw: Int? = null,
        sampleTimeMs: Long? = null,
        hybrid: Boolean = false,
        carModel: String? = null,
    ): JSONObject? = TelemetrySnapshot.build(
        data = data,
        nominalCapacityKwh = 72.9,
        battery = battery,
        charging = charging,
        carModel = carModel,
        hybrid = hybrid,
        enginePowerKw = enginePowerKw,
        sampleTimeMs = sampleTimeMs,
    )

    @Test
    fun `null SOC produces no payload - SOC is the one required field`() {
        assertNull("no payload without SOC", snapshot(data = drivingData(soc = null)))
    }

    @Test
    fun `payload omits GPS fields - position is added per target behind its own toggle`() {
        val tlm = snapshot()!!

        assertFalse("lat must not be sent", tlm.has("lat"))
        assertFalse("lon must not be sent", tlm.has("lon"))
        assertFalse("elevation must not be sent", tlm.has("elevation"))
        assertFalse("heading must not be sent", tlm.has("heading"))
    }

    @Test
    fun `payload includes core driving fields with passthrough power sign`() {
        // BYD instantaneous power is consumption-positive already: positive = consumption,
        // negative = charging/regen. Pass through without inverting.
        val tlm = snapshot(
            data = drivingData(soc = 50, speed = 0, power = -15.0, chargeGunState = 2, chargingStatus = 1, gear = 1),
        )!!

        assertEquals(50, tlm.getInt("soc"))
        assertEquals(0, tlm.getInt("speed"))
        assertEquals(-15.0, tlm.getDouble("power"), 0.001)
        assertEquals(72.9, tlm.getDouble("capacity"), 0.001)
        assertEquals(1, tlm.getInt("is_charging"))
        assertEquals(1, tlm.getInt("is_parked"))
        assertNotNull(tlm.opt("utc"))
    }

    @Test
    fun `is_dcfc set to 1 when charging gun state indicates DC`() {
        val charging = ChargingReading(
            gunConnectState = 3, // DC
            chargingType = 3, chargeBatteryVoltV = 400, batteryType = 1,
            chargingCapacityKwh = 7.2f, bmsState = 1, readAtMs = 0L
        )

        val tlm = snapshot(charging = charging)!!

        assertEquals(1, tlm.getInt("is_dcfc"))
        assertEquals(7.2, tlm.getDouble("kwh_charged"), 0.01)
    }

    @Test
    fun `is_dcfc set to 0 for AC charging`() {
        val charging = ChargingReading(
            gunConnectState = 2, // AC
            chargingType = 2, chargeBatteryVoltV = 0, batteryType = 1,
            chargingCapacityKwh = 3.5f, bmsState = 1, readAtMs = 0L
        )

        val tlm = snapshot(charging = charging)!!

        assertEquals(0, tlm.getInt("is_dcfc"))
        assertEquals(3.5, tlm.getDouble("kwh_charged"), 0.01)
    }

    @Test
    fun `soh sent when battery reading provides it`() {
        val battery = BatteryReading(
            sohPercent = 92f, socPercent = 73f, lifetimeKwh = 1234f,
            lifetimeMileageKm = 11000f, voltage12v = 12.6f, readAtMs = 0L
        )

        assertEquals(92.0, snapshot(battery = battery)!!.getDouble("soh"), 0.01)
    }

    @Test
    fun `autoservice fields absent when battery and charging null`() {
        val tlm = snapshot()!!

        assertFalse("is_dcfc must be absent without ChargingReading", tlm.has("is_dcfc"))
        assertFalse("kwh_charged must be absent", tlm.has("kwh_charged"))
        assertFalse("soh must be absent without BatteryReading", tlm.has("soh"))
    }

    @Test
    fun `chargingCapacityKwh sentinel -1 not sent as kwh_charged`() {
        val charging = ChargingReading(
            gunConnectState = 1, chargingType = 1, chargeBatteryVoltV = 0, batteryType = 1,
            chargingCapacityKwh = -1.0f, bmsState = null, readAtMs = 0L
        )

        assertFalse("negative sentinel must not be sent as kwh_charged",
            snapshot(charging = charging)!!.has("kwh_charged"))
    }

    @Test
    fun `utc field uses sampleTimeMs param when provided - snapshot timestamp not send time`() {
        // A receiver plots samples on a timeline. At the 8 s charging cadence the read round-trip
        // can push the wall-clock by ~500 ms, which smears the visible curve. The caller passes the
        // moment of sampling (snapshotMs) and the snapshot uses that for the `utc` field.
        val knownEpochMs = 1_700_000_000_000L

        assertEquals(knownEpochMs / 1000L, snapshot(sampleTimeMs = knownEpochMs)!!.getLong("utc"))
    }

    @Test
    fun `car model goes out only when settings carry a non-blank name`() {
        assertEquals("Seal", snapshot(carModel = " Seal ")!!.getString("car_model"))
        assertFalse(snapshot(carModel = "   ")!!.has("car_model"))
        assertFalse(snapshot(carModel = null)!!.has("car_model"))
    }

    // === live battery power via autoservice ENG_POW ===
    //
    // ENG_POW (fid 339738656, dev=1012, tx=5) returns raw signed kW directly
    // (see reference_eng_pow_fid.md, validated 2026-05-11). It must take
    // priority over the DiPars `data.power` field, which on Leopard 3 often
    // arrives null in reduced-payload mode or reports motor mechanical power
    // (not battery-side draw).

    private class EnginePowerCase(val label: String, val diParsPower: Double?, val enginePowerKw: Int?, val expectedPower: Double)

    @Test
    fun `enginePowerKw priority, range gate and fallbacks decide the power sent`() {
        val cases = listOf(
            EnginePowerCase("autoservice takes priority over DiPars power", 12.0, 5, 5.0),
            EnginePowerCase("null falls back to DiPars data power", 7.5, null, 7.5),
            // Sanity gate per reference_eng_pow_fid.md: [-300, +500] kW covers the
            // worst-case Leopard 3 envelope (max DC charge ~150 kW, max discharge
            // ~250 kW during launch). Anything outside that window is a sentinel
            // or a Parcel parse glitch — drop it and try the next source.
            EnginePowerCase("out of plausible range is rejected and falls back to DiPars", 7.0, 999, 7.0),
            EnginePowerCase("deeply negative out of range falls back to zero when DiPars absent", null, -1000, 0.0),
            EnginePowerCase("range boundary minus 300 is accepted", 99.0, -300, -300.0),
        )
        for (c in cases) {
            val tlm = snapshot(data = drivingData(power = c.diParsPower), enginePowerKw = c.enginePowerKw)!!

            assertEquals("case: ${c.label}", c.expectedPower, tlm.getDouble("power"), 0.001)
        }
    }

    @Test
    fun `power always present even when both autoservice and DiPars null - sends 0`() {
        // A receiver ranks data sources by what arrives at >= 1 sample per 10 seconds. Skipping
        // `power` when sources are dead pulls our score below 12% — the only way to keep it
        // confident is to send 0 explicitly. The signal lives in the `power_source` logcat line;
        // the payload itself must always carry `power`.
        val tlm = snapshot(data = drivingData(power = null), enginePowerKw = null)!!

        assertTrue("power must always be present in payload", tlm.has("power"))
        assertEquals(0.0, tlm.getDouble("power"), 0.001)
    }

    // --- climate set point, traction V/A, charging power sign ---

    @Test
    fun `hvac setpoint is sent when the dial reads a real temperature`() {
        assertEquals(21, snapshot(data = drivingData(acTemp = 21))!!.getInt("hvac_setpoint"))
    }

    @Test
    fun `hvac setpoint outside the dial range is not sent`() {
        // 85 is what the fid answers when the climate device is silent, not a set point.
        assertFalse(snapshot(data = drivingData(acTemp = 85))!!.has("hvac_setpoint"))
    }

    @Test
    fun `traction voltage and current go out with the consumption-positive sign convention`() {
        // Driving: current flows OUT of the pack, positive on both sides.
        val tlm = snapshot(data = drivingData(hvVoltage = 396, hvCurrent = 63.5))!!

        assertEquals(396, tlm.getInt("voltage"))
        assertEquals(63.5, tlm.getDouble("current"), 0.001)
    }

    @Test
    fun `an implausible traction voltage keeps both fields out of the payload`() {
        assertFalse(snapshot(data = drivingData(hvVoltage = 0, hvCurrent = 63.5))!!.has("voltage"))
    }

    @Test
    fun `charging power is negative and computed from V and A, not from the motor`() {
        // Gun = AC, motor power 0: without V/A the payload would claim 0 kW on a charging car.
        val tlm = snapshot(
            data = drivingData(power = 0.0, chargeGunState = 2, speed = 0, gear = 1,
                hvVoltage = 400, hvCurrent = -16.0),
        )!!

        assertEquals(1, tlm.getInt("is_charging"))
        assertEquals(-6.4, tlm.getDouble("power"), 0.001)
        assertEquals(-16.0, tlm.getDouble("current"), 0.001)
    }

    @Test
    fun `charging without V and A keeps the old power source`() {
        val tlm = snapshot(
            data = drivingData(power = 0.0, chargeGunState = 2, speed = 0, gear = 1),
            enginePowerKw = 7,
        )!!

        assertEquals(7.0, tlm.getDouble("power"), 0.001)
    }

    @Test
    fun `an EV with V and A still takes the motor power, then DiPars`() {
        assertEquals(30.0, snapshot(
            data = drivingData(power = 12.5, hvVoltage = 396, hvCurrent = 63.5),
            enginePowerKw = 30,
        )!!.getDouble("power"), 0.001)

        assertEquals(12.5, snapshot(
            data = drivingData(power = 12.5, hvVoltage = 396, hvCurrent = 63.5),
        )!!.getDouble("power"), 0.001)
    }

    @Test
    fun `a hybrid sends pack power from V and A, not the Power needle`() {
        val tlm = snapshot(
            data = drivingData(power = 12.5, hvVoltage = 396, hvCurrent = 63.5),
            enginePowerKw = 30,
            hybrid = true,
        )!!

        // 396 V x 63.5 A = 25.146 kW, rounded to 0.1.
        assertEquals(25.1, tlm.getDouble("power"), 0.001)
        assertEquals(0, tlm.getInt("is_charging"))
        assertFalse(tlm.has("fuel_percent"))
    }

    @Test
    fun `a hybrid on regen sends negative pack power`() {
        val tlm = snapshot(
            data = drivingData(power = 0.0, hvVoltage = 400, hvCurrent = -20.0),
            hybrid = true,
        )!!

        assertEquals(-8.0, tlm.getDouble("power"), 0.001)
    }

    @Test
    fun `a charging hybrid keeps the charging branch first`() {
        val tlm = snapshot(
            data = drivingData(power = 0.0, chargeGunState = 2, speed = 0, gear = 1,
                hvVoltage = 400, hvCurrent = 16.0),
            hybrid = true,
        )!!

        assertEquals(1, tlm.getInt("is_charging"))
        assertEquals(-6.4, tlm.getDouble("power"), 0.001)
    }

    @Test
    fun `a hybrid without V and A sends no power at all, neither motor power nor zero`() {
        val tlm = snapshot(
            data = drivingData(power = 12.5, hvVoltage = 0, hvCurrent = 63.5),
            enginePowerKw = 30,
            hybrid = true,
        )!!
        assertFalse(tlm.has("power"))
        assertEquals(73, tlm.getInt("soc"))

        val silent = snapshot(
            data = drivingData(power = null, hvVoltage = null, hvCurrent = null),
            enginePowerKw = 30,
            hybrid = true,
        )!!
        assertFalse(silent.has("power"))
    }
}
