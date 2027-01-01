package com.ihernux.a55opti.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class A55OptiDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        createUsageTables(db)
        db.execSQL(
            """
            CREATE TABLE snapshots (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                timestamp_ms INTEGER NOT NULL,
                access_mode TEXT NOT NULL,
                usage_access_granted INTEGER NOT NULL,
                scan_duration_ms INTEGER NOT NULL,
                battery_level_pct INTEGER,
                battery_temp_c REAL,
                thermal_status INTEGER,
                thermal_note TEXT NOT NULL,
                total_packages INTEGER NOT NULL,
                shared_uid_group_count INTEGER NOT NULL,
                shared_uid_package_count INTEGER NOT NULL,
                verify_total INTEGER NOT NULL,
                verify_system INTEGER NOT NULL,
                verify_third_party INTEGER NOT NULL,
                candidate_count INTEGER NOT NULL,
                sysui_gfx_summary TEXT,
                hw_health_summary TEXT
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE package_states (
                snapshot_id INTEGER NOT NULL,
                package_name TEXT NOT NULL,
                label TEXT NOT NULL,
                uid INTEGER NOT NULL,
                shared_uid_count INTEGER NOT NULL,
                is_system INTEGER NOT NULL,
                is_disabled INTEGER NOT NULL,
                is_vm_safe_mode INTEGER NOT NULL,
                art_status TEXT NOT NULL,
                art_reason TEXT NOT NULL,
                has_verify_split INTEGER NOT NULL,
                PRIMARY KEY (snapshot_id, package_name),
                FOREIGN KEY (snapshot_id) REFERENCES snapshots(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE daily_usage_ledger (
                package_name TEXT NOT NULL,
                epoch_day INTEGER NOT NULL,
                foreground_ms INTEGER NOT NULL,
                launch_count INTEGER NOT NULL,
                foreground_visits INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (package_name, epoch_day)
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE usage_summaries (
                snapshot_id INTEGER NOT NULL,
                package_name TEXT NOT NULL,
                foreground_ms_14d INTEGER NOT NULL,
                launch_count_observed INTEGER,
                observed_fg_days INTEGER NOT NULL,
                observed_launch_days INTEGER NOT NULL,
                last_time_used_ms INTEGER NOT NULL,
                ema_daily_fg_ms REAL NOT NULL,
                background_warning INTEGER NOT NULL,
                PRIMARY KEY (snapshot_id, package_name),
                FOREIGN KEY (snapshot_id) REFERENCES snapshots(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE decisions (
                snapshot_id INTEGER NOT NULL,
                package_name TEXT NOT NULL,
                outcome TEXT NOT NULL,
                score REAL NOT NULL,
                uncertainty REAL NOT NULL,
                protection_reasons TEXT NOT NULL,
                rationale TEXT NOT NULL,
                PRIMARY KEY (snapshot_id, package_name),
                FOREIGN KEY (snapshot_id) REFERENCES snapshots(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE cooldowns (
                package_name TEXT PRIMARY KEY,
                reason TEXT NOT NULL,
                recorded_at_ms INTEGER NOT NULL,
                version_code INTEGER NOT NULL,
                last_update_time_ms INTEGER NOT NULL,
                expires_at_ms INTEGER NOT NULL,
                note TEXT NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE measurement_runs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                package_name TEXT NOT NULL,
                recorded_at_ms INTEGER NOT NULL,
                verdict TEXT NOT NULL,
                a1_median_ms REAL,
                a1_iqr_ms REAL,
                b_median_ms REAL,
                b_iqr_ms REAL,
                a2_median_ms REAL,
                a2_iqr_ms REAL,
                delta_ms REAL,
                delta_pct REAL,
                actual_filter_after TEXT,
                screen_timeout_ok INTEGER NOT NULL,
                reasons TEXT NOT NULL,
                raw_json TEXT NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createUsageTables(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS usage_days_v5 (
            package_name TEXT NOT NULL, build_id TEXT NOT NULL, epoch_day INTEGER NOT NULL,
            duration INTEGER NOT NULL, visits INTEGER NOT NULL, last_used INTEGER NOT NULL,
            PRIMARY KEY(package_name,build_id,epoch_day))""")
        db.execSQL("""CREATE TABLE IF NOT EXISTS test_windows (
            id INTEGER PRIMARY KEY, package_name TEXT NOT NULL, started INTEGER NOT NULL, ended INTEGER)""")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 5) createUsageTables(db)
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE snapshots ADD COLUMN sysui_gfx_summary TEXT")
        }
        if (oldVersion < 4) {
            // Preserve raw activity resumes for old snapshots. Only new event scans populate visits.
            db.execSQL("ALTER TABLE daily_usage_ledger ADD COLUMN foreground_visits INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE snapshots ADD COLUMN hw_health_summary TEXT")
        }
    }

    companion object {
        const val DB_NAME = "a55opti_local.db"
        const val DB_VERSION = 5
        const val MAX_SNAPSHOTS = 30
    }
}
