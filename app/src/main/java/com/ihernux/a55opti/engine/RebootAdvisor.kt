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
    val systemUiSwapPssMb: Int?,
    val psiMemSomeAvg10: Double? = null,
    val psiMemSomeAvg60: Double? = null,
    val psiMemFullAvg10: Double? = null,
    val psiMemFullAvg60: Double? = null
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
        systemUiSwapPssMb?.toString().orEmpty(),
        psiMemSomeAvg10?.toString().orEmpty(),
        psiMemSomeAvg60?.toString().orEmpty(),
        psiMemFullAvg10?.toString().orEmpty(),
        psiMemFullAvg60?.toString().orEmpty()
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
                    systemUiSwapPssMb = parts[9].toIntOrNull(),
                    psiMemSomeAvg10 = parts.getOrNull(10)?.toDoubleOrNull(),
                    psiMemSomeAvg60 = parts.getOrNull(11)?.toDoubleOrNull(),
                    psiMemFullAvg10 = parts.getOrNull(12)?.toDoubleOrNull(),
                    psiMemFullAvg60 = parts.getOrNull(13)?.toDoubleOrNull()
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
        fun pressure(kind: String, window: String) = rawDump.lineSequence().map { it.trim() }
            .firstOrNull { it.startsWith("$kind ") }?.split(" ")
            ?.firstOrNull { it.startsWith("avg$window=") }?.substringAfter("=")
            ?.toDoubleOrNull()?.takeIf { it in 0.0..100.0 }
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
            systemUiSwapPssMb = systemUiSwapPssMb,
            psiMemSomeAvg10 = pressure("some","10"),
            psiMemSomeAvg60 = pressure("some","60"),
            psiMemFullAvg10 = pressure("full","10"),
            psiMemFullAvg60 = pressure("full","60")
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

        fun sustained(short: Double?, minute: Double?, threshold: Double) =
            short != null && minute != null && short >= threshold && minute >= threshold
        val pressure = sustained(hw?.psiMemSomeAvg10, hw?.psiMemSomeAvg60, 5.0) ||
            sustained(hw?.psiMemFullAvg10, hw?.psiMemFullAvg60, 2.0)
        val jank = systemUiGfx != null && systemUiGfx.totalFrames >= 1000 &&
            (systemUiGfx.jankyPercent >= 12.0 || (systemUiGfx.p99Ms ?: 0) >= 150)
        if (pressure) reasons += AppLocale.t(isTr, "Bellek baskısı yüksek", "High memory pressure")
        if (jank) reasons += AppLocale.t(isTr, "SystemUI takılıyor", "SystemUI jank")
        val recommend = pressure && jank
        val message = if (recommend) AppLocale.t(isTr, "Yeniden başlatmayı düşünebilirsin", "Consider restarting")
            else AppLocale.t(isTr, "Yeniden başlatma için yeterli kanıt yok", "Insufficient evidence for restart")
        return RebootAdvice(if (recommend) RebootVerdict.RECOMMENDED else RebootVerdict.NOT_NEEDED,
            reasons.size, reasons, (reasons + listOfNotNull(message, hw?.uptimeFormatted(isTr))).joinToString(" · "))
    }
}
