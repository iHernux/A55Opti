package com.ihernux.a55opti.engine

import java.util.Locale
import kotlin.math.floor

enum class RebootVerdict(val labelTr: String, val labelEn: String) {
    NOT_NEEDED("Gerek yok", "Not needed"),
    OPTIONAL("İsteğe bağlı", "Optional"),
    RECOMMENDED("Önerilir", "Recommended");

    fun label(isTr: Boolean = AppLocale.isTurkish()): String = if (isTr) labelTr else labelEn
}

data class HardwareHealthSnapshot(
    val uptimeHours: Double,
    val memTotalKb: Long?,
    val memAvailableKb: Long?,
    val swapTotalKb: Long?,
    val swapFreeKb: Long?,
    val psiMemSomeAvg300: Double?,
    val psiMemFullAvg300: Double?,
    val systemServerPssMb: Int?,
    val systemUiPssMb: Int?,
    val systemUiSwapPssMb: Int?
) {
    val ramAvailablePercent: Double?
        get() {
            val total = memTotalKb ?: return null
            val avail = memAvailableKb ?: return null
            if (total <= 0L) return null
            return (avail.toDouble() / total.toDouble()) * 100.0
        }

    val swapUsedPercent: Double?
        get() {
            val total = swapTotalKb ?: return null
            val free = swapFreeKb ?: return null
            if (total <= 0L) return null
            val used = (total - free).coerceAtLeast(0L)
            return (used.toDouble() / total.toDouble()) * 100.0
        }

    val uptimeFormattedTr: String
        get() = uptimeFormatted(true)

    fun uptimeFormatted(isTr: Boolean): String {
        val totalHours = floor(uptimeHours.coerceAtLeast(0.0)).toInt()
        val days = totalHours / 24
        val hours = totalHours % 24
        return if (isTr) {
            if (days > 0) "${days}g ${hours}s" else "${hours}s"
        } else {
            if (days > 0) "${days}d ${hours}h" else "${hours}h"
        }
    }

    fun encode(): String = listOf(
        String.format(Locale.US, "%.2f", uptimeHours),
        memTotalKb?.toString().orEmpty(),
        memAvailableKb?.toString().orEmpty(),
        swapTotalKb?.toString().orEmpty(),
        swapFreeKb?.toString().orEmpty(),
        psiMemSomeAvg300?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
        psiMemFullAvg300?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
        systemServerPssMb?.toString().orEmpty(),
        systemUiPssMb?.toString().orEmpty(),
        systemUiSwapPssMb?.toString().orEmpty()
    ).joinToString("|")

    companion object {
        fun decode(raw: String?): HardwareHealthSnapshot? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.split('|')
            if (parts.size < 10) return null
            return try {
                HardwareHealthSnapshot(
                    uptimeHours = parts[0].toDoubleOrNull() ?: 0.0,
                    memTotalKb = parts[1].toLongOrNull(),
                    memAvailableKb = parts[2].toLongOrNull(),
                    swapTotalKb = parts[3].toLongOrNull(),
                    swapFreeKb = parts[4].toLongOrNull(),
                    psiMemSomeAvg300 = parts[5].toDoubleOrNull(),
                    psiMemFullAvg300 = parts[6].toDoubleOrNull(),
                    systemServerPssMb = parts[7].toIntOrNull(),
                    systemUiPssMb = parts[8].toIntOrNull(),
                    systemUiSwapPssMb = parts[9].toIntOrNull()
                )
            } catch (_: Throwable) {
                null
            }
        }
    }
}

data class RebootAdvice(
    val verdict: RebootVerdict,
    val triggerCount: Int,
    val reasons: List<String>,
    val summaryTr: String
)

object HardwareHealthParser {
    private val MEM_LINE_RE = Regex("^(MemTotal|MemAvailable|SwapTotal|SwapFree):\\s+(\\d+)\\s+kB", RegexOption.IGNORE_CASE)
    private val PSI_AVG300_RE = Regex("avg300=([0-9]+(?:\\.[0-9]+)?)")
    private val TOTAL_PSS_RE = Regex("TOTAL PSS:\\s*(\\d+)", RegexOption.IGNORE_CASE)
    private val TOTAL_SWAP_PSS_RE = Regex("TOTAL SWAP PSS:\\s*(\\d+)", RegexOption.IGNORE_CASE)

    fun parse(
        rawDump: String,
        uptimeHours: Double,
        fallbackMemTotalKb: Long? = null,
        fallbackMemAvailKb: Long? = null
    ): HardwareHealthSnapshot {
        var memTotalKb: Long? = fallbackMemTotalKb
        var memAvailableKb: Long? = fallbackMemAvailKb
        var swapTotalKb: Long? = null
        var swapFreeKb: Long? = null
        var psiSomeAvg300: Double? = null
        var psiFullAvg300: Double? = null
        var systemServerPssMb: Int? = null
        var systemUiPssMb: Int? = null
        var systemUiSwapPssMb: Int? = null

        for (rawLine in rawDump.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            val memMatch = MEM_LINE_RE.find(line)
            if (memMatch != null) {
                val value = memMatch.groupValues[2].toLongOrNull()
                when (memMatch.groupValues[1].lowercase(Locale.US)) {
                    "memtotal" -> memTotalKb = value
                    "memavailable" -> memAvailableKb = value
                    "swaptotal" -> swapTotalKb = value
                    "swapfree" -> swapFreeKb = value
                }
                continue
            }

            if (line.startsWith("some ")) {
                psiSomeAvg300 = PSI_AVG300_RE.find(line)?.groupValues?.get(1)?.toDoubleOrNull()
                continue
            }
            if (line.startsWith("full ")) {
                psiFullAvg300 = PSI_AVG300_RE.find(line)?.groupValues?.get(1)?.toDoubleOrNull()
                continue
            }

            if (line.startsWith("SYS_MEM:")) {
                val body = line.removePrefix("SYS_MEM:")
                TOTAL_PSS_RE.find(body)?.groupValues?.get(1)?.toIntOrNull()?.let {
                    systemServerPssMb = it / 1024
                }
                continue
            }
            if (line.startsWith("SYSUI_MEM:")) {
                val body = line.removePrefix("SYSUI_MEM:")
                TOTAL_PSS_RE.find(body)?.groupValues?.get(1)?.toIntOrNull()?.let {
                    systemUiPssMb = it / 1024
                }
                TOTAL_SWAP_PSS_RE.find(body)?.groupValues?.get(1)?.toIntOrNull()?.let {
                    systemUiSwapPssMb = it / 1024
                }
            }
        }

        return HardwareHealthSnapshot(
            uptimeHours = uptimeHours,
            memTotalKb = memTotalKb,
            memAvailableKb = memAvailableKb,
            swapTotalKb = swapTotalKb,
            swapFreeKb = swapFreeKb,
            psiMemSomeAvg300 = psiSomeAvg300,
            psiMemFullAvg300 = psiFullAvg300,
            systemServerPssMb = systemServerPssMb,
            systemUiPssMb = systemUiPssMb,
            systemUiSwapPssMb = systemUiSwapPssMb
        )
    }
}

object RebootAdvisor {
    fun evaluate(
        hw: HardwareHealthSnapshot?,
        systemUiGfx: SystemUiGfxStats?,
        bgDexoptRan: Boolean = false,
        isTr: Boolean = AppLocale.isTurkish()
    ): RebootAdvice {
        val reasons = mutableListOf<String>()

        val swapPct = hw?.swapUsedPercent
        if (swapPct != null && swapPct >= 90.0) {
            reasons += AppLocale.t(isTr, "zRAM %${swapPct.toInt()} dolu", "zRAM ${swapPct.toInt()}% full")
        }

        val ramAvailPct = hw?.ramAvailablePercent
        if (ramAvailPct != null && ramAvailPct <= 18.0) {
            reasons += AppLocale.t(isTr, "Boş RAM %${ramAvailPct.toInt()}", "Free RAM ${ramAvailPct.toInt()}%")
        }

        val psiFull = hw?.psiMemFullAvg300 ?: 0.0
        val psiSome = hw?.psiMemSomeAvg300 ?: 0.0
        if (psiFull >= 2.0 || psiSome >= 5.0) {
            reasons += AppLocale.t(isTr, "Çekirdek bellek basıncı yüksek", "High kernel memory pressure")
        }

        val sysUiSwap = hw?.systemUiSwapPssMb ?: 0
        val sysUiPss = hw?.systemUiPssMb ?: 0
        val sysServerPss = hw?.systemServerPssMb ?: 0
        when {
            sysUiSwap >= 200 -> reasons += AppLocale.t(
                isTr,
                "SystemUI $sysUiSwap MB swap'ta",
                "SystemUI $sysUiSwap MB in swap"
            )
            sysUiPss >= 450 -> reasons += "SystemUI $sysUiPss MB PSS"
            sysServerPss >= 550 -> reasons += "system_server $sysServerPss MB PSS"
        }

        if (systemUiGfx != null &&
            systemUiGfx.totalFrames >= 1000 &&
            (systemUiGfx.jankyPercent >= 12.0 || (systemUiGfx.p99Ms ?: 0) >= 150)
        ) {
            val pct = String.format(Locale.US, "%.1f", systemUiGfx.jankyPercent)
            reasons += AppLocale.t(isTr, "SystemUI takılma %$pct", "SystemUI jank $pct%")
        }

        if (bgDexoptRan) {
            reasons += AppLocale.t(
                isTr,
                "Arka plan dexopt sistem süreçlerini güncelledi",
                "Background dexopt updated system processes"
            )
        }

        val verdict = when {
            reasons.size >= 2 -> RebootVerdict.RECOMMENDED
            reasons.size == 1 -> RebootVerdict.OPTIONAL
            else -> RebootVerdict.NOT_NEEDED
        }

        val uptimePart = hw?.let {
            AppLocale.t(isTr, "Açık: ${it.uptimeFormatted(true)}", "Up: ${it.uptimeFormatted(false)}")
        }
        val summary = if (reasons.isEmpty()) {
            val base = buildList {
                ramAvailPct?.let {
                    add(AppLocale.t(isTr, "Boş RAM %${it.toInt()}", "Free RAM ${it.toInt()}%"))
                }
                swapPct?.let {
                    add(AppLocale.t(isTr, "zRAM %${it.toInt()}", "zRAM ${it.toInt()}%"))
                }
                uptimePart?.let { add(it) }
            }
            if (base.isNotEmpty()) {
                AppLocale.t(isTr, "Bellek sağlıklı · ", "Memory healthy · ") + base.joinToString(" · ")
            } else {
                AppLocale.t(
                    isTr,
                    "Donanım göstergeleri sağlıklı; yeniden başlatma gerekmiyor.",
                    "Hardware metrics look healthy; no reboot needed."
                )
            }
        } else {
            (reasons + listOfNotNull(uptimePart)).joinToString(" · ")
        }

        return RebootAdvice(
            verdict = verdict,
            triggerCount = reasons.size,
            reasons = reasons,
            summaryTr = summary
        )
    }
}
