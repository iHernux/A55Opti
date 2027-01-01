package com.ihernux.a55opti.collector

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings

import com.ihernux.a55opti.engine.AppLocale

enum class AutoBlockerState(val labelTr: String, val labelEn: String) {
    ENABLED("Açık", "On"),
    DISABLED("Kapalı", "Off"),
    UNKNOWN("Kontrol et", "Check");

    fun label(isTr: Boolean = AppLocale.isTurkish()): String = if (isTr) labelTr else labelEn
}

object AutoBlockerHelper {
    private const val SETTING_KEY = "rampart_main_switch_enabled"
    private const val RAMPART_PKG = "com.samsung.android.rampart"
    private const val RAMPART_ACTION = "com.samsung.android.rampart.action.MAIN_SETTING_ACTIVITY"
    private const val RAMPART_ACTIVITY = "com.samsung.android.rampart.ui.MainSettingActivity"
    private const val SHIZUKU_PKG = "moe.shizuku.privileged.api"

    fun fromRawInt(raw: Int?): AutoBlockerState = when (raw) {
        1 -> AutoBlockerState.ENABLED
        0 -> AutoBlockerState.DISABLED
        else -> AutoBlockerState.UNKNOWN
    }

    fun readState(context: Context, shizukuFallbackRaw: Int? = null): AutoBlockerState {
        val local = try {
            Settings.Secure.getInt(context.contentResolver, SETTING_KEY, -1)
        } catch (_: Throwable) {
            -1
        }
        return when {
            local == 1 -> AutoBlockerState.ENABLED
            local == 0 -> AutoBlockerState.DISABLED
            else -> fromRawInt(shizukuFallbackRaw)
        }
    }

    fun canToggleWirelessAdb(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    fun isWifiOn(context: Context): Boolean = try {
        Settings.Global.getInt(context.contentResolver, "wifi_on", 0) != 0
    } catch (_: Throwable) {
        false
    }

    private var owned = false
    @Synchronized fun prepare(context: Context) {
        if (runCatching { Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", -1) }.getOrNull() == 0)
            owned = setWirelessAdbEnabled(context, true)
    }
    @Synchronized fun restore(context: Context): Boolean {
        if (owned && setWirelessAdbEnabled(context, false)) owned = false
        return !owned
    }

    private fun setWirelessAdbEnabled(context: Context, enabled: Boolean): Boolean {
        if (!canToggleWirelessAdb(context)) return false
        return try {
            Settings.Global.putInt(context.contentResolver, "adb_wifi_enabled", if (enabled) 1 else 0)
        } catch (_: Throwable) {
            false
        }
    }

    fun openShizukuApp(context: Context): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PKG)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: return false
        return try {
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Samsung Otomatik Engelleyici ayar ekranini dogrudan acar; olmazsa guvenlik ayarlarina duser.
     */
    fun openAutoBlockerSettings(context: Context): Boolean {
        val candidates = listOf(
            Intent(RAMPART_ACTION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent().setClassName(RAMPART_PKG, RAMPART_ACTIVITY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        for (intent in candidates) {
            val ok = try {
                context.startActivity(intent)
                true
            } catch (_: Throwable) {
                false
            }
            if (ok) return true
        }
        return false
    }
}
