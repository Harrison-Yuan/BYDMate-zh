package com.dika.app.data.remote

/**
 * Pure adaptive cadence for the live telemetry sends.
 *
 * State precedence: CHARGING > PARKED > DRIVING. Charging always wins when
 * the gun is connected, because losing fast-charge SOC samples is the single
 * most visible degradation on a charge curve.
 *
 * Intervals are tuned to what a receiver can actually use:
 *  - DRIVING — 1 s. A power/speed series is only worth plotting while the car moves,
 *    and a dashboard watching a trip needs a live trace, not a dot a minute apart.
 *  - CHARGING — 8 s. A fast charge moves SOC by a percent every couple of minutes, so
 *    a tenth of the driving rate already resolves the curve while keeping the radio free.
 *  - PARKED — 30 s. Nothing changes; the interval only keeps the session alive, so the
 *    cheapest cadence that still proves the car is reachable wins.
 */
object TelemetryCadence {

    enum class TelemetryState { DRIVING, CHARGING, PARKED }

    fun classify(charging: Boolean, parked: Boolean): TelemetryState = when {
        charging -> TelemetryState.CHARGING
        parked -> TelemetryState.PARKED
        else -> TelemetryState.DRIVING
    }

    fun intervalSec(state: TelemetryState): Int = when (state) {
        TelemetryState.DRIVING -> 1
        TelemetryState.CHARGING -> 8
        TelemetryState.PARKED -> 30
    }

    /**
     * Classify from DiPars-only signals — cheap per-tick check that avoids
     * an autoservice ADB read just to pick a cadence.
     *
     * Charging: gun whitelist {2=AC, 3=DC, 4=AC_DC, 5=VTOL} mirrors
     * `DCFC_GUN_STATES` in TelemetrySnapshot. On Leopard 3 DiPars only
     * emits 0/1/2; the wider set covers other firmwares.
     *
     * Parked: `gear == 1` is the existing is_parked semantic. Null gear is
     * the DiPars reduced-payload case — collapse to PARKED unless we have
     * non-zero `speed`, which means the car is actually moving even when
     * the gear field went silent. Speed is used ONLY as the null-gear
     * fallback, not as a primary signal — gear remains authoritative when
     * present.
     */
    fun classifyFromDiPars(data: com.dika.app.data.remote.DiParsData): TelemetryState {
        val charging = data.chargeGunState in CHARGING_GUN_STATES
        val gear = data.gear
        val parked = when {
            gear == 1 -> true
            gear != null -> false
            else -> (data.speed ?: 0) <= 0
        }
        return classify(charging = charging, parked = parked)
    }

    private val CHARGING_GUN_STATES = setOf(2, 3, 4, 5)
}
