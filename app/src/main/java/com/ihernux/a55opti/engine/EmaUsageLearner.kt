package com.ihernux.a55opti.engine

import kotlin.math.max

/**
 * Aynı gün birden fazla tarama yapıldığında puanın şişmemesi için benzersiz epochDay
 * üzerinden üstel hareketli ortalama (EMA) hesaplar. Gözlemlenmemiş günleri 0 saymaz.
 */
object EmaUsageLearner {
    fun mergeDay(
        existing: DailyUsageEntry?,
        incoming: DailyUsageEntry
    ): DailyUsageEntry {
        if (existing == null) return incoming
        require(existing.packageName == incoming.packageName && existing.epochDay == incoming.epochDay) {
            "Yalnız aynı paket ve gün birleştirilebilir."
        }
        return DailyUsageEntry(
            packageName = existing.packageName,
            epochDay = existing.epochDay,
            foregroundMs = max(existing.foregroundMs, incoming.foregroundMs.coerceAtLeast(0L)),
            launchCount = max(existing.launchCount, incoming.launchCount.coerceAtLeast(0))
        )
    }

    fun calculateEma(
        entries: List<DailyUsageEntry>,
        alpha: Double = 0.25
    ): Double {
        if (entries.isEmpty()) return 0.0
        val clampedAlpha = alpha.coerceIn(0.01, 1.0)
        // Aynı gün mükerrer gelirse max ile tekilleştir.
        val deduped = linkedMapOf<Long, DailyUsageEntry>()
        for (entry in entries) {
            val prev = deduped[entry.epochDay]
            deduped[entry.epochDay] = mergeDay(prev, entry)
        }
        val ordered = deduped.values.sortedBy { it.epochDay }
        var ema = ordered.first().foregroundMs.toDouble()
        for (i in 1 until ordered.size) {
            ema = clampedAlpha * ordered[i].foregroundMs.toDouble() + (1.0 - clampedAlpha) * ema
        }
        return ema
    }

    fun summarizeWindow(
        packageName: String,
        ledgerEntries: List<DailyUsageEntry>,
        todayEpochDay: Long,
        windowDays: Int = 14,
        observedLaunchDays: Int,
        lastTimeUsedMs: Long,
        backgroundWarning: Boolean = false,
        alpha: Double = 0.25
    ): UsageWindowSummary {
        val deduped = linkedMapOf<Long, DailyUsageEntry>()
        for (entry in ledgerEntries) {
            if (entry.packageName != packageName) continue
            deduped[entry.epochDay] = mergeDay(deduped[entry.epochDay], entry)
        }
        val minDay = todayEpochDay - (windowDays - 1)
        val inWindow = deduped.values.filter { it.epochDay in minDay..todayEpochDay }
        val fgMs = inWindow.sumOf { it.foregroundMs.coerceAtLeast(0L) }
        val launches = if (observedLaunchDays > 0) {
            inWindow.sumOf { it.launchCount.coerceAtLeast(0) }
        } else {
            null
        }
        val ema = calculateEma(deduped.values.toList(), alpha)
        return UsageWindowSummary(
            packageName = packageName,
            foregroundMs14d = fgMs,
            launchCountObserved = launches,
            observedForegroundDays = inWindow.count { it.foregroundMs > 0 },
            observedLaunchDays = observedLaunchDays.coerceAtLeast(0),
            lastTimeUsedMs = lastTimeUsedMs,
            emaDailyForegroundMs = ema,
            backgroundWarning = backgroundWarning
        )
    }
}

/** Only completed foreground intervals, never a second copy of a daily total. */
internal class ForegroundIntervals {
    private val starts = mutableMapOf<Pair<String, Long>, Long>()
    private val totals = mutableMapOf<Pair<String, Long>, Long>()

    fun resume(key: Pair<String, Long>, time: Long) {
        starts[key] = time
    }

    fun pause(key: Pair<String, Long>, time: Long) {
        val start = starts.remove(key) ?: return
        if (time > start) totals[key] = (totals[key] ?: 0L) + time - start
    }

    fun resolve(key: Pair<String, Long>, daily: Long?): Long =
        daily?.takeIf { it > 0 } ?: totals[key] ?: 0L

    fun interrupt() = starts.clear()
}

/** An activity change inside the same app is not another foreground visit. */
internal class ForegroundVisits {
    private var current: String? = null

    fun enter(pkg: String): Boolean {
        if (pkg == current) return false
        current = pkg
        return true
    }

    fun interrupt() { current = null }
}
