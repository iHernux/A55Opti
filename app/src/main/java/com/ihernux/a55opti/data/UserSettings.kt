package com.ihernux.a55opti.data

import android.content.Context
import com.ihernux.a55opti.engine.EngineThresholds

class UserSettings(context: Context) {
    private val prefs = context.getSharedPreferences("policy", Context.MODE_PRIVATE)
    fun thresholds(): EngineThresholds {
        val days = prefs.getInt("days", 3)
        val minutes = prefs.getInt("minutes", 1)
        val starts = prefs.getInt("starts", 1)
        if (!prefs.getBoolean("visitsPolicy", false) && days == 3 && minutes == 1 && starts == 1) {
            return EngineThresholds()
        }
        return EngineThresholds(
            minForegroundDays = days.coerceIn(1, 14),
            minForegroundMs14d = minutes.coerceIn(1, 120) * 60000L,
            minLaunches14d = starts.coerceIn(1, 30)
        )
    }
    val returnToBlocker get() = prefs.getBoolean("returnToBlocker", false)
    val chargingOnly get() = prefs.getBoolean("charging", true)
    fun save(days: Int, minutes: Int, starts: Int, charging: Boolean, returnAfter: Boolean) {
        prefs.edit().putBoolean("visitsPolicy", true).putBoolean("returnToBlocker", returnAfter).putBoolean("charging", charging).putInt("days", days).putInt("minutes", minutes).putInt("starts", starts).apply()
    }
}
