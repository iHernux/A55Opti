package com.ihernux.a55opti.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class DecisionEngineTest {
    private val engine = DecisionEngine()
    private val nowMs = 1_798_700_000_000L
    private val tenDaysAgo = nowMs - 10L * 24L * 60L * 60L * 1000L

    private fun normalPkg(
        name: String,
        uid: Int = 10499,
        lastUpdateMs: Long = tenDaysAgo,
        version: Long = 10L
    ) = RawPackageInfo(
        packageName = name,
        label = name,
        uid = uid,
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
        versionCode = version,
        lastUpdateTimeMs = lastUpdateMs,
        firstInstallTimeMs = tenDaysAgo,
        hasLaunchIntent = true
    )

    private fun meta(mode: AccessMode, usageGranted: Boolean = true) = ScanSnapshotMeta(
        timestampMs = nowMs,
        accessMode = mode,
        usageAccessGranted = usageGranted,
        scanDurationMs = 120L,
        batteryLevelPct = 70,
        batteryTempC = 30.0,
        thermalStatus = 0,
        thermalNote = "Normal"
    )

    @Test
    fun missingShizukuProducesUncertainAndNotHealthyNoOp() {
        val pkg = normalPkg("org.example.reader")
        val usage = UsageWindowSummary(pkg.packageName, 30 * 60_000L, 12, 10, 7, nowMs, 3 * 60_000.0, false)
        val report = engine.analyze(
            meta = meta(AccessMode.NORMAL_ONLY),
            packages = listOf(pkg),
            artRecords = emptyMap(),
            usageSummaries = mapOf(pkg.packageName to usage),
            cooldowns = emptyMap()
        )
        assertEquals(0, report.candidateCount)
        assertFalse(report.isHealthyNoOp)
        assertEquals(DecisionOutcome.DO_NOTHING_UNCERTAIN, report.decisions.single().outcome)
    }

    @Test
    fun missingUsagePermissionDoesNotMeanHealthy() {
        val pkg = normalPkg("org.example.reader")
        val art = PackageArtRecord(pkg.packageName, ArtFilter.VERIFY, "vdex", false, emptyList())
        val report = engine.analyze(
            meta = meta(AccessMode.SHIZUKU_READ_ONLY, usageGranted = false),
            packages = listOf(pkg),
            artRecords = mapOf(pkg.packageName to art),
            usageSummaries = emptyMap(),
            cooldowns = emptyMap()
        )
        assertFalse(report.isHealthyNoOp)
        assertEquals(DecisionOutcome.DO_NOTHING_UNCERTAIN, report.decisions.single().outcome)
    }

    @Test fun unsupportedFiltersAreNeitherCompiledNorHealthy() {
        val pkg = normalPkg("org.reader")
        for (filter in listOf(ArtFilter.RUN_FROM_APK, ArtFilter.QUICKEN, ArtFilter.UNKNOWN, ArtFilter.MISSING)) {
            val report = engine.analyze(meta(AccessMode.SHIZUKU_READ_ONLY), listOf(pkg),
                mapOf(pkg.packageName to PackageArtRecord(pkg.packageName, filter, "unknown", false, emptyList())),
                emptyMap(), emptyMap())
            assertEquals(DecisionOutcome.DO_NOTHING_UNCERTAIN, report.decisions.single().outcome)
            assertFalse(report.isHealthyNoOp)
        }
    }

    private val base = SystemStamp(37, "build1", "2026-12", "90000", "101", "m1", "a=1")
    private val update = base.copy(sdk = 38, build = "build2")
    private val reader = normalPkg("org.reader")
    private fun scan(old: UpdateHistory?, stamp: SystemStamp, filter: ArtFilter,
                     pkg: RawPackageInfo = reader, at: Long = nowMs, reason: String = "boot-after-ota") =
        UpdateScan.compare(old, stamp, at, listOf(pkg), mapOf(pkg.packageName to
            PackageArtRecord(pkg.packageName, filter, reason, false, emptyList())))

    @Test fun systemChangesArePrioritizedAndMissingSignalsAreNotUpdates() {
        assertEquals(null, base.changeFrom(null))
        assertEquals(null, base.changeFrom(base))
        assertEquals(null, base.copy(art = "", oneUi = "", metadata = "", modules = "").changeFrom(base))
        assertEquals(base, base.copy(art = "", oneUi = "", metadata = "", modules = "").retainingMissing(base))
        assertEquals(UpdateKind.ANDROID, update.changeFrom(base))
        assertEquals(UpdateKind.ONE_UI, base.copy(oneUi = "90100", patch = "next").changeFrom(base))
        assertEquals(UpdateKind.ART, base.copy(art = "102", modules = "a=2").changeFrom(base))
        assertEquals(UpdateKind.SECURITY, base.copy(patch = "next", build = "build2").changeFrom(base))
        assertEquals(UpdateKind.FIRMWARE, base.copy(build = "build2").changeFrom(base))
        assertEquals(UpdateKind.MODULE, base.copy(metadata = "m2").changeFrom(base))
        assertEquals(UpdateKind.MODULE, base.copy(modules = "a=2").changeFrom(base))
    }

    @Test fun recoveryRequiresAnUnchangedPreviouslyCompiledPackageAndSystemChange() {
        val prior = scan(null, base, ArtFilter.SPEED_PROFILE).next
        assertTrue(scan(null, update, ArtFilter.VERIFY).affected.isEmpty())
        assertTrue(scan(prior, base, ArtFilter.VERIFY).affected.isEmpty())
        assertTrue(scan(prior, update, ArtFilter.SPEED_PROFILE).affected.isEmpty())
        assertTrue(scan(prior, update, ArtFilter.MISSING).affected.isEmpty())
        assertTrue(scan(prior, update, ArtFilter.VERIFY, reason = "cmdline").affected.isEmpty())
        assertTrue(scan(prior, update, ArtFilter.VERIFY, reader.copy(uid = 10332)).affected.isEmpty())
        assertTrue(scan(prior, update, ArtFilter.VERIFY, reader.copy(versionCode = 11)).affected.isEmpty())
        assertTrue(scan(prior, update, ArtFilter.VERIFY, reader.copy(lastUpdateTimeMs = nowMs - 5)).affected.isEmpty())
        assertTrue(scan(prior, update, ArtFilter.VERIFY, at = nowMs + 46L * 86400000).affected.isEmpty())
        assertEquals(setOf(reader.packageName), scan(prior, update, ArtFilter.VERIFY).affected)
    }

    @Test fun pendingRecoveryCanBeReviewedButCannotRepeatAfterExpiryOrCompletion() {
        val prior = scan(null, base, ArtFilter.SPEED).next
        val pending = scan(prior, update, ArtFilter.VERIFY).next
        assertEquals(1, scan(pending, update, ArtFilter.VERIFY, at = nowMs + 100).affected.size)
        assertTrue(scan(pending, update, ArtFilter.VERIFY, at = nowMs + 7L * 86400000).affected.isEmpty())
        val done = scan(pending, update, ArtFilter.SPEED_PROFILE).next
        assertTrue(scan(done, update, ArtFilter.VERIFY).affected.isEmpty())
        val dismissed = pending.copy(pending = emptyMap(), kind = null)
        assertTrue(scan(dismissed, update, ArtFilter.VERIFY).affected.isEmpty())
    }

    @Test fun partialRunRetainsOnlyTheRemainingRegression() {
        val game = reader.copy(packageName = "org.game", uid = 11666)
        val packages = listOf(reader, game)
        fun record(name: String, filter: ArtFilter) = PackageArtRecord(name, filter, "boot-after-ota", false, emptyList())
        fun compare(old: UpdateHistory?, stamp: SystemStamp, a: ArtFilter, b: ArtFilter) =
            UpdateScan.compare(old, stamp, nowMs, packages, mapOf(reader.packageName to record(reader.packageName, a),
                game.packageName to record(game.packageName, b)))
        val initial = compare(null, base, ArtFilter.SPEED_PROFILE, ArtFilter.SPEED_PROFILE)
        val both = compare(initial.next, update, ArtFilter.VERIFY, ArtFilter.VERIFY)
        assertEquals(2, both.affected.size)
        val partial = compare(both.next, update, ArtFilter.SPEED_PROFILE, ArtFilter.VERIFY)
        assertEquals(setOf(game.packageName), partial.affected)
        assertEquals(both.next.until, partial.next.until)
    }

    @Test fun majorAndMinorWindowsRespectActualForegroundTime() {
        val prior = scan(null, base, ArtFilter.SPEED_PROFILE).next
        val major = scan(prior, update, ArtFilter.VERIFY)
        val minor = scan(prior, base.copy(patch = "next"), ArtFilter.VERIFY)
        fun use(day: Long, ms: Long = 60000) = listOf(DailyUsageEntry(reader.packageName, day, ms, 0))
        assertTrue(major.hasRecentUse(use(71), 100))
        assertFalse(major.hasRecentUse(use(70), 100))
        assertFalse(minor.hasRecentUse(use(86), 100))
        assertTrue(minor.hasRecentUse(use(87), 100))
        assertFalse(minor.hasRecentUse(use(100, 59999), 100))
        assertFalse(major.hasRecentUse(use(101), 100))
    }

    @Test fun updateCannotBypassProtectionCooldownOrMissingAccess() {
        val name = reader.packageName
        fun outcome(pkg: RawPackageInfo = reader, access: Boolean = true, blocked: Boolean = false, relaxed: Boolean = true) =
            engine.analyze(meta(AccessMode.SHIZUKU_READ_ONLY, access), listOf(pkg),
                mapOf(name to PackageArtRecord(name, ArtFilter.VERIFY, "boot-after-ota", false, emptyList())),
                mapOf(name to UsageWindowSummary(name, 60000, 1, 1, 1, nowMs, 0.0, false)),
                if (blocked) mapOf(name to CooldownEntry(name, CooldownReason.NO_GAIN, nowMs, pkg.versionCode,
                    pkg.lastUpdateTimeMs, Long.MAX_VALUE, "")) else emptyMap(),
                if (relaxed) mapOf(name to 14) else emptyMap()).decisions.single().outcome
        assertEquals(DecisionOutcome.DO_NOTHING_LOW_USAGE, outcome(relaxed = false))
        assertEquals(DecisionOutcome.CANDIDATE, outcome())
        assertEquals(DecisionOutcome.DO_NOTHING_PROTECTED, outcome(reader.copy(isKeyboard = true)))
        assertEquals(DecisionOutcome.DO_NOTHING_UNCERTAIN, outcome(access = false))
        assertEquals(DecisionOutcome.DO_NOTHING_COOLDOWN, outcome(blocked = true))
    }

    @Test fun updateDayReplayAdmitsOnlyUsageAfterUpdate() {
        val name = "org.reader"
        val start = nowMs - 3_600_000L
        val pkg = normalPkg(name, lastUpdateMs = start)
        val zone = java.time.ZoneId.of("Europe/Istanbul")
        val day = java.time.Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().toEpochDay()
        val timeline = UsageTimeline(zone, start - 86_400_000, nowMs, mapOf(name to start))
        repeat(10) { i ->
            val time = start + 60_000L * i
            timeline.resume(name,"activity",time)
            timeline.interrupt(time + 30_000)
        }
        val observed = timeline.finish(emptyList())
        fun decide(rows: List<DailyUsageEntry>): DecisionOutcome {
            val usage = EmaUsageLearner.summarizeWindow(name, rows, day, 14, observed.observedDays,
                observed.lastUse.getValue(name), false, 0.25)
            return engine.analyze(meta(AccessMode.SHIZUKU_READ_ONLY), listOf(pkg),
                mapOf(name to PackageArtRecord(name,ArtFilter.VERIFY,"install",false,emptyList())),
                mapOf(name to usage), emptyMap()).decisions.single().outcome
        }
        val changeDay = java.time.Instant.ofEpochMilli(start).atZone(zone).toLocalDate().toEpochDay()
        assertEquals(DecisionOutcome.DO_NOTHING_LOW_USAGE, decide(observed.entries.filter { it.epochDay > changeDay }))
        assertEquals(DecisionOutcome.CANDIDATE, decide(observed.entries))
    }

    @Test fun partialArtAndNoGainArePackageScoped() {
        val pkg = normalPkg("org.example.reader")
        val missing = normalPkg("org.example.missing", uid = 10500)
        val name = pkg.packageName
        val blocked = CooldownEntry(name, CooldownReason.NO_GAIN, nowMs, pkg.versionCode,
            pkg.lastUpdateTimeMs, Long.MAX_VALUE, "")
        fun analyze(item: RawPackageInfo) = engine.analyze(meta(AccessMode.SHIZUKU_READ_ONLY),
            listOf(item, missing), mapOf(name to PackageArtRecord(name, ArtFilter.VERIFY, "install", false, emptyList())),
            mapOf(name to UsageWindowSummary(name, 300000, 4, 3, 3, nowMs, 0.0, false)), mapOf(name to blocked))
        assertEquals(0, analyze(pkg).candidateCount)
        assertTrue(analyze(pkg).decisions.single { it.packageName == name }.rationale.contains(
            AppLocale.t("Güncellenene kadar", "until the next update")))
        val updated = analyze(pkg.copy(versionCode = 11))
        assertEquals(1, updated.missingArtTotal)
        assertEquals(1, updated.candidateCount)
        assertEquals(DecisionOutcome.DO_NOTHING_UNCERTAIN, updated.decisions.single { it.packageName == missing.packageName }.outcome)
    }

    @Test fun usageAlternativesRespectExactTimeBoundariesAndArtState() {
        for (factor in 1..2) {
            val policy = UsagePolicy(EngineThresholds(), refresh = factor == 2)
            fun qualifies(ms: Long, starts: Int?, days: Int = 1, game: Boolean = false) =
                policy.match(UsageWindowSummary("test", ms * factor, starts, days, 3, nowMs, 0.0, false), game) != null
            assertTrue(qualifies(300000, 10))
            assertFalse(qualifies(299999, 10))
            assertTrue(qualifies(300000, null, 3))
            assertFalse(qualifies(300000, 9, 2))
            assertFalse(qualifies(1799999, 2))
            assertTrue(qualifies(1800000, 2))
            assertFalse(qualifies(3600000, 1))
            assertFalse(qualifies(3599999, 1, game = true))
            assertTrue(qualifies(3600000, 1, game = true))
            assertFalse(qualifies(3600000, 10, days = 0, game = true))
        }
    }

    @Test fun gameEligibilityHonorsDisabledStateAndInstallProfileThreshold() {
        val pkg = normalPkg("org.demo.game").copy(isGame = true)
        val name = pkg.packageName
        fun count(filter: ArtFilter, minutes: Long, enabled: Boolean = true) =
            engine.analyze(meta(AccessMode.SHIZUKU_READ_ONLY), listOf(pkg.copy(isEnabled = enabled)),
                mapOf(name to PackageArtRecord(name, filter, "install-dm", false, emptyList())),
                mapOf(name to UsageWindowSummary(name, minutes * 60000, 1, 1, 1, nowMs, 0.0, false)),
                emptyMap()).candidateCount
        assertEquals(1, count(ArtFilter.VERIFY, 60))
        assertEquals(0, count(ArtFilter.SPEED_PROFILE, 60))
        assertEquals(1, count(ArtFilter.SPEED_PROFILE, 120))
        assertEquals(0, count(ArtFilter.VERIFY, 120, false))
    }

    @Test fun refreshRequiresPostUpdateDaysAndNeverIncludesSelf() {
        fun check(name: String, days: Int, reason: String, used: Long = nowMs): Int {
            val pkg = normalPkg(name)
            return engine.analyze(meta(AccessMode.SHIZUKU_READ_ONLY), listOf(pkg),
                mapOf(name to PackageArtRecord(name, ArtFilter.SPEED_PROFILE, reason, false, emptyList())),
                mapOf(name to UsageWindowSummary(name, 600000, 5, days, 5, used, 0.0, false)),
                emptyMap()).candidateCount
        }
        assertEquals(1, check("org.reader", 3, "install-dm"))
        assertEquals(0, check("org.reader", 2, "install"))
        assertEquals(0, check("org.reader", 5, "cmdline"))
        assertEquals(0, check("org.reader", 5, "bg-dexopt"))
        assertEquals(0, check("org.reader", 5, "install", 1L))
        assertEquals(0, check("com.ihernux.a55opti", 5, "install"))
    }

    @Test
    fun eligibleThirdPartyVerifyBecomesCandidate() {
        val pkg = normalPkg("org.example.reader")
        val art = PackageArtRecord(pkg.packageName, ArtFilter.VERIFY, "vdex", false, emptyList())
        val usage = UsageWindowSummary(pkg.packageName, 25 * 60_000L, 10, 8, 5, nowMs, 2 * 60_000.0, false)
        val report = engine.analyze(
            meta = meta(AccessMode.SHIZUKU_READ_ONLY),
            packages = listOf(pkg),
            artRecords = mapOf(pkg.packageName to art),
            usageSummaries = mapOf(pkg.packageName to usage),
            cooldowns = emptyMap()
        )
        assertEquals(1, report.candidateCount)
        assertEquals(DecisionOutcome.CANDIDATE, report.decisions.single().outcome)
    }

    @Test
    fun recentUpdateAndBackgroundWarningAndCooldownAreRespected() {
        val recentPkg = normalPkg("org.example.recent", uid = 10491, lastUpdateMs = nowMs - 2L * 60L * 60L * 1000L)
        val bgPkg = normalPkg("org.example.bgonly", uid = 10492)
        val cooledPkg = normalPkg("org.example.cooled", uid = 10493, version = 5L)

        val artMap = mapOf(
            recentPkg.packageName to PackageArtRecord(recentPkg.packageName, ArtFilter.VERIFY, "install", false, emptyList()),
            bgPkg.packageName to PackageArtRecord(bgPkg.packageName, ArtFilter.VERIFY, "vdex", false, emptyList()),
            cooledPkg.packageName to PackageArtRecord(cooledPkg.packageName, ArtFilter.VERIFY, "cmdline", false, emptyList())
        )
        val usageMap = mapOf(
            bgPkg.packageName to UsageWindowSummary(bgPkg.packageName, 10_000L, 0, 5, 5, nowMs, 1_000.0, backgroundWarning = true),
            cooledPkg.packageName to UsageWindowSummary(cooledPkg.packageName, 40 * 60_000L, 15, 10, 7, nowMs, 3 * 60_000.0, false)
        )
        val cooldowns = mapOf(
            cooledPkg.packageName to CooldownEntry(
                packageName = cooledPkg.packageName,
                reason = CooldownReason.NO_GAIN,
                recordedAtMs = nowMs - 1000L,
                versionCode = 5L,
                lastUpdateTimeMs = cooledPkg.lastUpdateTimeMs,
                expiresAtMs = nowMs + 100_000_000L,
                note = "Kazanç yok"
            )
        )

        // A recent update alone is insufficient.
        val report = engine.analyze(
            meta = meta(AccessMode.SHIZUKU_READ_ONLY),
            packages = listOf(recentPkg, bgPkg, cooledPkg),
            artRecords = artMap,
            usageSummaries = usageMap,
            cooldowns = cooldowns
        )
        assertEquals(0, report.candidateCount)
        assertTrue(report.isHealthyNoOp)
        assertEquals(DecisionOutcome.DO_NOTHING_LOW_USAGE, report.decisions.first { it.packageName == recentPkg.packageName }.outcome)
        assertEquals(DecisionOutcome.DO_NOTHING_LOW_USAGE, report.decisions.first { it.packageName == bgPkg.packageName }.outcome)
        val waiting = report.decisions.first { it.packageName == cooledPkg.packageName }
        assertEquals(DecisionOutcome.DO_NOTHING_COOLDOWN, waiting.outcome)
        assertTrue(waiting.rationale.contains(AppLocale.t("1 gün 3 sa", "1 d 3 h")))

        // Custom 48h grace window still produces DO_NOTHING_RECENT_UPDATE.
        val strictEngine = DecisionEngine(EngineThresholds(postUpdateCooldownMs = 48L * 60L * 60L * 1000L))
        val strictReport = strictEngine.analyze(
            meta = meta(AccessMode.SHIZUKU_READ_ONLY),
            packages = listOf(recentPkg, bgPkg, cooledPkg),
            artRecords = artMap,
            usageSummaries = usageMap,
            cooldowns = cooldowns
        )
        assertEquals(0, strictReport.candidateCount)
        assertTrue(strictReport.isHealthyNoOp)
        assertEquals(DecisionOutcome.DO_NOTHING_RECENT_UPDATE, strictReport.decisions.first { it.packageName == recentPkg.packageName }.outcome)
    }

    @Test
    fun realA55CsvMatchesObservedCountsWhenPresent() {
        val csvPath = System.getenv("A55_SNAPSHOT_CSV")?.takeIf { it.isNotBlank() }
        assumeTrue("A55_SNAPSHOT_CSV tanımlı değil; yerel snapshot testi atlanıyor.", csvPath != null)
        val csvFile = File(csvPath!!)
        assumeTrue("Yerel A55 CSV dosyası bu ortamda yok; atlanıyor.", csvFile.exists())

        val lines = csvFile.readLines(Charsets.UTF_8).drop(1).filter { it.isNotBlank() }
        val pkgs = mutableListOf<RawPackageInfo>()
        val art = mutableMapOf<String, PackageArtRecord>()

        for (line in lines) {
            val cols = line.split(";")
            val pkgName = cols[0].removePrefix("\uFEFF")
            val isSystem = cols[1] == "Sistem"
            val uid = cols[2].toInt()
            val disabled = cols[4] == "1"
            val filter = ArtFilter.parse(cols[9])
            pkgs += RawPackageInfo(
                packageName = pkgName,
                label = pkgName,
                uid = uid,
                isSystem = isSystem,
                isUpdatedSystem = false,
                isEnabled = !disabled,
                isVmSafeMode = false,
                isDebuggable = false,
                isGame = pkgName == "com.hasbro.riskbigscreen",
                isKeyboard = false,
                isAccessibilityService = false,
                isWidgetProvider = pkgName == "com.ihernux.glasswidgets",
                isActiveInstall = false,
                isLauncherOrHome = false,
                versionCode = 1L,
                lastUpdateTimeMs = tenDaysAgo,
                firstInstallTimeMs = tenDaysAgo,
                hasLaunchIntent = true
            )
            art[pkgName] = PackageArtRecord(pkgName, filter, "", false, emptyList())
        }

        val report = engine.analyze(
            meta = meta(AccessMode.SHIZUKU_READ_ONLY, usageGranted = true),
            packages = pkgs,
            artRecords = art,
            usageSummaries = emptyMap(),
            cooldowns = emptyMap()
        )

        assertEquals(575, report.totalPackages)
        assertEquals(11, report.sharedUidGroupCount)
        assertEquals(130, report.sharedUidPackageCount)
        assertEquals(256, report.verifyTotal)
        assertEquals(241, report.verifySystem)
        assertEquals(15, report.verifyThirdParty)
        assertEquals(0, report.candidateCount)
        assertEquals(73, report.missingArtTotal)
        assertTrue(report.decisions.any { it.outcome == DecisionOutcome.DO_NOTHING_UNCERTAIN })
        assertFalse(report.isHealthyNoOp)
    }
}
