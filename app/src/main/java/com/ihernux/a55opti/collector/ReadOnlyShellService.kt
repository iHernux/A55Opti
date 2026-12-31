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
