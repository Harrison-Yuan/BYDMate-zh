package com.dika.app.service

import android.location.Location
import android.util.Log
import com.dika.app.data.autoservice.LogThrottle
import com.dika.app.data.nativestack.VehicleKind
import com.dika.app.data.nativestack.VehicleKindMonitor
import com.dika.app.data.remote.DiParsData
import com.dika.app.data.remote.SendTally
import com.dika.app.data.remote.TelemetryCadence
import com.dika.app.data.remote.TelemetrySnapshot
import com.dika.app.data.remote.WebhookTelemetryClient
import com.dika.app.data.repository.SettingsRepository
import com.dika.app.service.TrackingService.Companion.locationForTelemetry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Posts the car's live telemetry to the user's own webhook, once per [TelemetryCadence] tick.
 */
class LiveTelemetrySender(
    private val settingsRepository: SettingsRepository,
    private val serviceScope: CoroutineScope,
    private val autoserviceClient: com.dika.app.data.autoservice.AutoserviceClient,
    private val vehicleKindMonitor: VehicleKindMonitor,
    private val webhookTelemetryClient: WebhookTelemetryClient,
) {
    private val telemetryLock = Any()
    @Volatile private var lastTelemetryMs: Long = 0L
    // Prevents two telemetry sends from overlapping: a slow ADB read can take
    // hundreds of ms, and stacking sends would burn the same in-flight ENG_POW
    // read across two parallel coroutines.
    private val sendInFlight = AtomicBoolean(false)
    // Sends between two summary lines, and the 10-min sample of a send's contents.
    private val tally = SendTally()
    private val logThrottle = LogThrottle(SendTally.WINDOW_MS)
    // Last cadence state we logged. A trip log has to show the moment the app decided
    // the car stood still — the interval change is otherwise invisible from the outside.
    @Volatile private var lastTelemetryState: TelemetryCadence.TelemetryState? = null
    // User endpoints go down for days (VPS off, tunnel gone). Flat 60 s after any
    // failure — a dead URL then costs one request per minute instead of one per
    // second while driving, and a growing backoff would only hide it coming back.
    @Volatile private var webhookCooldownUntilMs: Long = 0L
    // The service's location bus: the same flow TrackingService.lastLocation exposes.
    private val _lastLocation: StateFlow<Location?> = TrackingService.lastLocation

    /**
     * Sends one telemetry sample, at the adaptive rate of [TelemetryCadence]: 1 s while driving,
     * 8 s on a charger, 30 s parked. One rate for all three makes no sense — the driving window is
     * the only one that needs 1 Hz, and on a charge it is the SOC curve that has to stay readable
     * while nothing at all changes once the car is standing.
     *
     * Single-flight on [sendInFlight] keeps two ticks from overlapping: the POST (and, in the
     * CHARGING window, the battery/charging autoservice snapshots) can take a few hundred ms, and
     * a queue of parallel sends would fill the radio and scramble the cadence gate below.
     *
     * The cadence timestamp advances only on a delivered sample, so a send that was skipped or
     * failed is retried on the next tick. After any failure we refuse to send for 60 s.
     */
    @Suppress("ReturnCount")
    fun maybeSendTelemetry(data: DiParsData, nowMs: Long) {
        if (!sendInFlight.compareAndSet(false, true)) return
        // Capture the snapshot timestamp BEFORE the network round-trip so the
        // `utc` field matches the moment of sampling, not delivery.
        val snapshotMs = nowMs
        serviceScope.launch {
            try {
                val webhookUrl = settingsRepository.getString(
                    SettingsRepository.KEY_WEBHOOK_URL,
                    ""
                ).trim()
                // Snapshot URL and secret together: the settings reads below suspend, and a
                // settings edit mid-tick must not pair a stale URL with a fresh secret.
                val webhookSecret = settingsRepository.getString(
                    SettingsRepository.KEY_WEBHOOK_SECRET,
                    ""
                )
                val webhookOn = settingsRepository.getString(
                    SettingsRepository.KEY_WEBHOOK_ENABLED,
                    "false"
                ) == "true" && webhookUrl.isNotEmpty()

                if (!webhookOn) return@launch

                val state = TelemetryCadence.classifyFromDiPars(data)
                val intervalSec = TelemetryCadence.intervalSec(state)
                val intervalMs = intervalSec * 1000L
                if (state != lastTelemetryState) {
                    Log.i(TAG, "Telemetry state: ${lastTelemetryState ?: "-"} -> $state " +
                        "(gear=${data.gear} speed=${data.speed} gun=${data.chargeGunState})")
                    lastTelemetryState = state
                }
                synchronized(telemetryLock) {
                    if (snapshotMs - lastTelemetryMs < intervalMs) return@launch
                }

                if (snapshotMs < webhookCooldownUntilMs) {
                    Log.d(TAG, "Webhook cooldown active, skip (until ${webhookCooldownUntilMs - snapshotMs}ms)")
                    return@launch
                }

                val carModel = settingsRepository.getString(
                    SettingsRepository.KEY_CAR_MODEL_NAME,
                    ""
                ).trim().takeIf { it.isNotEmpty() }
                val webhookSendLocation = settingsRepository.getString(
                    SettingsRepository.KEY_WEBHOOK_SEND_LOCATION,
                    "false"
                ) == "true"

                // Best-effort autoservice enrichment. Snapshots are heavier
                // (multiple fids) — only read them in CHARGING window where
                // is_dcfc / kwh_charged actually matter. In DRIVING we still
                // want ENG_POW every tick.
                val readSnapshots = state == TelemetryCadence.TelemetryState.CHARGING
                val battery = if (readSnapshots) {
                    runCatching { autoserviceClient.readBatterySnapshot() }.getOrNull()
                } else null
                val charging = if (readSnapshots) {
                    runCatching { autoserviceClient.readChargingSnapshot() }.getOrNull()
                } else null
                // ENG_POW: reused from this tick's already-fetched snapshot instead of
                // a dedicated ADB read per send (FidMap "power" = dev 1012 / fid 339738656).
                // May be up to one poll tick stale, fine at
                // 1 Hz. Null → client falls back to DiPars power.
                val enginePowerKw: Int? = data.power?.toInt()

                val telemetry = TelemetrySnapshot.build(
                    data = data,
                    nominalCapacityKwh = settingsRepository.getBatteryCapacity(),
                    battery = battery,
                    charging = charging,
                    carModel = carModel,
                    hybrid = vehicleKindMonitor.kind.value == VehicleKind.HYBRID,
                    enginePowerKw = enginePowerKw,
                    sampleTimeMs = snapshotMs,
                ) ?: return@launch

                // Position goes out only behind the webhook's own opt-in toggle, off by default:
                // a coordinate the user never asked for is a leak, and a stale one is worse than
                // none. Gate against the clock now, not snapshotMs: the settings and autoservice
                // reads above suspend, and a fix that arrived meanwhile is newer than the snapshot.
                val location = locationForTelemetry(
                    webhookSendLocation, _lastLocation.value, System.currentTimeMillis(),
                )
                // A sample send every 10 min plus the tally below: without them a trip log shows
                // nothing between two webhook failures, and «no data» has no diagnosis. A line
                // per send was thousands an hour.
                if (logThrottle.shouldLog("send")) {
                    Log.i(TAG, "Webhook send: state=$state interval=${intervalSec}s " +
                        "gear=${data.gear} speed=${data.speed} soc=${data.soc} " +
                        "hv=${data.hvVoltage ?: "-"}/${data.hvCurrent ?: "-"} " +
                        "setpoint=${data.acTemp ?: "-"} gps=${location != null}")
                }
                val sentAtMs = System.currentTimeMillis()
                webhookTelemetryClient.send(
                    url = webhookUrl,
                    secret = webhookSecret,
                    telemetry = WebhookHybridFields.addTo(withLocation(telemetry, location), data),
                ).onSuccess {
                    webhookCooldownUntilMs = 0L
                    tally.record(true, System.currentTimeMillis() - sentAtMs, System.currentTimeMillis())
                        ?.let { line -> Log.i(TAG, "Webhook $line") }
                    synchronized(telemetryLock) {
                        lastTelemetryMs = snapshotMs
                    }
                }.onFailure { e ->
                    webhookCooldownUntilMs = System.currentTimeMillis() + 60_000L
                    tally.record(false, System.currentTimeMillis() - sentAtMs, System.currentTimeMillis())
                        ?.let { line -> Log.i(TAG, "Webhook $line") }
                    Log.w(TAG, "Webhook: ${e.message}, cooldown 60 s")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Telemetry webhook: ${e.message}")
            } finally {
                sendInFlight.set(false)
            }
        }
    }

    companion object {
        private const val TAG = "TrackingService"
    }
}
