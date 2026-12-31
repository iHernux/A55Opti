package com.ihernux.a55opti.engine

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class AppLocaleTest {
    @After
    fun tearDown() {
        AppLocale.mode = AppLanguageMode.SYSTEM
    }

    @Test
    fun systemModeFollowsProvidedLocale() {
        AppLocale.mode = AppLanguageMode.SYSTEM
        assertTrue(AppLocale.isTurkish(Locale.forLanguageTag("tr-TR")))
        assertFalse(AppLocale.isTurkish(Locale.US))
        assertFalse(AppLocale.isTurkish(Locale.GERMAN))
    }

    @Test
    fun explicitModeOverridesSystemLocale() {
        AppLocale.mode = AppLanguageMode.EN
        assertFalse(AppLocale.isTurkish(Locale.forLanguageTag("tr-TR")))
        assertEquals("Clean", AppLocale.t("Temiz", "Clean"))

        AppLocale.mode = AppLanguageMode.TR
        assertTrue(AppLocale.isTurkish(Locale.US))
        assertEquals("Temiz", AppLocale.t("Temiz", "Clean"))
    }

    @Test
    fun rebootAdvisorProducesEnglishSummaryWhenRequested() {
        val hw = HardwareHealthSnapshot(
            uptimeHours = 84.0,
            memTotalKb = 8_000_000L,
            memAvailableKb = 2_400_000L,
            swapTotalKb = 4_000_000L,
            swapFreeKb = 80_000L,
            psiMemSomeAvg300 = 0.4,
            psiMemFullAvg300 = 0.2,
            systemServerPssMb = 350,
            systemUiPssMb = 400,
            systemUiSwapPssMb = 270
        )
        val advice = RebootAdvisor.evaluate(hw, systemUiGfx = null, bgDexoptRan = false, isTr = false)
        assertEquals(RebootVerdict.RECOMMENDED, advice.verdict)
        assertEquals("Recommended", advice.verdict.label(isTr = false))
        assertTrue(advice.summaryTr.contains("zRAM 98% full"))
        assertTrue(advice.summaryTr.contains("SystemUI 270 MB in swap"))
        assertTrue(advice.summaryTr.contains("Up: 3d 12h"))
    }

    @Test
    fun decisionEngineUsesEnglishRationaleInEnglishMode() {
        AppLocale.mode = AppLanguageMode.EN
        val engine = DecisionEngine()
        val now = 1_767_000_000_000L
        val pkg = RawPackageInfo(
            packageName = "com.example.social",
            label = "Social",
            uid = 10450,
            isSystem = false,
            isUpdatedSystem = false,
            isEnabled = true,
            isVmSafeMode = false,
            isDebuggable = false,
            isGame = false,
            isKeyboard = false,
            isAccessibilityService = false,
            isWidgetProvider = false,
            isActiveInstall = false,
            isLauncherOrHome = false,
            versionCode = 1L,
            lastUpdateTimeMs = now - 10L * 24L * 3_600_000L,
            firstInstallTimeMs = now - 10L * 24L * 3_600_000L,
            hasLaunchIntent = true
        )
        val report = engine.analyze(
            meta = ScanSnapshotMeta(
                timestampMs = now,
                accessMode = AccessMode.SHIZUKU_READ_ONLY,
                usageAccessGranted = true,
                scanDurationMs = 100L,
                batteryLevelPct = 80,
                batteryTempC = 32.0,
                thermalStatus = 0,
                thermalNote = "OK"
            ),
            packages = listOf(pkg),
            artRecords = mapOf(
                pkg.packageName to PackageArtRecord(pkg.packageName, ArtFilter.SPEED_PROFILE, "first-boot", false, emptyList())
            ),
            usageSummaries = emptyMap(),
            cooldowns = emptyMap()
        )
        val dec = report.decisions.first()
        assertEquals(DecisionOutcome.DO_NOTHING_ALREADY_OPTIMIZED, dec.outcome)
        assertEquals("Compiled", dec.outcome.label(isTr = false))
        assertTrue(dec.rationale.contains("Already speed-profile"))
    }
}
