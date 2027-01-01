package com.ihernux.a55opti.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EmaUsageLearnerTest {
    @Test fun missingDailyTimeUsesOnlyCompletedSameDayEvents() {
        val intervals = ForegroundIntervals()
        val key = "org.reader" to 1L
        intervals.resume(key, 300L)
        intervals.pause(key, 800L)
        intervals.pause(key, 900L)
        intervals.resume(key, 1000L)
        intervals.interrupt()
        intervals.pause(key, 5000L)
        assertEquals(500L, intervals.resolve(key, null))
        assertEquals(500L, intervals.resolve(key, 0L))
        assertEquals(350L, intervals.resolve(key, 350L))
        assertEquals(0L, intervals.resolve("org.reader" to 2L, null))
    }


    @Test
    fun repeatedScansSameDayDoNotInflateEmaOrWindowSum() {
        val singleDay = listOf(
            DailyUsageEntry("com.example.app", epochDay = 20000L, foregroundMs = 10 * 60_000L, launchCount = 4)
        )
        val repeatedSameDay = listOf(
            DailyUsageEntry("com.example.app", epochDay = 20000L, foregroundMs = 6 * 60_000L, launchCount = 2),
            DailyUsageEntry("com.example.app", epochDay = 20000L, foregroundMs = 10 * 60_000L, launchCount = 4),
            DailyUsageEntry("com.example.app", epochDay = 20000L, foregroundMs = 8 * 60_000L, launchCount = 3)
        )

        val summarySingle = EmaUsageLearner.summarizeWindow(
            packageName = "com.example.app",
            ledgerEntries = singleDay,
            todayEpochDay = 20000L,
            observedLaunchDays = 3,
            lastTimeUsedMs = 1000L
        )
        val summaryRepeated = EmaUsageLearner.summarizeWindow(
            packageName = "com.example.app",
            ledgerEntries = repeatedSameDay,
            todayEpochDay = 20000L,
            observedLaunchDays = 3,
            lastTimeUsedMs = 1000L
        )

        assertEquals(summarySingle.foregroundMs14d, summaryRepeated.foregroundMs14d)
        assertEquals(summarySingle.launchCountObserved, summaryRepeated.launchCountObserved)
        assertEquals(summarySingle.emaDailyForegroundMs, summaryRepeated.emaDailyForegroundMs, 0.001)
    }

    @Test
    fun missingDaysAreNotTreatedAsZero() {
        val entries = listOf(
            DailyUsageEntry("com.example.app", epochDay = 20000L, foregroundMs = 1000L, launchCount = 1),
            // 20001..20004 gozlemlenmemis
            DailyUsageEntry("com.example.app", epochDay = 20005L, foregroundMs = 2000L, launchCount = 2)
        )
        val ema = EmaUsageLearner.calculateEma(entries, alpha = 0.25)
        // Sadece 2 gozlemlenmis gun: 0.25 * 2000 + 0.75 * 1000 = 1250
        assertEquals(1250.0, ema, 0.001)

        val summaryNoLaunchWindow = EmaUsageLearner.summarizeWindow(
            packageName = "com.example.app",
            ledgerEntries = entries,
            todayEpochDay = 20005L,
            observedLaunchDays = 0,
            lastTimeUsedMs = 2000L
        )
        assertNull(summaryNoLaunchWindow.launchCountObserved)
    }
}
