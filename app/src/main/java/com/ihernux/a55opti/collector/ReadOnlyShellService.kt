package com.ihernux.a55opti.collector

import com.ihernux.a55opti.engine.OptimizationEngine
import kotlin.system.exitProcess

/**
 * Shizuku UserService tarafinda calisan, yalniz sabit beyaz listeli komutlari kabul eden
 * izole servis. Komut enjeksiyonuna karsi paket adlari Regex ile dogrulanir.
 */
class ReadOnlyShellService : IReadOnlyShellService.Stub() {
    override fun dumpPackageDexopt(): String = runFilteredDexopt(targetPackage = null)

    override fun dumpSinglePackageDexopt(packageName: String?): String {
        val pkg = packageName?.trim().orEmpty()
        if (!OptimizationEngine.validatePackageName(pkg)) return "ERR:INVALID_PKG"
        return runFilteredDexopt(targetPackage = pkg)
    }

    override fun dumpThermalStatus(): String =
        runFixedCommand(listOf("dumpsys", "thermalservice"), timeoutSeconds = 4L)

    override fun dumpSystemUiGfxInfo(): String = runHeadLines(
        command = listOf("dumpsys", "gfxinfo", "com.android.systemui"),
        maxLines = 35,
        timeoutSeconds = 4L
    )

    override fun dumpHardwareHealth(): String {
        val sb = StringBuilder(1024)
        try {
            java.io.File("/proc/meminfo").useLines { lines ->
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
        } catch (_: Throwable) {
            // Okunamazsa alt katman ActivityManager fallback kullanir.
        }
        try {
            java.io.File("/proc/pressure/memory").useLines { lines ->
                lines.forEach { line ->
                    if (line.startsWith("some ") || line.startsWith("full ")) {
                        sb.append(line).append('\n')
                    }
                }
            }
        } catch (_: Throwable) {
            // PSI kernel destegi kapali olabilir.
        }
        findFirstMatchingLine(listOf("dumpsys", "meminfo", "system"), "TOTAL PSS:", 3L)?.let {
            sb.append("SYS_MEM:").append(it).append('\n')
        }
        findFirstMatchingLine(listOf("dumpsys", "meminfo", "com.android.systemui"), "TOTAL PSS:", 3L)?.let {
            sb.append("SYSUI_MEM:").append(it).append('\n')
        }
        return sb.toString()
    }

    override fun readAutoBlockerState(): Int {
        val out = runFixedCommand(
            listOf("settings", "get", "secure", "rampart_main_switch_enabled"),
            timeoutSeconds = 3L
        ).trim()
        return when (out) {
            "1" -> 1
            "0" -> 0
            else -> -1
        }
    }

    override fun compilePackageSpeedProfile(packageName: String?, refresh: Boolean, guard: ICompileGuard): String {
        val pkg = packageName?.trim().orEmpty()
        if (!OptimizationEngine.validatePackageName(pkg)) return "ERR:INVALID_PKG"
        return BoundedCommand.run(
            listOf("cmd", "package", "compile", "-m", "speed-profile") +
                (if (refresh) listOf("-f", pkg) else listOf(pkg)),
            60000L, guard::safe
        )
    }

    @Synchronized
    override fun measureAba(packageName: String, guard: ICompileGuard): String {
        if (!OptimizationEngine.validatePackageName(packageName)) return "ERR:INVALID_PKG"
        return try {
            AbaSession(packageName, guard, ::dumpSinglePackageDexopt).run()
        } catch (e: Exception) {
            "ERR:" + (e.message ?: "A-B-A durdu").take(220)
        }
    }

    @Synchronized
    override fun observeInstallProfile(packageName: String, guard: ICompileGuard): String {
        if (!OptimizationEngine.validatePackageName(packageName)) return "ERR:INVALID_PKG"
        return try {
            AbaSession(packageName, guard, ::dumpSinglePackageDexopt).run(observeInstall = true)
        } catch (e: Exception) {
            "ERR:" + (e.message ?: "Ölçüm durdu").take(220)
        }
    }

    override fun rebootDevice(): Int {
        val out = runFixedCommand(listOf("svc", "power", "reboot"), timeoutSeconds = 5L)
        return if (out.startsWith("ERR:")) -1 else 0
    }

    override fun destroy() {
        exitProcess(0)
    }

    /**
     * Binder yukunu kucultmek icin yalniz Dexopt state bolumundeki paket basligi,
     * path ve ABI status satirlarini akistan dondurur; [location is ...] ve Compiler stats atlanir.
     */
    private fun runFilteredDexopt(targetPackage: String?): String {
        val raw = if (targetPackage == null) {
            runFixedCommand(listOf("dumpsys", "-t", "25", "package", "dexopt"), 30L)
        } else {
            runFixedCommand(listOf("pm", "art", "dump", targetPackage), 10L)
        }
        if (raw.startsWith("ERR:")) return raw
        return DexoptOutput.filterDexopt(raw, targetPackage)
    }

    private fun runHeadLines(command: List<String>, maxLines: Int, timeoutSeconds: Long) =
        runFixedCommand(command, timeoutSeconds).lineSequence().take(maxLines).joinToString("\n")

    private fun findFirstMatchingLine(command: List<String>, needle: String, timeoutSeconds: Long) =
        runFixedCommand(command, timeoutSeconds).takeUnless { it.startsWith("ERR:") }
            ?.lineSequence()?.firstOrNull { needle in it }

    private fun runFixedCommand(command: List<String>, timeoutSeconds: Long) =
        BoundedCommand.run(command, timeoutSeconds * 1000L)
}
