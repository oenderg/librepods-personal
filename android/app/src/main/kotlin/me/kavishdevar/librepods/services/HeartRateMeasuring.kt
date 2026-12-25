package me.kavishdevar.librepods.services

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.os.ext.SdkExtensions
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import me.kavishdevar.librepods.core.data.apple.BuddyState
import me.kavishdevar.librepods.core.data.heartrate.HeartRateSample
import me.kavishdevar.librepods.core.devices.AppleDevice
import me.kavishdevar.librepods.core.devices.AppleState
import me.kavishdevar.librepods.core.devices.ComponentStatus
import me.kavishdevar.librepods.core.devices.sensorAccess
import me.kavishdevar.librepods.external.ExternalHrm
import java.time.ZoneId
import kotlin.time.Duration.Companion.minutes
import kotlin.time.toJavaInstant

private const val TAG = "HeartRate"
private const val ACTION_ROUND = "me.kavishdevar.librepods.HEART_RATE_ROUND"

/** Each value once, and when measuring stopped. One collector for both, so that a stop never overtakes the last value. */
internal suspend fun Flow<AppleState>.collectHeartRate(onValue: (HeartRateSample) -> Unit, onStopped: () -> Unit) {
    var last: HeartRateSample? = null
    var wasMeasuring = false
    collect { state ->
        val sample = state.currentHeartRate
        if (sample != null && sample != last) onValue(sample)
        last = sample
        val isMeasuring = state.hrmState != BuddyState.INACTIVE
        if (wasMeasuring && !isMeasuring) onStopped()
        wasMeasuring = isMeasuring
    }
}

/**
 * Calls the coordinator whenever something is due, and passes the values on to the alert and to Health Connect. Those
 * two start nothing themselves.
 */
internal class HeartRateMeasuring(
    private val context: Context,
    private val scope: CoroutineScope,
    private val preferences: () -> AirPodsPreferences,
    private val healthConnect: () -> HealthConnectClient?,
    private val showAlert: (average: Int) -> Unit,
) {
    private val coordinator = ExternalHrm.coordinator
    private val signals = Channel<Unit>(Channel.CONFLATED)

    // What is left has to be written after LibrePodsService stopped, too
    private val exportScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val export = HeartRateExport(::write)

    /** A value, or null once measuring stopped. */
    private val exports = Channel<HeartRateSample?>(Channel.UNLIMITED)

    private val alarm by lazy {
        PendingIntent.getBroadcast(
            context, 0, Intent(ACTION_ROUND).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
    private val alarmManager get() = context.getSystemService(AlarmManager::class.java)
    private val alarmReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            signals.trySend(Unit)
        }
    }

    fun start() {
        ContextCompat.registerReceiver(context, alarmReceiver, IntentFilter(ACTION_ROUND), ContextCompat.RECEIVER_NOT_EXPORTED)
        coordinator.onChange = { signals.trySend(Unit) }
        scope.launch(Dispatchers.IO) {
            while (true) {
                val next = coordinator.update()
                // Coroutines stand still while the phone sleeps
                if (next?.wakesPhone == true) wakeIn(next.inMs) else alarmManager.cancel(alarm)
                if (next == null) signals.receive() else withTimeoutOrNull(next.inMs.coerceAtLeast(MIN_WAIT_MS)) { signals.receive() }
            }
        }
        exportScope.launch { exportAll() }
    }

    fun stop() {
        coordinator.onChange = null
        alarmManager.cancel(alarm)
        runCatching { context.unregisterReceiver(alarmReceiver) }
        exports.trySend(null)
        exports.close()
    }

    fun observe(device: AppleDevice) {
        scope.launch {
            combine(
                device.connectionState,
                device.state.map { state ->
                    listOf(
                        state.hrmState,
                        state.componentState.any { it.status == ComponentStatus.IN_EAR },
                        state.sensorAccess,
                        ExternalHrm.isOtherPlaying(state),
                    )
                }.distinctUntilChanged(),
                ::Pair,
            ).collect { signals.trySend(Unit) }
        }
        scope.launch {
            val alert = HeartRateAlert()
            device.state.collectHeartRate(
                onValue = { sample ->
                    // First, since the coordinator may stop measuring with this value
                    if (canSave()) exports.trySend(sample)
                    coordinator.onHeartRate()
                    val settings = device.settings.value
                    alert.check(sample, settings.hrmAlertEnabled, settings.hrmAlertThreshold)?.let(showAlert)
                },
                onStopped = { exports.trySend(null) },
            )
        }
    }

    /** Can be later while the phone sleeps: exact alarms would need a permission. */
    private fun wakeIn(ms: Long) =
        alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + ms, alarm)

    private fun canSave() = preferences().saveToHealthConnect &&
        SdkExtensions.getExtensionVersion(Build.VERSION_CODES.UPSIDE_DOWN_CAKE) >= 7 &&
        context.checkSelfPermission(HealthPermission.getWritePermission(HeartRateRecord::class)) == PackageManager.PERMISSION_GRANTED

    private suspend fun exportAll() {
        var retries: Job? = null
        for (sample in exports) {
            if (sample != null) {
                export.add(sample, forApps = coordinator.isMeasuringForApps)
                continue
            }
            retries?.cancel()
            if (export.finish()) continue
            retries = exportScope.launch {
                do {
                    delay(RetryInterval)
                } while (!export.retry())
            }
        }
    }

    private suspend fun write(minutes: List<HeartRateMinute>): Boolean {
        // Without the permission there's nothing to wait for
        if (!canSave()) return true
        val client = healthConnect() ?: return true
        return try {
            client.insertRecords(minutes.map { it.toRecord() })
            Log.i(TAG, "wrote ${minutes.size} records with ${minutes.sumOf { it.samples.size }} values to Health Connect")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Health Connect refused ${minutes.size} records, trying again later", e)
            false
        }
    }

    private fun HeartRateMinute.toRecord(): HeartRateRecord {
        val start = samples.first().timestamp.toJavaInstant()
        // The end has to be after the start, also with a single value
        val end = samples.last().timestamp.toJavaInstant().plusMillis(1)
        val zone = ZoneId.systemDefault().rules
        return HeartRateRecord(
            startTime = start,
            startZoneOffset = zone.getOffset(start),
            endTime = end,
            endZoneOffset = zone.getOffset(end),
            samples = samples.map { HeartRateRecord.Sample(it.timestamp.toJavaInstant(), it.bpm.toLong()) },
            metadata = Metadata.autoRecorded(
                device = Device(type = Device.TYPE_HEARABLE),
                clientRecordId = id,
                clientRecordVersion = version,
            ),
        )
    }

    private companion object {
        const val MIN_WAIT_MS = 50L
        val RetryInterval = 5.minutes
    }
}
