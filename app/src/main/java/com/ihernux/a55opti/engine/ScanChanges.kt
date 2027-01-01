package com.ihernux.a55opti.engine

data class ScanChange(val before: DecisionRecord?, val after: DecisionRecord?) {
    val label get() = (after ?: requireNotNull(before)).label
    val name get() = (after ?: requireNotNull(before)).packageName
}

internal fun compareScans(old: List<DecisionRecord>, fresh: List<DecisionRecord>): List<ScanChange> {
    if (old.isEmpty() || fresh.isEmpty()) return emptyList()
    val before = old.associateBy { it.packageName }
    val after = fresh.associateBy { it.packageName }
    return (before.keys + after.keys).mapNotNull { name ->
        val a = before[name]
        val b = after[name]
        val was = a?.outcome == DecisionOutcome.CANDIDATE
        val now = b?.outcome == DecisionOutcome.CANDIDATE
        if (was != now || (was && now && (a?.artStatus != b?.artStatus || a?.artReason != b?.artReason)))
            ScanChange(a,b) else null
    }.sortedBy { it.label }
}

data class ScanTiming(val inventoryMs: Long, val artMs: Long, val analysisMs: Long, val persistenceMs: Long)
