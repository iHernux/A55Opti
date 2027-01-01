package com.ihernux.a55opti.data

import android.database.sqlite.SQLiteDatabase
import com.ihernux.a55opti.collector.NormalCollectionResult
import com.ihernux.a55opti.engine.DailyUsageEntry
import com.ihernux.a55opti.engine.UsageResult
import java.time.ZoneId

internal object UsageLedger {
    // Keep only event-derived lower bounds. Aggregate fallback never enters the historical cache.
    fun merge(db: SQLiteDatabase, normal: NormalCollectionResult, today: Long, days: Int): UsageResult {
        val live = normal.usage
        val zone = ZoneId.systemDefault().id
        val ids = normal.packages.associate { p ->
            p.packageName to "$zone/${p.uid}/${p.versionCode}/${p.firstInstallTimeMs}/${p.lastUpdateTimeMs}"
        }
        val result = live.entries.associateBy { it.packageName to it.epochDay }.toMutableMap()
        val last = live.lastUse.toMutableMap()
        val fallback = live.aggregateOnly.toMutableSet()
        db.beginTransaction()
        try {
            db.delete("usage_days_v5", "epoch_day < ?", arrayOf((today - 29).toString()))
            db.compileStatement("""INSERT INTO usage_days_v5 VALUES(?,?,?,?,?,?)
                ON CONFLICT(package_name,build_id,epoch_day) DO UPDATE SET
                duration=MAX(duration,excluded.duration),visits=MAX(visits,excluded.visits),
                last_used=MAX(last_used,excluded.last_used)""").use { stmt ->
                for (row in live.entries) {
                    val name = row.packageName
                    if ((name to row.epochDay) in fallback) continue
                    stmt.bindString(1, name)
                    stmt.bindString(2, ids.getValue(name))
                    stmt.bindLong(3, row.epochDay)
                    stmt.bindLong(4, row.foregroundMs)
                    stmt.bindLong(5, row.launchCount.toLong())
                    stmt.bindLong(6, live.lastUse[name] ?: 0L)
                    stmt.executeInsert()
                }
            }
            db.rawQuery("SELECT * FROM usage_days_v5 WHERE epoch_day BETWEEN ? AND ?",
                arrayOf((today - days + 1).toString(), today.toString())).use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(0)
                    if (ids[name] != c.getString(1)) continue
                    val day = c.getLong(2)
                    result[name to day] = DailyUsageEntry(name, day, c.getLong(3), c.getInt(4))
                    last[name] = maxOf(last[name] ?: 0L, c.getLong(5))
                    fallback.remove(name to day)
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return live.copy(entries = result.values.toList(), lastUse = last, aggregateOnly = fallback)
    }
}
