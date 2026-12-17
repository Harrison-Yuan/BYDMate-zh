package com.dika.app.data.remote

import android.util.Log
import com.dika.app.data.autoservice.BatteryReading
import com.dika.app.data.autoservice.ChargingReading
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.round

/**
 * The live-telemetry JSON one tick hands to the user's webhook.
 *
 * Built once per tick so a caller fanning the snapshot out does not repeat the autoservice
 * reads; position is added per target behind that target's own toggle (see
 * [com.dika.app.service.withLocation]).
 *
 * Power sign: BYD instantaneous power is already consumption-positive — charging and
 * regeneration come back negative. It goes out as read, never inverted.
 *
 * GPS is deliberately absent from the base payload: position only leaves the car when the
 * user opted into it for that specific sink, so a payload without the toggle never carries it.
 */
internal object TelemetrySnapshot {
    private const val TAG = "TelemetrySnapshot"

    // Gun-state values that mean the car is on a DC fast charger.
    // 3=DC, 4=AC_DC (combo CCS), 5=VTOL — all bypass the onboard AC charger.
    private val DCFC_GUN_STATES = setOf(3, 4, 5)
    // Sanity envelope for ENG_POW. Leopard 3 worst case: ~250 kW discharge
    // on launch, ~150 kW DC charge. [-300, +500] covers it with margin;
    // anything beyond is a sentinel or Parcel parse glitch.
    private const val POWER_MIN_KW = -300
    private const val POWER_MAX_KW = 500
    // Traction-battery envelope on a 400 V pack. Below 200 V the reading is a sentinel or a
    // BMS that is not talking, not a live bus.
    private const val HV_VOLT_MIN = 200
    private const val HV_VOLT_MAX = 900
    private const val HV_AMP_MAX = 2000.0
    // Climate set point range of the DiLink dial; anything outside is not a set point.
    private const val HVAC_SETPOINT_MIN = 15
    private const val HVAC_SETPOINT_MAX = 32

    /**
     * @return null when SOC is missing — the one field a telemetry sample cannot do without.
     *
     * @param data Live DiPars snapshot. SOC must be present — without it there is
     *             no payload (null is returned).
     * @param nominalCapacityKwh Nominal battery capacity (user setting; 72.9 on
     *                           Leopard 3). Sent as `capacity` so a receiver can
     *                           translate SOC% to kWh. We do NOT use the DiPars
     *                           `batteryCapacityKwh` field — on Leopard 3 it
     *                           returns ~4.5 (not nominal capacity).
     * @param battery Optional autoservice battery snapshot (Leopard 3 only).
     *                Adds `soh` when SoH is readable.
     * @param charging Optional autoservice charging snapshot (Leopard 3 only).
     *                 Adds `is_dcfc` and `kwh_charged` when readable.
     * @param carModel Optional car-model name from settings; omitted when blank.
     * @param hybrid Whether the car is a DM-i. A hybrid sends pack power only.
     * @param enginePowerKw Optional live battery power from autoservice ENG_POW
     *                     (fid 339738656, dev=1012, tx=5). When present takes
     *                     priority over `data.power` — autoservice reads
     *                     battery-side draw directly, while DiPars `power` is
     *                     motor mechanical and often null in reduced-payload
     *                     mode on Leopard 3.
     * @param sampleTimeMs Wall-clock time at which the snapshot was captured
     *                    (epoch millis). Used for the `utc` field so a receiver
     *                    plots samples at the moment of measurement, not at the
     *                    moment our HTTP call lands. Defaults to now when null.
     */
    @Suppress("LongParameterList") // mirrors the inputs of one telemetry sample
    fun build(
        data: DiParsData,
        nominalCapacityKwh: Double,
        battery: BatteryReading?,
        charging: ChargingReading?,
        carModel: String?,
        hybrid: Boolean,
        enginePowerKw: Int? = null,
        sampleTimeMs: Long? = null,
    ): JSONObject? {
        val soc = data.soc ?: return null

        val telemetry = JSONObject()
        val utc = (sampleTimeMs ?: System.currentTimeMillis()) / 1000L
        telemetry.put("utc", utc)
        telemetry.put("soc", soc)

        data.speed?.let { telemetry.put("speed", it) }
        // Power priority: autoservice ENG_POW > DiPars data.power > 0.
        // A receiver rates data accuracy by samples-per-10s of each field;
        // dropping `power` when both sources are dead pulls accuracy to
        // ~12%. We always send the field (0 when sources are unavailable)
        // and tag the chosen source in logcat so a missing live source
        // shows up as `power_source=zero_fallback`, distinct from a
        // genuine 0 kW snapshot during coast/standstill.
        // On a DM-i only the pack power (V × A) goes out: never the motor's ENG_POW, DiPars or 0.
        val sanePower = enginePowerKw?.takeIf { !hybrid && it in POWER_MIN_KW..POWER_MAX_KW }
        val isChargingNow = isCharging(data, charging)
        // Traction battery V/A. Our hvCurrent already follows the consumption-positive
        // convention — discharge positive, charge negative (FidMap: «negative = charging», #153)
        // — so the reading goes out as it is read.
        val hvVolt = data.hvVoltage?.takeIf { it in HV_VOLT_MIN..HV_VOLT_MAX }
        val hvAmp = data.hvCurrent?.takeIf { it.isFinite() && abs(it) <= HV_AMP_MAX }
        // ENG_POW is the MOTOR, so it reads 0 on a charging car. With V and A in hand the real
        // input power is known, and a receiver wants input negative.
        val chargePowerKw = if (isChargingNow && hvVolt != null && hvAmp != null) {
            -(abs(hvVolt * hvAmp) / 1000.0).let { kw -> round(kw * 10) / 10 }
        } else null
        // On a DM-i V × A is the pack power.
        val hybridPowerKw = if (hybrid && hvVolt != null && hvAmp != null) {
            (hvVolt * hvAmp / 1000.0).let { kw -> round(kw * 10) / 10 }
        } else null
        val powerKw: Double? =
            if (hybrid) chargePowerKw ?: hybridPowerKw else chargePowerKw ?: sanePower?.toDouble() ?: data.power ?: 0.0
        val powerSource = when {
            chargePowerKw != null -> "hv_charging"
            hybridPowerKw != null -> "hv_hybrid"
            hybrid -> "none"
            sanePower != null -> "autoservice"
            data.power != null -> "diplus"
            else -> "zero_fallback"
        }
        powerKw?.let { telemetry.put("power", it) }
        hvVolt?.let { telemetry.put("voltage", it) }
        hvAmp?.let { telemetry.put("current", it) }
        // Climate set point — what the driver asked for, not the cabin reading.
        data.acTemp?.takeIf { it in HVAC_SETPOINT_MIN..HVAC_SETPOINT_MAX }?.let {
            telemetry.put("hvac_setpoint", it)
        }
        Log.d(TAG, "power=$powerKw source=$powerSource hv=$hvVolt/$hvAmp")

        data.avgBatTemp?.let { telemetry.put("batt_temp", it) }
        data.exteriorTemp?.let { telemetry.put("ext_temp", it) }
        telemetry.put("capacity", nominalCapacityKwh)
        data.mileage?.let { telemetry.put("odometer", it) }
        data.insideTemp?.let { telemetry.put("cabin_temp", it) }
        data.tirePressFL?.let { telemetry.put("tire_pressure_fl", it) }
        data.tirePressFR?.let { telemetry.put("tire_pressure_fr", it) }
        data.tirePressRL?.let { telemetry.put("tire_pressure_rl", it) }
        data.tirePressRR?.let { telemetry.put("tire_pressure_rr", it) }

        telemetry.put("is_charging", if (isChargingNow) 1 else 0)
        data.gear?.let { telemetry.put("is_parked", if (it == 1) 1 else 0) }

        // Autoservice-only enrichment — Leopard 3 etc. SoH lets a receiver derate
        // nominal capacity by battery aging; is_dcfc separates fast-charge
        // sessions from AC; kwh_charged shows session progress.
        charging?.let { c ->
            c.gunConnectState?.let { gun ->
                telemetry.put("is_dcfc", if (gun in DCFC_GUN_STATES) 1 else 0)
            }
            // -1.0f is the autoservice "no value" sentinel — drop it.
            // .toDouble() is required: Android's JSONObject only exposes
            // put(String, double) — there is no put(String, float). On JVM
            // the desktop org.json has the float overload, so this lands as
            // NoSuchMethodError only at runtime on the device.
            c.chargingCapacityKwh?.takeIf { it >= 0f }?.let {
                telemetry.put("kwh_charged", it.toDouble())
            }
        }
        battery?.sohPercent?.takeIf { it in 0f..100f }?.let {
            telemetry.put("soh", it.toDouble())
        }

        carModel?.trim()?.takeIf { it.isNotEmpty() }?.let { telemetry.put("car_model", it) }

        return telemetry
    }

    /**
     * Charging detection: only physical-gun signals. Whitelist autoservice
     * `gunConnectState` to {2=AC, 3=DC, 4=AC_DC, 5=VTOL} — anything else
     * (incl. 0 sentinel from cold-start window and 1=NONE) means not plugged
     * in. DiPars `chargeGunState == 2` is the same physical signal on
     * non-Leopard 3 builds.
     *
     * We deliberately do NOT use `power < 0` (regenerative braking gives
     * negative motor power but is not charging) or `chargingStatus > 0`
     * (firmware-specific values that fire spuriously on idle).
     */
    private fun isCharging(data: DiParsData, charging: ChargingReading?): Boolean {
        charging?.gunConnectState?.let { gun ->
            if (gun in DCFC_GUN_STATES || gun == 2) return true
        }
        if (data.chargeGunState == 2) return true
        return false
    }
}
