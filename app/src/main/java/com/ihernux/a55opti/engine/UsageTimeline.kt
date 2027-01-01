package com.ihernux.a55opti.engine

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal data class Exclusion(val start: Long, val end: Long)
internal data class UsageBucket(val name: String, val start: Long, val end: Long, val ms: Long)
internal data class UsageResult(
    val entries: List<DailyUsageEntry>,
    val lastUse: Map<String, Long>,
    val observedDays: Int,
    val incomplete: Set<String>,
    val aggregateOnly: Set<Pair<String, Long>>
)

/** Half-open intervals. Never assign a rolling Android bucket to its first calendar day. */
internal class UsageTimeline(
    private val zone: ZoneId,
    private val start: Long,
    private val now: Long,
    private val builds: Map<String, Long>,
    private val excluded: Map<String, List<Exclusion>> = emptyMap()
) {
    private data class Active(val activities: MutableSet<String>, val from: Long, val visit: Boolean)
    private val open = mutableMapOf<String, Active>()
    private val totals = mutableMapOf<Pair<String, Long>, Long>()
    private val visits = mutableMapOf<Pair<String, Long>, Int>()
    private val last = mutableMapOf<String, Long>()
    private val observed = mutableSetOf<Long>()
    private val uncertain = mutableSetOf<String>()
    private val boundaries = mutableMapOf<Long, Long>()
    private var front: String? = null

    private fun day(t: Long) = Instant.ofEpochMilli(t).atZone(zone).toLocalDate().toEpochDay()
    private fun boundary(d: Long) = boundaries.getOrPut(d) {
        LocalDate.ofEpochDay(d + 1).atStartOfDay(zone).toInstant().toEpochMilli()
    }

    fun resume(pkg: String, activity: String, time: Long) {
        if (time > now) return
        val entering = front != pkg
        front = pkg
        if (pkg !in builds) return
        if (time >= start) observed += day(time)
        open.getOrPut(pkg) { Active(mutableSetOf(), time, entering) }.activities.add(activity)
    }

    fun pause(pkg: String, activity: String, time: Long) {
        val session = open[pkg] ?: return
        if (session.activities.remove(activity) && session.activities.isEmpty()) close(pkg, time)
    }

    fun interrupt(time: Long) {
        open.keys.toList().forEach { close(it, time) }
        front = null
    }

    private fun close(pkg: String, time: Long) {
        val session = open.remove(pkg) ?: return
        val end = minOf(time, now)
        var cursor = maxOf(session.from, start, builds.getValue(pkg))
        if (cursor >= end) return
        val windows = excluded[pkg].orEmpty()
        if (session.visit && cursor == session.from && windows.none { cursor >= it.start && cursor < it.end }) {
            val key = pkg to day(cursor)
            visits[key] = (visits[key] ?: 0) + 1
        }
        // Exclusions are sorted below, including overlapping retries and interrupted tests.
        for (w in windows.sortedBy { it.start }) {
            if (w.end <= cursor || w.start >= end) continue
            add(pkg, cursor, minOf(w.start, end))
            cursor = maxOf(cursor, w.end)
        }
        add(pkg, cursor, end)
    }

    private fun add(pkg: String, from: Long, end: Long) {
        var cursor = from
        while (cursor < end) {
            val d = day(cursor)
            val next = minOf(end, boundary(d))
            val key = pkg to d
            totals[key] = (totals[key] ?: 0L) + (next - cursor)
            last[pkg] = maxOf(last[pkg] ?: 0L, next - 1)
            cursor = next
        }
    }

    fun finish(buckets: List<UsageBucket>): UsageResult {
        // Open sessions may have a missing PAUSED event. Never extrapolate their end.
        uncertain += open.keys
        val fallback = mutableMapOf<Pair<String, Long>, Long>()
        for ((pkg, from, end, ms) in buckets) {
            val build = builds[pkg] ?: continue
            if (ms <= 0 || end <= maxOf(build, start)) continue
            val key = pkg to day(from)
            if (from < maxOf(start, build) || end > now || end <= from || ms > end - from ||
                day(end - 1) != key.second || excluded[pkg].orEmpty().any { it.start < end && it.end > from }) {
                uncertain += pkg
                continue
            }
            if (key !in totals) fallback[key] = maxOf(fallback[key] ?: 0, ms)
        }
        val rows = (fallback + totals).map { (key, ms) ->
            DailyUsageEntry(key.first, key.second, ms, visits[key] ?: 0)
        }
        return UsageResult(rows, last.toMap(), observed.size, uncertain.toSet(), fallback.keys)
    }
}
