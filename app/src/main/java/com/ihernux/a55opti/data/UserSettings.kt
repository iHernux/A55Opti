package com.ihernux.a55opti.data

import android.content.Context
import com.ihernux.a55opti.engine.EngineThresholds

class UserSettings(context: Context) {
    private val prefs = context.getSharedPreferences("policy", Context.MODE_PRIVATE)
    fun thresholds() = EngineThresholds(
        minForegroundDays = prefs.getInt("days", 3).coerceIn(1, 14),
        minForegroundMs14d = prefs.getInt("minutes", 1).coerceIn(0, 120) * 60000L,
        minLaunches14d = prefs.getInt("starts", 1).coerceIn(0, 30)
    )
    val returnToBlocker get() = prefs.getBoolean("returnToBlocker", false)
    val chargingOnly get() = prefs.getBoolean("charging", true)
    fun save(days: Int, minutes: Int, starts: Int, charging: Boolean, returnAfter: Boolean) {
        prefs.edit().putBoolean("returnToBlocker", returnAfter).putBoolean("charging", charging).putInt("days", days).putInt("minutes", minutes).putInt("starts", starts).apply()
    }
}
