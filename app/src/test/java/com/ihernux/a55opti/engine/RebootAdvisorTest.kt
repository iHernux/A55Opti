package com.ihernux.a55opti.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RebootAdvisorTest {
    private val sampleDump = """
        MemTotal:        7606432 kB
        MemFree:          165604 kB
        MemAvailable:    2221916 kB
        SwapTotal:       4194300 kB
        SwapFree:          91768 kB
        some avg10=0.83 avg60=0.72 avg300=0.39 total=1087381264
        full avg10=0.75 avg60=0.66 avg300=0.31 total=845070523
        SYS_MEM:           TOTAL PSS:   432526            TOTAL RSS:   449170       TOTAL SWAP PSS:    79285
        SYSUI_MEM:           TOTAL PSS:   408684            TOTAL RSS:   267279       TOTAL SWAP PSS:   222856
    """.trimIndent()

    @Test
    fun parsesRealA55HardwareDumpAndRoundTripsEncodeDecode() {
        val snap = HardwareHealthParser.parse(sampleDump, uptimeHours = 83.9)
        assertEquals(7606432L, snap.memTotalKb)
        assertEquals(2221916L, snap.memAvailableKb)
        assertEquals(4194300L, snap.swapTotalKb)
        assertEquals(91768L, snap.swapFreeKb)
        assertEquals(0.39, snap.psiMemSomeAvg300!!, 0.001)
        assertEquals(0.31, snap.psiMemFullAvg300!!, 0.001)
        assertEquals(422, snap.systemServerPssMb)
        assertEquals(399, snap.systemUiPssMb)
        assertEquals(217, snap.systemUiSwapPssMb)
        assertEquals("3g 11s", snap.uptimeFormattedTr)
        assertTrue((snap.swapUsedPercent ?: 0.0) > 97.0)

        val decoded = HardwareHealthSnapshot.decode(snap.encode())
        assertEquals(snap.memTotalKb, decoded?.memTotalKb)
        assertEquals(snap.swapFreeKb, decoded?.swapFreeKb)
        assertEquals(snap.systemUiSwapPssMb, decoded?.systemUiSwapPssMb)
        assertEquals(snap.systemServerPssMb, decoded?.systemServerPssMb)
    }

    @Test
    fun uptimeAloneNeverTriggersRebootWhenHardwareIsHealthy() {
        val healthy = HardwareHealthSnapshot(
            uptimeHours = 240.0, // 10 days uptime
            memTotalKb = 8_000_000L,
            memAvailableKb = 3_200_000L,
            swapTotalKb = 4_000_000L,
            swapFreeKb = 2_400_000L,
            psiMemSomeAvg300 = 0.2,
            psiMemFullAvg300 = 0.1,
            systemServerPssMb = 320,
            systemUiPssMb = 250,
            systemUiSwapPssMb = 40
        )
        val advice = RebootAdvisor.evaluate(healthy, systemUiGfx = null, bgDexoptRan = false, isTr = true)
        assertEquals(RebootVerdict.NOT_NEEDED, advice.verdict)
        assertEquals(0, advice.triggerCount)
        assertTrue(advice.summaryTr.contains("10g 0s"))

        val adviceEn = RebootAdvisor.evaluate(healthy, systemUiGfx = null, bgDexoptRan = false, isTr = false)
        assertEquals(RebootVerdict.NOT_NEEDED, adviceEn.verdict)
        assertTrue(adviceEn.summaryTr.contains("10d 0h"))
    }

    @Test
    fun requiresSustainedPressureAndJank() {
        val hw = HardwareHealthParser.parse(sampleDump, 1.0)
        val gfx = SystemUiGfxStats(2000, 300, 15.0, null, null, null, null, null, null, null)
        assertEquals(hw, HardwareHealthSnapshot.decode(hw.encode()))
        assertEquals(0.83, hw.psiMemSomeAvg10!!, 0.001)
        assertEquals(0.66, hw.psiMemFullAvg60!!, 0.001)
        assertEquals(RebootVerdict.NOT_NEEDED, RebootAdvisor.evaluate(hw, gfx, true).verdict)
        val high = hw.copy(psiMemFullAvg10 = 3.0, psiMemFullAvg60 = 2.0)
        assertEquals(RebootVerdict.NOT_NEEDED, RebootAdvisor.evaluate(high, null).verdict)
        assertEquals(RebootVerdict.RECOMMENDED, RebootAdvisor.evaluate(high, gfx).verdict)
    }
}
