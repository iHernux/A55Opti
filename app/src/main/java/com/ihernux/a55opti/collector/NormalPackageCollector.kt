package com.ihernux.a55opti.collector

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import com.ihernux.a55opti.engine.OptimizationEngine
import android.os.Process
import android.os.SystemClock
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import com.ihernux.a55opti.engine.Exclusion
import com.ihernux.a55opti.engine.UsageTimeline
import com.ihernux.a55opti.engine.UsageBucket
import com.ihernux.a55opti.engine.UsageResult
import com.ihernux.a55opti.engine.HardwareHealthParser
import com.ihernux.a55opti.engine.HardwareHealthSnapshot
import com.ihernux.a55opti.engine.RawPackageInfo
import java.io.File
import java.time.Instant
import java.time.ZoneId

data class BatterySnapshot(
    val levelPct: Int?,
    val tempC: Double?,
    val charging: Boolean = false
)

internal data class NormalCollectionResult(
    val packages: List<RawPackageInfo>,
    val usage: UsageResult,
    val usageAccessGranted: Boolean,
    val battery: BatterySnapshot
)

class NormalPackageCollector(private val context: Context) {

    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    internal fun collect(nowMs: Long = System.currentTimeMillis(), usageDays: Int = 14,
                         exclusions: Map<String, List<Exclusion>> = emptyMap(), onPackages: (Int, Int) -> Unit = { _, _ -> }): NormalCollectionResult {
        val pm = context.packageManager
        val installed = pm.getInstalledPackages(0)

        val keyboardPackages = collectKeyboardPackages()
        val accessibilityPackages = collectAccessibilityPackages()
        val widgetPackages = collectWidgetPackages()
        val activeInstallPackages = collectActiveInstallPackages()
        val launcherPackages = collectHomeLauncherPackages(pm)

        val rawPackages = installed.mapIndexedNotNull { index, pkgInfo ->
            if (index % 8 == 0) onPackages(index, installed.size)
            val appInfo = pkgInfo.applicationInfo ?: return@mapIndexedNotNull null
            val pkgName = pkgInfo.packageName
            val flags = appInfo.flags
            val isSystem = (flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val isUpdatedSystem = (flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            val isVmSafeMode = (flags and ApplicationInfo.FLAG_VM_SAFE_MODE) != 0
            val isDebuggable = (flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            @Suppress("DEPRECATION")
            val isGame = (appInfo.category == ApplicationInfo.CATEGORY_GAME) ||
                ((flags and ApplicationInfo.FLAG_IS_GAME) != 0)
            val versionCode = pkgInfo.longVersionCode
            val hasLaunch = pm.getLaunchIntentForPackage(pkgName) != null

            RawPackageInfo(
                packageName = pkgName,
                label = try {
                    appInfo.loadLabel(pm).toString()
                } catch (_: Throwable) {
                    pkgName
                },
                uid = appInfo.uid,
                isSystem = isSystem,
                isUpdatedSystem = isUpdatedSystem,
                isEnabled = appInfo.enabled,
                isVmSafeMode = isVmSafeMode,
                isDebuggable = isDebuggable,
                isGame = isGame,
                isKeyboard = pkgName in keyboardPackages,
                isAccessibilityService = pkgName in accessibilityPackages,
                isWidgetProvider = pkgName in widgetPackages,
                isActiveInstall = pkgName in activeInstallPackages,
                isLauncherOrHome = pkgName in launcherPackages,
                versionCode = versionCode,
                lastUpdateTimeMs = pkgInfo.lastUpdateTime,
                firstInstallTimeMs = pkgInfo.firstInstallTime,
                hasLaunchIntent = hasLaunch
            )
        }

        val usageGranted = hasUsageAccess()
        val usage = if (usageGranted) collectUsage(nowMs, usageDays, rawPackages, exclusions) else null
        return NormalCollectionResult(
            packages = rawPackages,
            usage = usage ?: UsageResult(emptyList(), emptyMap(), 0, emptySet(), emptySet()),
            usageAccessGranted = usageGranted && usage != null,
            battery = readBatterySnapshot()
        )
    }

    fun unchangedAndSafe(pkg: RawPackageInfo): Boolean {
        val name = pkg.packageName
        val pm = context.packageManager
        if (name in collectKeyboardPackages() || name in collectAccessibilityPackages() ||
            name in collectActiveInstallPackages() || name in collectHomeLauncherPackages(pm) ||
            pm.getPackagesForUid(pkg.uid)?.singleOrNull() != name) return false
        val live = try { pm.getPackageInfo(name, 0) }
            catch (_: PackageManager.NameNotFoundException) { return false }
        return live.longVersionCode == pkg.versionCode && live.lastUpdateTime == pkg.lastUpdateTimeMs &&
            live.applicationInfo?.uid == pkg.uid && live.applicationInfo?.enabled == true
    }

    private fun collectKeyboardPackages(): Set<String> = try {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.enabledInputMethodList.map { it.packageName }.toSet()
    } catch (e: Exception) {
        throw IllegalStateException("Paket koruması okunamadı (Keyboard). İşlem durdu.", e)
    }

    private fun collectAccessibilityPackages(): Set<String> = try {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .map { checkNotNull(it.resolveInfo?.serviceInfo?.packageName) }
            .toSet()
    } catch (e: Exception) {
        throw IllegalStateException("Paket koruması okunamadı (Accessibility). İşlem durdu.", e)
    }

    private fun collectWidgetPackages(): Set<String> = try {
        val awm = AppWidgetManager.getInstance(context)
        awm.installedProviders.mapNotNull { it.provider?.packageName }.toSet()
    } catch (_: Throwable) {
        emptySet()
    }

    private fun collectActiveInstallPackages(): Set<String> = try {
        val installer = context.packageManager.packageInstaller
        installer.allSessions
            .filter { it.isActive }
            .map { checkNotNull(it.appPackageName) }
            .toSet()
    } catch (e: Exception) {
        throw IllegalStateException("Paket koruması okunamadı (ActiveInstall). İşlem durdu.", e)
    }

    private fun collectHomeLauncherPackages(pm: PackageManager): Set<String> = try {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        pm.queryIntentActivities(intent, 0)
            .mapNotNull { it.activityInfo?.packageName }
            .toSet()
    } catch (e: Exception) {
        throw IllegalStateException("Paket koruması okunamadı (HomeLauncher). İşlem durdu.", e)
    }

    private fun collectUsage(nowMs: Long, usageDays: Int, packages: List<RawPackageInfo>,
                             exclusions: Map<String, List<Exclusion>>): UsageResult? {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val zone = ZoneId.systemDefault()
        val start = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
            .minusDays(usageDays - 1L).atStartOfDay(zone).toInstant().toEpochMilli()
        val timeline = UsageTimeline(zone, start, nowMs, packages.associate {
            it.packageName to maxOf(it.lastUpdateTimeMs, it.firstInstallTimeMs)
        }, exclusions)
        val buckets = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, nowMs).orEmpty()
            .filter { it.totalTimeInForeground > 0L }
            .map { UsageBucket(it.packageName, it.firstTimeStamp, it.lastTimeStamp, it.totalTimeInForeground) }
        val windowStartMs = start - 86_400_000L // carry in a session crossing the first midnight
        val event = UsageEvents.Event()
        // API 35+ can filter in system_server, before parceling the event history.
        val events = if (Build.VERSION.SDK_INT >= 35) {
            val query = android.app.usage.UsageEventsQuery.Builder(windowStartMs, nowMs)
                .setEventTypes(UsageEvents.Event.ACTIVITY_RESUMED, UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.DEVICE_SHUTDOWN)
                .build()
            usm.queryEvents(query)
        } else usm.queryEvents(windowStartMs, nowMs)
        if (events == null) return null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.DEVICE_SHUTDOWN ->
                    timeline.interrupt(event.timeStamp)
                UsageEvents.Event.ACTIVITY_RESUMED ->
                    timeline.resume(event.packageName ?: continue, event.className.orEmpty(), event.timeStamp)
                UsageEvents.Event.ACTIVITY_PAUSED ->
                    timeline.pause(event.packageName ?: continue, event.className.orEmpty(), event.timeStamp)
            }
        }
        return timeline.finish(buckets)
    }

    fun readBatteryTemperatureC(): Double? = readBatterySnapshot().tempC

    fun collectLocalHardwareHealth(): HardwareHealthSnapshot {
        val uptimeHours = SystemClock.elapsedRealtime() / 3_600_000.0
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        val hasAm = runCatching { am?.getMemoryInfo(mi) != null }.getOrDefault(false)
        val sb = StringBuilder(512)
        runCatching {
            File("/proc/meminfo").useLines { lines ->
                lines.forEach { line ->
                    if (line.startsWith("MemTotal:") ||
                        line.startsWith("MemAvailable:") ||
                        line.startsWith("SwapTotal:") ||
                        line.startsWith("SwapFree:")
                    ) {
                        sb.append(line).append('\n')
                    }
                }
            }
        }
        runCatching {
            File("/proc/pressure/memory").useLines { lines ->
                lines.forEach { line ->
                    if (line.startsWith("some ") || line.startsWith("full ")) {
                        sb.append(line).append('\n')
                    }
                }
            }
        }
        return HardwareHealthParser.parse(
            rawDump = sb.toString(),
            uptimeHours = uptimeHours,
            fallbackMemTotalKb = if (hasAm) mi.totalMem / 1024L else null,
            fallbackMemAvailKb = if (hasAm) mi.availMem / 1024L else null
        )
    }

    fun readBatterySnapshot(): BatterySnapshot {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return BatterySnapshot(null, null)
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val levelPct = if (level >= 0 && scale > 0) (level * 100) / scale else null
        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val tempC = if (tempTenths != Int.MIN_VALUE) tempTenths / 10.0 else null
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        return BatterySnapshot(levelPct, tempC, OptimizationEngine.isCharging(plugged, status))
    }
}
