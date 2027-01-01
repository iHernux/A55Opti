package com.ihernux.a55opti.engine

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class UsageTimelineTest {
    private val zone = ZoneId.of("Europe/Istanbul")
    private fun t(day: Int, h: Int, m: Int) = LocalDateTime.of(2027,1,day,h,m).atZone(zone).toInstant().toEpochMilli()
    private fun timeline(build: Long = 0, windows: List<Exclusion> = emptyList()) =
        UsageTimeline(zone, t(1,0,0), t(4,0,0), mapOf("p" to build, "q" to 0L), mapOf("p" to windows))
    private fun UsageTimeline.session(a: Long, b: Long, pkg: String="p") {
        resume(pkg,"main",a)
        pause(pkg,"main",b)
    }

    @Test fun visitsTrackPackageChangesAndScreenOff() {
        val u = timeline()
        u.session(t(1,1,0),t(1,1,1))
        u.session(t(1,1,2),t(1,1,3))
        u.session(t(1,1,3),t(1,1,4),"q")
        u.session(t(1,1,4),t(1,1,5))
        u.interrupt(t(1,1,6))
        u.session(t(1,1,7),t(1,1,8))
        assertEquals(3,u.finish(emptyList()).entries.single { it.packageName=="p" }.launchCount)
    }

    @Test fun testTrafficDoesNotQualifyEvenWithRetriesOrDailyTotals() {
        val from = t(2,1,0)
        val until = t(2,2,0)
        for (count in listOf(33,39)) {
            val u = timeline(windows = listOf(Exclusion(from, until)))
            repeat(count) { i ->
                u.session(from+10000*i,from+10000*i+9000)
                u.interrupt(from+10000*i+9500)
            }
            val result = u.finish(listOf(UsageBucket("p",from,until,330000)))
            assertTrue(result.entries.isEmpty())
            assertNull(result.lastUse["p"])
        }
    }

    @Test fun otherAppsAndRealUsageBeforeAndAfterSurvive() {
        val from = t(2,1,0)
        val until = t(2,2,0)
        val u = timeline(windows = listOf(Exclusion(from, until),Exclusion(from+1000,until)))
        u.session(from-60000,until+60000)
        u.session(from,until,"q")
        val data = u.finish(emptyList()).entries.associateBy { it.packageName }
        assertEquals(120000L, data.getValue("p").foregroundMs)
        assertEquals(1,data.getValue("p").launchCount)
        assertEquals(3600000L,data.getValue("q").foregroundMs)
    }

    @Test fun shiftedAndroidDayDoesNotDoubleCountEventTime() {
        val u = timeline()
        u.session(t(2,1,0),t(2,1,0)+144000)
        val buckets = listOf(UsageBucket("p",t(1,17,56),t(2,14,21),144000))
        val result = u.finish(buckets)
        assertEquals(144000L, result.entries.single().foregroundMs)
        assertEquals(result, u.finish(buckets))
        assertTrue(timeline().finish(buckets).incomplete.contains("p"))
    }

    @Test fun updateDuringUseClipsWithoutInventingVisit() {
        val u = timeline(t(2,22,16))
        u.session(t(2,22,15),t(2,22,18))
        val r = u.finish(listOf(UsageBucket("p",t(2,22,0),t(2,23,0),3600000)))
        assertEquals(120000L,r.entries.single().foregroundMs)
        assertEquals(0,r.entries.single().launchCount)
        assertTrue(r.incomplete.contains("p"))
    }

    @Test fun midnightAndActivityOverlap() {
        val u = timeline()
        u.resume("p","a",t(1,23,59))
        u.resume("p","b",t(1,23,59)+30000)
        u.pause("p","a",t(2,0,0))
        u.interrupt(t(2,0,1))
        u.pause("p","b",t(2,0,5))
        val r = u.finish(emptyList())
        assertEquals(listOf(60000L,60000L),r.entries.map { it.foregroundMs })
        assertEquals(listOf(1,0),r.entries.map { it.launchCount })
    }

    @Test fun ambiguousDataCannotCreateUsage() {
        val u = timeline(t(2,22,16))
        u.session(t(2,22,10),t(2,22,14))
        val r = u.finish(listOf(UsageBucket("p",t(2,22,0),t(2,23,0),900000)))
        assertTrue(r.entries.isEmpty())
        assertTrue("p" in r.incomplete)
    }

    @Test fun wholeDayFallbackIsIdempotentAndNeverAddedToEvents() {
        val u = timeline()
        val b = UsageBucket("p",t(1,1,0),t(1,3,0),400000)
        assertEquals(400000L,u.finish(listOf(b,b)).entries.single().foregroundMs)
        u.session(t(1,1,0),t(1,2,0))
        assertEquals(3600000L,u.finish(listOf(b)).entries.single().foregroundMs)
    }
}
