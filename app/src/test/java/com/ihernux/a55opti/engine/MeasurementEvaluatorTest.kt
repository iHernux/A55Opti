package com.ihernux.a55opti.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MeasurementEvaluatorTest {
    @Test fun resolveOnlyTargetLauncher() {
        val raw = "priority=0 preferredOrder=0\nai.x.grok/.main.GrokActivity"
        assertEquals("ai.x.grok/.main.GrokActivity",
            com.ihernux.a55opti.collector.launcherComponent(raw, "ai.x.grok"))
        assertEquals(null, com.ihernux.a55opti.collector.launcherComponent(raw, "org.other"))
    }

    @Test fun requireColdAndCorrectActivity() {
        val raw = "Status: ok\nLaunchState: COLD\nActivity: org.reader/.Main\nTotalTime: 472\nWaitTime: 550"
        assertEquals(472L, coldLaunchTime(raw, "org.reader"))
        assertEquals(null, coldLaunchTime(raw.replace("COLD", "WARM"), "org.reader"))
        assertEquals(null, coldLaunchTime(raw, "org.other"))
        assertTrue(retryableLaunch(raw.replace("COLD", "WARM"), "org.reader"))
        assertFalse(retryableLaunch(raw.replace("COLD", "WARM"), "org.other"))
        assertFalse(retryableLaunch(raw, "org.reader"))
    }

    private val evaluator = MeasurementEvaluator()

    @Test
    fun soundAssistantNoTransitionIsInvalidAndTriggersCooldown() {
        val run = MeasurementRunInput(
            packageName = "com.samsung.android.soundassistant",
            recordedAtMs = 1000L,
            versionCode = 1L,
            screenTimeoutBeforeMs = 30_000L,
            screenTimeoutTestMs = 600_000L,
            screenTimeoutRestoredMs = 30_000L,
            returnedToPriorApp = true,
            baselineA1 = MeasurementPhase("A1", ArtFilter.VERIFY, ArtFilter.VERIFY, "vdex", listOf(500, 400, 410, 420, 405, 415, 400, 410, 420, 405, 415)),
            treatmentB = MeasurementPhase("B", ArtFilter.SPEED, ArtFilter.VERIFY, "verify", listOf(500, 400, 410, 420, 405, 415, 400, 410, 420, 405, 415)),
            controlA2 = MeasurementPhase("A2", ArtFilter.VERIFY, ArtFilter.VERIFY, "vdex", listOf(500, 400, 410, 420, 405, 415, 400, 410, 420, 405, 415))
        )
        val result = evaluator.evaluate(run)
        assertEquals(MeasurementVerdict.INVALID_NO_ART_TRANSITION, result.verdict)
        assertTrue(result.shouldTriggerCooldown)
        assertEquals(CooldownReason.NO_TRANSITION, result.cooldownReason)
    }

    @Test
    fun unrestoredScreenTimeoutInvalidatesMeasurement() {
        val run = MeasurementRunInput(
            packageName = "org.example.app",
            recordedAtMs = 1000L,
            versionCode = 1L,
            screenTimeoutBeforeMs = 30_000L,
            screenTimeoutTestMs = 600_000L,
            screenTimeoutRestoredMs = 600_000L,
            returnedToPriorApp = true,
            baselineA1 = MeasurementPhase("A1", ArtFilter.VERIFY, ArtFilter.VERIFY, "vdex", listOf(900, 740, 750, 760, 755, 745, 740, 750, 760, 755, 745)),
            treatmentB = MeasurementPhase("B", ArtFilter.SPEED, ArtFilter.SPEED, "cmdline", listOf(780, 620, 635, 630, 640, 625, 620, 635, 630, 640, 625)),
            controlA2 = MeasurementPhase("A2", ArtFilter.VERIFY, ArtFilter.VERIFY, "cmdline", listOf(880, 745, 760, 752, 748, 755, 745, 760, 752, 748, 755))
        )
        val result = evaluator.evaluate(run)
        assertEquals(MeasurementVerdict.INVALID_SCREEN_TIMEOUT_NOT_RESTORED, result.verdict)
        assertFalse(result.shouldTriggerCooldown)
    }

    @Test
    fun riskShortSeriesIsRejectedForInsufficientSamples() {
        val run = MeasurementRunInput(
            packageName = "com.hasbro.riskbigscreen",
            recordedAtMs = 1000L,
            versionCode = 1L,
            screenTimeoutBeforeMs = 30_000L,
            screenTimeoutTestMs = 600_000L,
            screenTimeoutRestoredMs = 30_000L,
            returnedToPriorApp = true,
            baselineA1 = MeasurementPhase("A1", ArtFilter.VERIFY, ArtFilter.VERIFY, "vdex-dm", listOf(1075, 756, 672, 624)),
            treatmentB = MeasurementPhase("B", ArtFilter.SPEED, ArtFilter.SPEED, "cmdline", listOf(710, 857, 768, 712)),
            controlA2 = MeasurementPhase("A2", ArtFilter.VERIFY, ArtFilter.VERIFY, "cmdline", listOf(828, 890, 707, 636))
        )
        val result = evaluator.evaluate(run)
        assertEquals(MeasurementVerdict.INVALID_INSUFFICIENT_SAMPLES, result.verdict)
    }

    @Test
    fun consistentImprovementAboveThresholdsIsAccepted() {
        val run = MeasurementRunInput(
            packageName = "org.example.app",
            recordedAtMs = 1000L,
            versionCode = 1L,
            screenTimeoutBeforeMs = 30_000L,
            screenTimeoutTestMs = 600_000L,
            screenTimeoutRestoredMs = 30_000L,
            returnedToPriorApp = true,
            baselineA1 = MeasurementPhase("A1", ArtFilter.VERIFY, ArtFilter.VERIFY, "vdex", listOf(920, 750, 745, 760, 755, 740, 750, 745, 760, 755, 740)),
            treatmentB = MeasurementPhase("B", ArtFilter.SPEED_PROFILE, ArtFilter.SPEED_PROFILE, "cmdline", listOf(760, 620, 630, 615, 625, 622, 620, 630, 615, 625, 622)),
            controlA2 = MeasurementPhase("A2", ArtFilter.VERIFY, ArtFilter.VERIFY, "cmdline", listOf(900, 748, 755, 752, 745, 760, 748, 755, 752, 745, 760))
        )
        val result = evaluator.evaluate(run)
        assertEquals(MeasurementVerdict.VALID_IMPROVEMENT, result.verdict)
        for (bad in listOf(run.copy(baselineA1 = run.baselineA1.copy(actualFilterAfter = null)),
            run.copy(controlA2 = run.controlA2.copy(actualFilterAfter = ArtFilter.SPEED_PROFILE)))) {
            assertEquals(MeasurementVerdict.INVALID_NO_ART_TRANSITION, evaluator.evaluate(bad).verdict)
            assertFalse(evaluator.evaluate(bad).shouldTriggerCooldown)
        }
        val observational = run.copy(observation = true,
            baselineA1 = run.baselineA1.copy(targetFilter = ArtFilter.SPEED_PROFILE,
                actualFilterAfter = ArtFilter.SPEED_PROFILE, actualReasonAfter = "install-dm"),
            controlA2 = MeasurementPhase("Unavailable", ArtFilter.MISSING, null, null, emptyList()))
        val beforeAfter = evaluator.evaluate(observational)
        assertEquals(MeasurementVerdict.OBSERVED, beforeAfter.verdict)
        assertFalse(beforeAfter.shouldTriggerCooldown)
        assertEquals(null, beforeAfter.deltaPct)
        assertEquals(0,beforeAfter.a2Stats.sampleCount)
        val malformed = observational.copy(treatmentB = run.treatmentB.copy(warmupAlreadyExcluded = true))
        assertEquals(MeasurementVerdict.INVALID_INSUFFICIENT_SAMPLES, evaluator.evaluate(malformed).verdict)
        val unchanged = observational.copy(treatmentB = run.treatmentB.copy(actualReasonAfter = "install-dm"))
        assertEquals(MeasurementVerdict.INVALID_NO_ART_TRANSITION, evaluator.evaluate(unchanged).verdict)
        assertFalse(evaluator.evaluate(unchanged).shouldTriggerCooldown)
        val noisy = run.copy(treatmentB = run.treatmentB.copy(
            launchTimesMs = listOf(800,400,400,400,400,600,600,800,800,800,800)))
        assertEquals(MeasurementVerdict.INVALID_INCONSISTENT_CONTROL, evaluator.evaluate(noisy).verdict)
        val device = run.copy(
            baselineA1 = run.baselineA1.copy(launchTimesMs = listOf(749,496,496,314,352,540,306,576,338,528,499)),
            treatmentB = run.treatmentB.copy(launchTimesMs = listOf(414,262,374,282,316,357,384,286,352,367,376)),
            controlA2 = run.controlA2.copy(launchTimesMs = listOf(651,520,488,675,491,481,523,464,498,508,499)))
        val observed = evaluator.evaluate(device)
        assertEquals(MeasurementVerdict.INVALID_INCONSISTENT_CONTROL, observed.verdict)
        assertEquals(190.0, observed.a1Stats.iqrMs!!, 0.01)
        assertEquals(141.5, observed.deltaMs!!, 0.01)
        assertFalse(observed.shouldTriggerCooldown)
        assertFalse(result.shouldTriggerCooldown)
        assertTrue((result.deltaMs ?: 0.0) >= 50.0)
        assertTrue((result.deltaPct ?: 0.0) >= 8.0)
    }

    @Test
    fun noGainWithEnoughSamplesTriggersCooldown() {
        val run = MeasurementRunInput(
            packageName = "com.hasbro.riskbigscreen",
            recordedAtMs = 1000L,
            versionCode = 2L,
            screenTimeoutBeforeMs = 30_000L,
            screenTimeoutTestMs = 600_000L,
            screenTimeoutRestoredMs = 30_000L,
            returnedToPriorApp = true,
            baselineA1 = MeasurementPhase("A1", ArtFilter.VERIFY, ArtFilter.VERIFY, "vdex-dm", listOf(1075, 756, 714, 720, 700, 710, 756, 714, 720, 700, 710)),
            treatmentB = MeasurementPhase("B", ArtFilter.SPEED, ArtFilter.SPEED, "cmdline", listOf(710, 740, 755, 735, 760, 745, 740, 755, 735, 760, 745)),
            controlA2 = MeasurementPhase("A2", ArtFilter.VERIFY, ArtFilter.VERIFY, "cmdline", listOf(828, 765, 770, 760, 750, 768, 765, 770, 760, 750, 768))
        )
        val result = evaluator.evaluate(run)
        val variable = evaluator.evaluate(run.copy(treatmentB = run.treatmentB.copy(
            launchTimesMs = listOf(720,500,500,500,500,720,720,900,900,900,900))))
        assertEquals(MeasurementVerdict.INVALID_INCONSISTENT_CONTROL, variable.verdict)
        assertFalse(variable.shouldTriggerCooldown)
        assertEquals(MeasurementVerdict.VALID_NO_GAIN, result.verdict)
        assertTrue(result.shouldTriggerCooldown)
        assertEquals(CooldownReason.NO_GAIN, result.cooldownReason)
    }
}
