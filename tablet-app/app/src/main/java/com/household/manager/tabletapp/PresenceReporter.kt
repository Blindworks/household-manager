package com.household.manager.tabletapp

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Meldet Präsenz-Wechsel an das Household-Manager-Backend im LAN und sendet
 * zusätzlich einen periodischen Heartbeat mit dem letzten Zustand. Fehler
 * werden nur geloggt — die Display-Logik funktioniert vollständig offline.
 * Every report also carries the battery level when Android knows it. The answer says whether
 * night rest applies ([onNightRest], called on a background thread); without a usable answer the
 * last known state stays.
 */
class PresenceReporter(
    private val settings: AppSettings,
    private val scope: CoroutineScope,
    private val battery: () -> BatteryStatus?,
    private val onNightRest: (NightRest) -> Unit,
    private val heartbeatIntervalMs: Long = 60_000,
    private val nightHeartbeatIntervalMs: Long = 5_000
) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var lastPresent: Boolean? = null

    @Volatile
    private var nightRestActive = false

    fun reportPresence(present: Boolean) {
        lastPresent = present
        scope.launch(Dispatchers.IO) { post(present) }
    }

    fun startHeartbeat() {
        scope.launch(Dispatchers.IO) {
            var waitedMs = 0L
            while (isActive) {
                delay(nightHeartbeatIntervalMs)
                waitedMs += nightHeartbeatIntervalMs
                if (waitedMs >= currentIntervalMs()) {
                    waitedMs = 0
                    lastPresent?.let { post(it) }
                }
            }
        }
    }

    /** Somebody looking at the tablet at night may lift the night rest, that must arrive quickly. */
    private fun currentIntervalMs(): Long =
        if (nightRestActive && lastPresent == true) nightHeartbeatIntervalMs else heartbeatIntervalMs

    private fun post(present: Boolean) {
        val url = "${settings.backendBaseUrl}/v1/tablet-presence/${settings.tabletId}"
        val body = buildPayload(present, readBattery()).toRequestBody("application/json".toMediaType())
        val builder = Request.Builder().url(url).post(body)
        if (settings.apiToken.isNotBlank()) {
            builder.addHeader("X-API-Token", settings.apiToken)
        }
        try {
            client.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Backend antwortete mit ${response.code} auf $url")
                    return
                }
                NightRest.parse(response.body?.string().orEmpty())?.let {
                    nightRestActive = it.active
                    onNightRest(it)
                }
            }
        } catch (ex: Exception) {
            Log.w(TAG, "Präsenz-Meldung fehlgeschlagen: ${ex.message}")
        }
    }

    /** A battery problem must never suppress the presence report. */
    private fun readBattery(): BatteryStatus? = try {
        battery()
    } catch (ex: Exception) {
        Log.w(TAG, "Battery level not readable: ${ex.message}")
        null
    }

    companion object {
        private const val TAG = "PresenceReporter"

        fun buildPayload(present: Boolean, battery: BatteryStatus?): String =
            if (battery == null) """{"present":$present}"""
            else """{"present":$present,"batteryPercent":${battery.percent},"charging":${battery.charging}}"""
    }
}
