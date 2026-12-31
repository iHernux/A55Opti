package com.ihernux.a55opti.collector

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Yalniz yeniden baslatma oncesi bekleyen bayrak aciksa tek bir bildirim gosterir;
 * aksi halde < 1 ms icinde cikar. Surekli arka plan servisi baslatmaz.
 */
class BootAutoBlockerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!PostRebootAutoBlocker.isPending(context)) return
        AppLanguagePrefs.sync(context)
        PostRebootAutoBlocker.showNotification(context)
    }
}
