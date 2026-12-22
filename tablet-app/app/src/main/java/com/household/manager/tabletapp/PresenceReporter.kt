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
 * Every report also carries the battery level when Android knows it.
 */
class PresenceReporter(
    private val settings: AppSettings,
    private val scope: CoroutineScope,
    private val battery: () -> BatteryStatus?,
    private val heartbeatIntervalMs: Long = 60_000
) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var lastPresent: Boolean? = null

    fun reportPresence(present: Boolean) {
        lastPresent = present
        scope.launch(Dispatchers.IO) { post(present) }
    }

    fun startHeartbeat() {
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(heartbeatIntervalMs)
                lastPresent?.let { post(it) }
            }
        }
    }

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
