package com.household.manager.tabletapp

import org.json.JSONException
import org.json.JSONObject

/**
 * Night rest as decided by the backend: while [active] only a touch wakes the display, then
 * at [brightness] (0..1).
 */
data class NightRest(val active: Boolean, val brightness: Float) {

    companion object {
        val OFF = NightRest(active = false, brightness = 1f)

        /** Answer to a presence report; null when it says nothing usable (e.g. an older backend). */
        fun parse(body: String): NightRest? = try {
            val json = JSONObject(body)
            val percent = json.getInt("brightnessPercent").coerceIn(1, 100)
            NightRest(json.getBoolean("active"), percent / 100f)
        } catch (ex: JSONException) {
            null
        }
    }
}
