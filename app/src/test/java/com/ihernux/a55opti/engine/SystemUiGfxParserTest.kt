package com.ihernux.a55opti.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SystemUiGfxParserTest {

    @Test
    fun parsesRealA55SystemUiGfxInfoSummary() {
        val sample = """
            Applications Graphics Acceleration Info:
            ** Graphics info for pid 2115 [com.android.systemui] **
            Stats since: 191853573921170ns
            Total frames rendered: 74596
            Janky frames: 6374 (8.54%)
            Janky frames (legacy): 7845 (10.52%)
            50th percentile: 9ms
            90th percentile: 21ms
            95th percentile: 32ms
            99th percentile: 121ms
            Number Missed Vsync: 2527
            Number High input latency: 85626
            Number Slow UI thread: 5168
            Number Slow bitmap uploads: 320
            Number Slow issue draw commands: 2377
        """.trimIndent()

        val stats = SystemUiGfxParser.parse(sample)
        assertNotNull(stats)
        stats!!
        assertEquals(74596, stats.totalFrames)
        assertEquals(6374, stats.jankyFrames)
        assertEquals(8.54, stats.jankyPercent, 0.001)
        assertEquals(9, stats.p50Ms)
        assertEquals(21, stats.p90Ms)
        assertEquals(32, stats.p95Ms)
        assertEquals(121, stats.p99Ms)
        assertEquals(2527, stats.missedVsync)
        assertEquals(5168, stats.slowUiThread)
        assertEquals(2377, stats.slowDraw)

        val roundTrip = SystemUiGfxStats.decode(stats.encode())
        assertEquals(stats, roundTrip)
    }

    @Test
    fun rejectsEmptyOrErrorOutput() {
        assertNull(SystemUiGfxParser.parse(null))
        assertNull(SystemUiGfxParser.parse(""))
        assertNull(SystemUiGfxParser.parse("ERR:TIMEOUT"))
        assertNull(SystemUiGfxParser.parse("No matching process"))
    }
}
