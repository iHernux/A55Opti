package com.ihernux.a55opti.collector

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.ihernux.a55opti.engine.AppLocale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

sealed class ShizukuStatus {
    data object Ready : ShizukuStatus()
    data class PermissionRequired(val message: String) : ShizukuStatus()
    data class Unavailable(val reason: String) : ShizukuStatus()
}

data class ShizukuReadOnlyDump(
    val dexoptRaw: String,
    val thermalRaw: String,
    val systemUiGfxRaw: String = "",
    val hardwareHealthRaw: String = "",
    val autoBlockerState: Int? = null
)

class ShizukuReadOnlyBridge(private val context: Context) {
    private val serviceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, ReadOnlyShellService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("opti_shell")
            .debuggable(false)
            .version(10)
    }

    fun getStatus(): ShizukuStatus {
        return try {
            if (!Shizuku.pingBinder()) {
                ShizukuStatus.Unavailable(AppLocale.t("Shizuku servisi çalışmıyor.", "Shizuku service is not running."))
            } else if (Shizuku.isPreV11()) {
                ShizukuStatus.Unavailable(AppLocale.t("Shizuku sürümü eski (v11+ gerekli).", "Shizuku is outdated (v11+ required)."))
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                ShizukuStatus.Ready
            } else if (Shizuku.shouldShowRequestPermissionRationale()) {
                ShizukuStatus.PermissionRequired(AppLocale.t("Shizuku izni reddedildi; ayarlardan izin verin.", "Shizuku permission denied; allow in settings."))
            } else {
                ShizukuStatus.PermissionRequired(AppLocale.t("Shizuku erişim izni verilmedi.", "Shizuku permission not granted."))
            }
        } catch (e: Throwable) {
            ShizukuStatus.Unavailable(AppLocale.t("Shizuku kullanılamıyor (${e.javaClass.simpleName}).", "Shizuku unavailable (${e.javaClass.simpleName})."))
        }
    }

    fun requestPermission(requestCode: Int) {
        try {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
                Shizuku.requestPermission(requestCode)
            }
        } catch (_: Throwable) {
            // Shizuku yoksa sessizce Normal modda kalinir.
        }
    }

    suspend fun <T> withService(block: suspend (IReadOnlyShellService) -> T): T? {
        if (getStatus() != ShizukuStatus.Ready) return null

        val binderDeferred = CompletableDeferred<IReadOnlyShellService?>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                binderDeferred.complete(IReadOnlyShellService.Stub.asInterface(service))
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                if (!binderDeferred.isCompleted) binderDeferred.complete(null)
            }
        }

        return try {
            Shizuku.bindUserService(serviceArgs, connection)
            val svc = withTimeoutOrNull(5_000L) { binderDeferred.await() } ?: return null
            block(svc)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: IllegalStateException) {
            throw e
        } catch (_: Exception) {
            null
        } finally {
            try {
                Shizuku.unbindUserService(serviceArgs, connection, true)
            } catch (_: Throwable) {
                // Baglanti zaten kapanmis olabilir.
            }
        }
    }

    suspend fun fetchReadOnlyDump(): ShizukuReadOnlyDump? = withService { svc ->
        val dexopt = svc.dumpPackageDexopt().orEmpty()
        val thermal = svc.dumpThermalStatus().orEmpty()
        val gfx = svc.dumpSystemUiGfxInfo().orEmpty()
        val hw = try {
            svc.dumpHardwareHealth().orEmpty()
        } catch (_: Throwable) {
            ""
        }
        val abState = try {
            svc.readAutoBlockerState()
        } catch (_: Throwable) {
            -1
        }
        if (dexopt.startsWith("ERR:") || dexopt.isBlank()) null
        else ShizukuReadOnlyDump(
            dexoptRaw = dexopt,
            thermalRaw = thermal,
            systemUiGfxRaw = gfx,
            hardwareHealthRaw = hw,
            autoBlockerState = if (abState == 0 || abState == 1) abState else null
        )
    }

    suspend fun rebootDevice(): Boolean = withService { svc ->
        try {
            svc.rebootDevice() == 0
        } catch (_: Throwable) {
            false
        }
    } == true

    companion object {
        fun parseThermalStatus(rawDump: String): Int? {
            if (rawDump.isBlank() || rawDump.startsWith("ERR:")) return null
            val match = Regex("Thermal Status:\\s*(\\d+)", RegexOption.IGNORE_CASE).find(rawDump)
            return match?.groupValues?.get(1)?.toIntOrNull()
        }
    }
}
