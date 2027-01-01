package com.ihernux.a55opti.engine

import com.ihernux.a55opti.collector.BoundedCommand
import org.junit.Assert.*
import org.junit.Test

class CommandSafetyTest {
    @Test(timeout = 4000)
    fun guardCanStopLongCommandAfterStart() {
        if (!java.io.File("/bin/sleep").canExecute()) return
        var checks = 0
        assertEquals("ERR:SAFETY", BoundedCommand.run(listOf("/bin/sleep", "8"), 10000) { ++checks == 1 })
        assertEquals(2, checks)
    }

    @Test(timeout = 3000)
    fun deadlineIncludesReadingOutput() {
        if (java.io.File("/bin/sh").canExecute()) {
            assertEquals("ERR:TIMEOUT", BoundedCommand.run(listOf("/bin/sh", "-c", "printf working; exec sleep 8"), 250))
        }
    }

    @Test
    fun outputAndExitStatusAreBothChecked() {
        if (java.io.File("/bin/sh").canExecute()) {
            assertEquals("Success\n", BoundedCommand.run(listOf("/bin/sh", "-c", "echo Success"), 3000))
            assertTrue(BoundedCommand.run(listOf("/bin/sh", "-c", "echo Success; exit 3"), 3000)
                .startsWith("ERR:EXIT_3"))
        }
    }

    @Test
    fun failedOrMissingResultsAreNotUnchangedPackages() {
        assertFalse(OptimizationEngine.canVerifyResult("ERR:TIMEOUT", ArtFilter.VERIFY))
        assertFalse(OptimizationEngine.canVerifyResult("Failure", ArtFilter.SPEED_PROFILE))
        assertFalse(OptimizationEngine.canVerifyResult("Success", ArtFilter.MISSING))
        assertFalse(OptimizationEngine.canVerifyResult("Success", ArtFilter.UNKNOWN))
        assertTrue(OptimizationEngine.canVerifyResult("Success\n", ArtFilter.VERIFY))
        assertTrue(OptimizationEngine.canVerifyResult("Success", ArtFilter.SPEED_PROFILE))
    }
}
