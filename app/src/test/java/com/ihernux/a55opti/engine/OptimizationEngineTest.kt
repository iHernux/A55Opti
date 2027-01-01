package com.ihernux.a55opti.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OptimizationEngineTest {
    @Test fun powerSourceAndStatusMustAgree() {
        assertTrue(OptimizationEngine.isCharging(1, 2))
        assertTrue(OptimizationEngine.isCharging(2, 5))
        assertFalse(OptimizationEngine.isCharging(0, 2))
        assertFalse(OptimizationEngine.isCharging(1, 4))
        assertFalse(OptimizationEngine.isCharging(1, 1))
    }

    @Test fun jobNeedsCompletionMarker() {
        check(!OptimizationEngine.jobFinished("Job cancelled."))
        check(!OptimizationEngine.jobFinished(""))
        check(OptimizationEngine.jobFinished("Job finished."))
    }


    private fun decision(
        pkg: String,
        outcome: DecisionOutcome,
        status: ArtFilter = ArtFilter.VERIFY,
        protections: List<ProtectionReason> = emptyList()
    ) = DecisionRecord(
        packageName = pkg,
        label = pkg,
        uid = 10400,
        sharedUidCount = 1,
        outcome = outcome,
        score = 50.0,
        uncertainty = 0.0,
        protectionReasons = protections,
        rationale = "",
        artStatus = status,
        artReason = "vdex",
        hasVerifySplit = false,
        foregroundMs14d = 0L,
        launchCountObserved = 0,
        observedLaunchDays = 10,
        emaDailyForegroundMs = 0.0,
        backgroundWarning = false
    )

    private fun reportOf(items: List<DecisionRecord>) = AnalysisReport(
        meta = ScanSnapshotMeta(
            timestampMs = 1L,
            accessMode = AccessMode.SHIZUKU_READ_ONLY,
            usageAccessGranted = true,
            scanDurationMs = 10L,
            batteryLevelPct = 70,
            batteryTempC = 31.0,
            thermalStatus = 0,
            thermalNote = "Normal"
        ),
        totalPackages = items.size,
        thirdPartyPackages = items.size,
        systemPackages = 0,
        sharedUidGroupCount = 0,
        sharedUidPackageCount = 0,
        verifyTotal = items.count { it.artStatus == ArtFilter.VERIFY },
        verifySystem = 0,
        verifyThirdParty = items.count { it.artStatus == ArtFilter.VERIFY },
        speedProfileTotal = items.count { it.artStatus == ArtFilter.SPEED_PROFILE },
        speedTotal = 0,
        missingArtTotal = 0,
        candidateCount = items.count { it.outcome == DecisionOutcome.CANDIDATE },
        isHealthyNoOp = items.none { it.outcome == DecisionOutcome.CANDIDATE },
        sharedUidGroups = emptyList(),
        decisions = items
    )

    @Test
    fun validatesSafePackageNamesOnly() {
        assertTrue(OptimizationEngine.validatePackageName("com.android.chrome"))
        assertFalse(OptimizationEngine.validatePackageName("com.ihernux.a55opti"))
        assertFalse(OptimizationEngine.validatePackageName(""))
        assertFalse(OptimizationEngine.validatePackageName("com.evil;rm -rf /"))
        assertFalse(OptimizationEngine.validatePackageName("com.bad package"))
        assertFalse(OptimizationEngine.validatePackageName("com.bad\"quote"))
    }

    @Test
    fun thermalGuardStopsAtStatusThreeOrFortyCelsius() {
        assertTrue(OptimizationEngine.isThermalSafe(0, 32.5))
        assertTrue(OptimizationEngine.isThermalSafe(2, 39.9))
        assertFalse(OptimizationEngine.isThermalSafe(3, 39.9))
        assertFalse(OptimizationEngine.isThermalSafe(4, 32.0))
        assertFalse(OptimizationEngine.isThermalSafe(0, 40.0))
        assertFalse(OptimizationEngine.isThermalSafe(null, null))
        assertFalse(OptimizationEngine.isThermalSafe(null, 32.0))
        assertFalse(OptimizationEngine.isThermalSafe(0, null))
        assertFalse(OptimizationEngine.isThermalSafe(-1, 32.0))
        assertFalse(OptimizationEngine.isThermalSafe(0, Double.NaN))
    }

    @Test
    fun selectsStrictTargetsByModeAndRespectsAllProtections() {
        val report = reportOf(
            listOf(
                decision("org.app.candidate", DecisionOutcome.CANDIDATE),
                decision("org.app.lowusage", DecisionOutcome.DO_NOTHING_LOW_USAGE),
                decision("org.app.recent", DecisionOutcome.DO_NOTHING_RECENT_UPDATE),
                decision("org.app.cooldown", DecisionOutcome.DO_NOTHING_COOLDOWN),
                decision("org.app.already", DecisionOutcome.DO_NOTHING_ALREADY_OPTIMIZED, ArtFilter.SPEED_PROFILE),
                decision("com.game.test", DecisionOutcome.DO_NOTHING_PROTECTED, protections = listOf(ProtectionReason.GAME)),
                decision("com.glucowise.app", DecisionOutcome.DO_NOTHING_PROTECTED, protections = listOf(ProtectionReason.HEALTH_APP)),
                decision("com.sys.test", DecisionOutcome.DO_NOTHING_PROTECTED, protections = listOf(ProtectionReason.SYSTEM_PACKAGE))
            )
        )

        val fast = OptimizationEngine.selectTargets(report, OptimizationMode.SELECTIVE_FAST).map { it.packageName }
        assertEquals(listOf("org.app.candidate"), fast)

        val maintenance = OptimizationEngine.selectTargets(report, OptimizationMode.UPDATE_MAINTENANCE).map { it.packageName }
        assertEquals(
            listOf("org.app.candidate"),
            maintenance
        )
    }
}
