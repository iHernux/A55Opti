package com.ihernux.a55opti.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkProgressTest {
    @Test fun countsCompletedPackagesOnly() {
        assertEquals(listOf(0, 33, 66, 100), (0..3).map { WorkProgress(it, 3).percent })
        assertEquals(99, WorkProgress(574, 575).percent)
        assertEquals(1f, WorkProgress(575, 575).fraction, 0f)
    }
    @Test(expected = IllegalArgumentException::class)
    fun emptyBatchHasNoPercentage() { WorkProgress(0, 0) }
}
