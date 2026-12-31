package com.ihernux.a55opti.engine

data class SystemUiGfxStats(
    val totalFrames: Int,
    val jankyFrames: Int,
    val jankyPercent: Double,
    val p50Ms: Int?,
    val p90Ms: Int?,
    val p95Ms: Int?,
    val p99Ms: Int?,
    val missedVsync: Int?,
    val slowUiThread: Int?,
    val slowDraw: Int?
) {
    fun encode(): String = listOf(
        totalFrames,
        jankyFrames,
        jankyPercent,
        p50Ms ?: "",
        p90Ms ?: "",
        p95Ms ?: "",
        p99Ms ?: "",
        missedVsync ?: "",
        slowUiThread ?: "",
        slowDraw ?: ""
    ).joinToString("|")

    companion object {
        fun decode(raw: String?): SystemUiGfxStats? {
            if (raw.isNullOrBlank()) return null
            val p = raw.split('|')
            if (p.size != 10) return null
            return try {
                SystemUiGfxStats(
                    totalFrames = p[0].toInt(),
                    jankyFrames = p[1].toInt(),
                    jankyPercent = p[2].toDouble(),
                    p50Ms = p[3].toIntOrNull(),
                    p90Ms = p[4].toIntOrNull(),
                    p95Ms = p[5].toIntOrNull(),
                    p99Ms = p[6].toIntOrNull(),
                    missedVsync = p[7].toIntOrNull(),
                    slowUiThread = p[8].toIntOrNull(),
                    slowDraw = p[9].toIntOrNull()
                )
            } catch (_: Throwable) {
                null
            }
        }
    }
}

object SystemUiGfxParser {
    private val TOTAL_RE = Regex("Total frames rendered:\\s*(\\d+)")
    private val JANKY_RE = Regex("Janky frames:\\s*(\\d+)\\s*\\(([0-9.]+)%\\)")
    private val P50_RE = Regex("50th percentile:\\s*(\\d+)ms")
    private val P90_RE = Regex("90th percentile:\\s*(\\d+)ms")
    private val P95_RE = Regex("95th percentile:\\s*(\\d+)ms")
    private val P99_RE = Regex("99th percentile:\\s*(\\d+)ms")
    private val VSYNC_RE = Regex("Number Missed Vsync:\\s*(\\d+)")
    private val SLOW_UI_RE = Regex("Number Slow UI thread:\\s*(\\d+)")
    private val SLOW_DRAW_RE = Regex("Number Slow issue draw commands:\\s*(\\d+)")

    fun parse(raw: String?): SystemUiGfxStats? {
        if (raw.isNullOrBlank() || raw.startsWith("ERR:")) return null
        val total = TOTAL_RE.find(raw)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val jankyMatch = JANKY_RE.find(raw) ?: return null
        val janky = jankyMatch.groupValues[1].toIntOrNull() ?: return null
        val pct = jankyMatch.groupValues[2].toDoubleOrNull() ?: return null

        return SystemUiGfxStats(
            totalFrames = total,
            jankyFrames = janky,
            jankyPercent = pct,
            p50Ms = P50_RE.find(raw)?.groupValues?.get(1)?.toIntOrNull(),
            p90Ms = P90_RE.find(raw)?.groupValues?.get(1)?.toIntOrNull(),
            p95Ms = P95_RE.find(raw)?.groupValues?.get(1)?.toIntOrNull(),
            p99Ms = P99_RE.find(raw)?.groupValues?.get(1)?.toIntOrNull(),
            missedVsync = VSYNC_RE.find(raw)?.groupValues?.get(1)?.toIntOrNull(),
            slowUiThread = SLOW_UI_RE.find(raw)?.groupValues?.get(1)?.toIntOrNull(),
            slowDraw = SLOW_DRAW_RE.find(raw)?.groupValues?.get(1)?.toIntOrNull()
        )
    }
}
