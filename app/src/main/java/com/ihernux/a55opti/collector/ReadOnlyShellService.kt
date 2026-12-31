package com.ihernux.a55opti.collector

import com.ihernux.a55opti.engine.OptimizationEngine
import java.util.concurrent.TimeUnit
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

    override fun compilePackageSpeedProfile(packageName: String?): String {
        val pkg = packageName?.trim().orEmpty()
        if (!OptimizationEngine.validatePackageName(pkg)) return "ERR:INVALID_PKG"
        return runFixedCommand(
            listOf("cmd", "package", "compile", "-m", "speed-profile", pkg),
            timeoutSeconds = 60L
        )
    }

    override fun runBackgroundDexoptJob(): String =
        runFixedCommand(listOf("cmd", "package", "bg-dexopt-job"), timeoutSeconds = 180L)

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
        val process = ProcessBuilder(listOf("dumpsys", "package", "dexopt"))
            .redirectErrorStream(true)
            .start()
        return try {
            val sb = StringBuilder(if (targetPackage != null) 2048 else 64 * 1024)
            var seenDexoptHeader = false
            var currentPkg: String? = null
            val targetHeader = targetPackage?.let { "  [$it]" }
            process.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.startsWith("Dexopt state:")) {
                        seenDexoptHeader = true
                        if (targetPackage == null) sb.append(line).append('\n')
                        continue
                    }
                    if (seenDexoptHeader && line.startsWith("Compiler stats:")) {
                        break
                    }
                    val pkgMatch = PKG_LINE_RE.matchEntire(line)
                    if (pkgMatch != null) {
                        if (targetPackage != null && currentPkg == targetPackage) {
                            break
                        }
                        currentPkg = pkgMatch.groupValues[1]
                        if (targetHeader == null || line.trimEnd() == targetHeader) {
                            sb.append(line).append('\n')
                        }
                        continue
                    }
                    if (targetPackage != null && currentPkg != targetPackage) continue
                    if (PATH_LINE_RE.matches(line) ||
                        (line.contains("[status=") && ABI_LINE_RE.matches(line))
                    ) {
                        sb.append(line).append('\n')
                    }
                }
            }
            val finished = process.waitFor(8L, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return "ERR:TIMEOUT"
            }
            sb.toString()
        } catch (e: Exception) {
            "ERR:${e.javaClass.simpleName}"
        } finally {
            process.destroy()
        }
    }

    private fun runHeadLines(command: List<String>, maxLines: Int, timeoutSeconds: Long): String {
        val process = ProcessBuilder(command)
            .redirectErrorStream(true)
            .start()
        return try {
            val sb = StringBuilder(2048)
            var count = 0
            process.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                while (count < maxLines) {
                    val line = reader.readLine() ?: break
                    sb.append(line).append('\n')
                    count++
                }
            }
            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return sb.toString().ifBlank { "ERR:TIMEOUT" }
            }
            sb.toString()
        } catch (e: Exception) {
            "ERR:${e.javaClass.simpleName}"
        } finally {
            process.destroy()
        }
    }

    private fun findFirstMatchingLine(command: List<String>, needle: String, timeoutSeconds: Long): String? {
        val process = try {
            ProcessBuilder(command).redirectErrorStream(true).start()
        } catch (_: Throwable) {
            return null
        }
        return try {
            var matched: String? = null
            process.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.contains(needle)) {
                        matched = line
                        break
                    }
                }
            }
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly()
            }
            matched
        } catch (_: Throwable) {
            null
        } finally {
            process.destroy()
        }
    }

    private fun runFixedCommand(command: List<String>, timeoutSeconds: Long): String {
        val process = ProcessBuilder(command)
            .redirectErrorStream(true)
            .start()
        return try {
            val output = process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return "ERR:TIMEOUT"
            }
            if (process.exitValue() != 0) {
                return "ERR:EXIT_${process.exitValue()}: $output"
            }
            output
        } catch (e: Exception) {
            "ERR:${e.javaClass.simpleName}"
        } finally {
            process.destroy()
        }
    }

    companion object {
        private val PKG_LINE_RE = Regex("^  \\[([a-zA-Z0-9_.]+)]\\s*$")
        private val PATH_LINE_RE = Regex("^    path:\\s+.+$")
        private val ABI_LINE_RE = Regex("^      [a-zA-Z0-9_.-]+:.*$")
    }
}
