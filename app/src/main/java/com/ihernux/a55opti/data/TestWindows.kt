package com.ihernux.a55opti.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.ihernux.a55opti.engine.Exclusion

/** Written before the first force-stop, including the error and retry paths. */
internal object TestWindows {
    private val active = mutableSetOf<Long>()

    @Synchronized fun begin(db: SQLiteDatabase, name: String, start: Long): Long =
        db.insertOrThrow("test_windows", null, ContentValues().apply {
            put("package_name", name)
            put("started", start)
        }).also { active.add(it) }

    @Synchronized fun end(db: SQLiteDatabase, id: Long, end: Long) {
        try {
            db.execSQL("UPDATE test_windows SET ended=MAX(started+1,?) WHERE id=?", arrayOf(end, id))
        } finally { active.remove(id) }
    }

    @Synchronized fun read(db: SQLiteDatabase, now: Long): Map<String, List<Exclusion>> {
        val cutoff = now - 32L * 86_400_000
        db.delete("test_windows", "ended < ?", arrayOf(cutoff.toString()))
        val result = mutableMapOf<String, MutableList<Exclusion>>()
        val interrupted = mutableListOf<Long>()
        db.rawQuery("SELECT id,package_name,started,ended FROM test_windows", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val finish = if (c.isNull(3)) {
                    // An unclosed row after process death is uncertain until the first new scan.
                    if (id !in active) interrupted += id
                    now
                } else c.getLong(3)
                result.getOrPut(c.getString(1)) { mutableListOf() }.add(Exclusion(c.getLong(2), finish))
            }
        }
        interrupted.forEach { end(db, it, now) }
        return result
    }
}
