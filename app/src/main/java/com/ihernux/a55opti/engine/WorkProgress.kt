package com.ihernux.a55opti.engine

/** Only count work that finished. Unknown work has no percentage. */
data class WorkProgress(val completed: Int, val total: Int) {
    init { require(total > 0 && completed in 0..total) }
    val fraction: Float get() = completed.toFloat() / total
    val percent: Int get() = (completed * 100L / total).toInt()
}
