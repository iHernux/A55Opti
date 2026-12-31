package com.ihernux.a55opti.collector

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ihernux.a55opti.R
import com.ihernux.a55opti.engine.AppLocale
import com.ihernux.a55opti.ui.MainActivity

/**
 * Yeniden baslatma sonrasi tek seferlik Oto Engelleyici hatirlatici yardimcisi.
 * Surekli servis yoktur; yalniz kullanici yeniden baslatmayi onayladiginda bayrak kurulur.
 */
object PostRebootAutoBlocker {
    private const val PREFS = "a55opti_prefs"
    private const val KEY_PENDING = "pending_auto_blocker_after_reboot"
    private const val CHANNEL_ID = "a55opti_reboot_ab"
    private const val NOTIFICATION_ID = 4551
    const val EXTRA_OPEN_AUTO_BLOCKER = "com.ihernux.a55opti.OPEN_AUTO_BLOCKER"

    fun setPending(context: Context, pending: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PENDING, pending)
            .apply()
    }

    fun isPending(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_PENDING, false)

    fun clearPending(context: Context) {
        setPending(context, false)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(NOTIFICATION_ID)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showNotification(context: Context) {
        if (!hasNotificationPermission(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val channel = NotificationChannel(
            CHANNEL_ID,
            AppLocale.t("Yeniden Başlatma Hatırlatıcı", "Reboot Reminder"),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = AppLocale.t(
                "Yeniden başlatma sonrası Otomatik Engelleyiciyi geri açma kısayolu",
                "One-tap shortcut to re-enable Auto Blocker after reboot"
            )
        }
        nm.createNotificationChannel(channel)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_AUTO_BLOCKER, true)
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(AppLocale.t("Yeniden başlatma tamamlandı", "Reboot complete"))
            .setContentText(AppLocale.t("Otomatik Engelleyiciyi geri açmak için dokun.", "Tap to re-enable Auto Blocker."))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        nm.notify(NOTIFICATION_ID, notification)
    }
}
