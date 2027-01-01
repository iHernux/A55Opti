package com.ihernux.a55opti.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OptimizationEngineTest {
    @Test fun scanDeltaAndProfileProtection() {
        val low = decision("org.example.reader", DecisionOutcome.DO_NOTHING_LOW_USAGE)
        val ready = low.copy(outcome = DecisionOutcome.CANDIDATE)
        val compiled = ready.copy(artStatus = ArtFilter.SPEED_PROFILE, artReason = "install-dm")
        val done = compiled.copy(artReason = "cmdline", outcome = DecisionOutcome.DO_NOTHING_ALREADY_OPTIMIZED)
        assertTrue(compareScans(emptyList(),listOf(ready)).isEmpty())
        assertTrue(compareScans(listOf(ready),listOf(ready)).isEmpty())
        assertEquals(ready,compareScans(listOf(low),listOf(ready)).single().after)
        assertEquals(compiled,compareScans(listOf(compiled),listOf(done)).single().before)
        assertTrue(OptimizationEngine.measurementTargets(reportOf(listOf(compiled))).isEmpty())
        assertEquals(ready,OptimizationEngine.measurementTargets(reportOf(listOf(ready))).single())
    }

    @Test fun protectionAndArtFiltersAreIndependent() {
        val protected = decision("org.reader", DecisionOutcome.DO_NOTHING_PROTECTED)
        val profile = protected.copy(artStatus = ArtFilter.SPEED_PROFILE, artReason = "install-dm", hasVerifySplit = true)
        val query = PackageQuery(DecisionOutcome.DO_NOTHING_PROTECTED, ArtView.VERIFY, "READER")
        assertTrue(query.matches(protected))
        assertFalse(query.matches(profile))
        assertFalse(query.matches(protected.copy(outcome = DecisionOutcome.CANDIDATE)))
        assertTrue(query.copy(art = ArtView.INSTALL).matches(profile))
        assertTrue(query.copy(art = ArtView.SPLIT).matches(profile))
        assertFalse(query.copy(text = "unknown").matches(protected))
        assertTrue(query.copy(text = protected.uid.toString()).matches(protected))
    }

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
    fun selectsOnlyEligibleTargetsAndRespectsAllProtections() {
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

        val fast = OptimizationEngine.selectTargets(report).map { it.packageName }
        assertEquals(listOf("org.app.candidate"), fast)

    }
}
