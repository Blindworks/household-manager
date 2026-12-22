package com.household.manager.tabletapp

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

/** Battery level in percent and whether the tablet is on external power. */
data class BatteryStatus(val percent: Int, val charging: Boolean)

/** Reads the current battery status from Android's sticky broadcast; needs no permission. */
class BatteryReader(private val context: Context) {

    fun read(): BatteryStatus? {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        return toStatus(
            intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
            intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1),
            intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        )
    }

    companion object {
        /** Null when Android does not know the level, so nothing is guessed. */
        fun toStatus(level: Int, scale: Int, plugged: Int): BatteryStatus? {
            if (level < 0 || scale <= 0 || level > scale) return null
            return BatteryStatus(level * 100 / scale, plugged != 0)
        }
    }
}
