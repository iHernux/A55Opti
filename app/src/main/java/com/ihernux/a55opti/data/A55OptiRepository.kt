package com.ihernux.a55opti.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.ihernux.a55opti.collector.NormalPackageCollector
import com.ihernux.a55opti.collector.ShizukuReadOnlyBridge
import com.ihernux.a55opti.collector.ShizukuStatus
import com.ihernux.a55opti.engine.WorkProgress
import com.ihernux.a55opti.engine.isInstallProfile
import com.ihernux.a55opti.engine.AccessMode
import com.ihernux.a55opti.engine.AnalysisReport
import com.ihernux.a55opti.engine.AppLocale
import com.ihernux.a55opti.engine.ArtFilter
import com.ihernux.a55opti.engine.CooldownEntry
import com.ihernux.a55opti.engine.CooldownReason
import com.ihernux.a55opti.engine.DecisionEngine
import com.ihernux.a55opti.engine.DecisionOutcome
import com.ihernux.a55opti.engine.DecisionRecord
import com.ihernux.a55opti.engine.DexoptParser
import com.ihernux.a55opti.engine.EmaUsageLearner
import com.ihernux.a55opti.engine.EngineThresholds
import com.ihernux.a55opti.engine.HardwareHealthParser
import com.ihernux.a55opti.engine.HardwareHealthSnapshot
import com.ihernux.a55opti.engine.MeasurementEvaluation
import com.ihernux.a55opti.engine.MeasurementEvaluator
import com.ihernux.a55opti.engine.MeasurementJsonParser
import com.ihernux.a55opti.engine.MeasurementVerdict
import com.ihernux.a55opti.engine.OptimizationEngine
import com.ihernux.a55opti.engine.OptimizationProgress
import com.ihernux.a55opti.engine.OptimizationSummary
import com.ihernux.a55opti.engine.PackageOptItemResult
import com.ihernux.a55opti.engine.PackageOptOutcome
import com.ihernux.a55opti.engine.ProtectionReason
import com.ihernux.a55opti.engine.ScanSnapshotMeta
import com.ihernux.a55opti.engine.SharedUidGroupSummary
import com.ihernux.a55opti.engine.SystemUiGfxParser
import com.ihernux.a55opti.engine.SystemUiGfxStats
import com.ihernux.a55opti.engine.UsageWindowSummary
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

data class StoredMeasurement(
    val id: Long,
    val packageName: String,
    val recordedAtMs: Long,
    val verdict: MeasurementVerdict,
    val a1MedianMs: Double?,
    val bMedianMs: Double?,
    val a2MedianMs: Double?,
    val deltaMs: Double?,
    val deltaPct: Double?,
    val actualFilterAfter: String?,
    val reasons: String,
    val spreads: List<Double?>
)

data class ScanPhase(val labelTr: String, val labelEn: String, val work: WorkProgress? = null) {
    fun label(isTr: Boolean): String = if (isTr) labelTr else labelEn
    companion object {
        val PACKAGES = ScanPhase("Paketler ve kullanım okunuyor…", "Reading packages and usage…")
        val SHIZUKU_ART = ScanPhase("ART ve donanım verileri bekleniyor…", "Waiting for ART and hardware data…")
        val ANALYZE_SAVE = ScanPhase("Sonuçlar değerlendiriliyor…", "Evaluating results…")
    }
}

class A55OptiRepository(private val context: Context) {
    private val dbHelper = A55OptiDatabase(context.applicationContext)
    private val updates = SystemUpdateStore(context.applicationContext)
    private val collector = NormalPackageCollector(context.applicationContext)
    val shizukuBridge = ShizukuReadOnlyBridge(context.applicationContext)
    val settings = UserSettings(context)
    private val thresholds get() = settings.thresholds()
    private val engine get() = DecisionEngine(thresholds)
    private val evaluator = MeasurementEvaluator(thresholds)

    fun hasUsageAccess(): Boolean = collector.hasUsageAccess()
    fun shizukuStatus(): ShizukuStatus = shizukuBridge.getStatus()
    suspend fun rebootDevice(): Boolean = shizukuBridge.rebootDevice()
    fun databaseSizeBytes(): Long = File(context.getDatabasePath(A55OptiDatabase.DB_NAME).path).let {
        if (it.exists()) it.length() else 0L
    }

    suspend fun runReadOnlyScan(onPhase: (ScanPhase) -> Unit = {}): AnalysisReport = withContext(Dispatchers.IO) {
        scannedBuilds = null
        val startedAtMs = System.currentTimeMillis()
        val clock = android.os.SystemClock.elapsedRealtime()
        val db = dbHelper.writableDatabase
        val shizukuReady = shizukuBridge.getStatus() == ShizukuStatus.Ready
        val exclusions = TestWindows.read(db, startedAtMs)
        val previous = if (shizukuReady) updates.load() else null
        val stamp = if (shizukuReady) updates.current() else null
        val lookback = if (stamp != null) previous?.window(stamp, startedAtMs)?.days ?: 14 else 14
        onPhase(ScanPhase.PACKAGES)
        val (inventoryResult, artResult) = coroutineScope {
            val normalDef = async {
                val start = android.os.SystemClock.elapsedRealtime()
                val data = collector.collect(startedAtMs, lookback, exclusions) { done, total ->
                    onPhase(ScanPhase("$done / $total paket okundu", "$done / $total packages read", WorkProgress(done, total)))
                }
                data to (android.os.SystemClock.elapsedRealtime() - start)
            }
            val shizukuDef = async {
                val start = android.os.SystemClock.elapsedRealtime()
                val data = if (shizukuReady) {
                    shizukuBridge.fetchReadOnlyDump()
                } else {
                    null
                }
                data to (android.os.SystemClock.elapsedRealtime() - start)
            }
            val inventory = normalDef.await()
            if (!shizukuDef.isCompleted) onPhase(ScanPhase.SHIZUKU_ART)
            inventory to shizukuDef.await()
        }
        val (normal, inventoryMs) = inventoryResult
        val (shizukuDump, artMs) = artResult
        val analysisStart = android.os.SystemClock.elapsedRealtime()
        onPhase(ScanPhase.ANALYZE_SAVE)

        val accessMode = if (shizukuDump != null) AccessMode.SHIZUKU_READ_ONLY else AccessMode.NORMAL_ONLY
        val artRecords = if (shizukuDump != null) DexoptParser.parse(shizukuDump.dexoptRaw) else emptyMap()
        if (shizukuReady && (shizukuDump == null || normal.packages.none {
                artRecords[it.packageName]?.entries?.isNotEmpty() == true
            })) {
            error(AppLocale.t("ART taraması eksik. Shizuku bağlantısını kontrol edip yeniden tara.",
                "Incomplete ART scan. Check Shizuku and scan again."))
        }
        val thermalStatus = shizukuDump?.let { ShizukuReadOnlyBridge.parseThermalStatus(it.thermalRaw) }
        val systemUiGfx = shizukuDump?.let { SystemUiGfxParser.parse(it.systemUiGfxRaw) }
        val localHw = collector.collectLocalHardwareHealth()
        val hardwareHealth = if (shizukuDump != null && shizukuDump.hardwareHealthRaw.isNotBlank()) {
            HardwareHealthParser.parse(
                rawDump = shizukuDump.hardwareHealthRaw,
                uptimeHours = localHw.uptimeHours,
                fallbackMemTotalKb = localHw.memTotalKb,
                fallbackMemAvailKb = localHw.memAvailableKb
            )
        } else {
            localHw
        }
        val thermalNote = when {
            shizukuDump == null -> AppLocale.t(
                "Shizuku kapalı; ART ve termal sorgu atlandı.",
                "Shizuku is off; ART and thermal checks skipped."
            )
            thermalStatus == null -> AppLocale.t("Termal durum okunamadı.", "Thermal status unavailable.")
            thermalStatus >= android.os.PowerManager.THERMAL_STATUS_SEVERE -> AppLocale.t(
                "Yüksek termal durum ($thermalStatus); derleme denemesi önerilmez.",
                "High thermal status ($thermalStatus); compile not recommended."
            )
            else -> AppLocale.t("Termal durum normal ($thermalStatus).", "Thermal status normal ($thermalStatus).")
        }


        val todayEpochDay = Instant.ofEpochMilli(startedAtMs).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val update = if (stamp != null && shizukuDump != null && normal.usageAccessGranted)
            com.ihernux.a55opti.engine.UpdateScan.compare(previous, stamp, startedAtMs, normal.packages, artRecords)
        else null
        val recovery = mutableMapOf<String, Int>()
        val usage = if (normal.usageAccessGranted) UsageLedger.merge(db, normal, todayEpochDay, lookback) else normal.usage
        val allLedger = usage.entries.groupBy { it.packageName }
        val policy = thresholds
        val usageSummaries = normal.packages.associate { pkg ->
            val entries = allLedger[pkg.packageName].orEmpty()
            if (update != null && pkg.packageName in update.affected &&
                update.hasRecentUse(entries, todayEpochDay)) recovery[pkg.packageName] = lookback
            pkg.packageName to EmaUsageLearner.summarizeWindow(
                packageName = pkg.packageName,
                ledgerEntries = entries.filter { it.epochDay > todayEpochDay - 14L },
                todayEpochDay = todayEpochDay,
                windowDays = 14,
                observedLaunchDays = usage.observedDays,
                lastTimeUsedMs = usage.lastUse[pkg.packageName] ?: 0L,
                backgroundWarning = false,
                alpha = policy.emaAlpha
            )
        }

        val cooldowns = loadCooldowns(db)
        val elapsedMs = (android.os.SystemClock.elapsedRealtime() - clock).coerceAtLeast(1L)
        val meta = ScanSnapshotMeta(
            timestampMs = startedAtMs,
            accessMode = accessMode,
            usageAccessGranted = normal.usageAccessGranted,
            scanDurationMs = elapsedMs,
            batteryLevelPct = normal.battery.levelPct,
            batteryTempC = normal.battery.tempC,
            thermalStatus = thermalStatus,
            thermalNote = thermalNote,
            systemUiGfx = systemUiGfx,
            hardwareHealth = hardwareHealth,
            autoBlockerRawState = shizukuDump?.autoBlockerState
        )

        val base = engine.analyze(
            meta = meta,
            packages = normal.packages,
            artRecords = artRecords,
            usageSummaries = usageSummaries,
            cooldowns = cooldowns,
            recovery = recovery
        )
        val fallback = usage.aggregateOnly.map { it.first }.toSet()
        val analyzed = base.copy(decisions = base.decisions.map { row ->
            val note = when {
                !normal.usageAccessGranted -> ""
                row.packageName in usage.incomplete -> AppLocale.t(
                    "Kısmi kayıt. Ayrıştırılamayan süre sayılmadı.", "Partial history. Ambiguous time excluded.")
                row.packageName in fallback -> AppLocale.t(
                    "Günlük toplam kullanıldı. Giriş sayısı eksik olabilir.", "Daily total used. Visit count may be incomplete.")
                row.foregroundMs14d == 0L -> AppLocale.t(
                    "Kayıtlı ön plan süresi yok.", "No recorded foreground time.")
                else -> AppLocale.t("Gözlenen oturumlar.", "Observed sessions.")
            }
            row.copy(rationale = (row.rationale + " " + note).trim())
        })
        val targets = OptimizationEngine.selectTargets(analyzed).map { it.packageName }
            .filter { it in recovery }.toSet()
        val report = if (update?.kind != null) analyzed.copy(updateReview =
            com.ihernux.a55opti.engine.UpdateReview(update.kind, update.affected.size, targets)) else analyzed

        val prior = if (report.meta.usageAccessGranted && shizukuReady) {
            db.rawQuery("SELECT id FROM snapshots WHERE access_mode=? AND usage_access_granted=1 ORDER BY id DESC LIMIT 1",
                arrayOf(AccessMode.SHIZUKU_READ_ONLY.name)).use { cursor ->
                if (cursor.moveToFirst()) loadDecisions(db, cursor.getLong(0)) else emptyList()
            }
        } else emptyList()
        val changes = com.ihernux.a55opti.engine.compareScans(prior, report.decisions)
        val saveStart = android.os.SystemClock.elapsedRealtime()
        persistSnapshot(db, report, usageSummaries)
        pruneOldSnapshots(db)
        if (update != null) updates.save(update.next.copy(
            pending = update.next.pending.filterKeys { it in targets },
            kind = update.kind?.takeIf { targets.isNotEmpty() }
        ))
        val done = android.os.SystemClock.elapsedRealtime()
        val duration = (done - clock).coerceAtLeast(1L)
        db.execSQL("UPDATE snapshots SET scan_duration_ms=? WHERE id=(SELECT MAX(id) FROM snapshots) AND timestamp_ms=?",
            arrayOf(duration, startedAtMs))
        val timing = com.ihernux.a55opti.engine.ScanTiming(inventoryMs, artMs, saveStart - analysisStart, done - saveStart)
        scannedBuilds = startedAtMs to normal.packages.associateBy { it.packageName }
        android.util.Log.i("A55OptiScan", "packages=${report.totalPackages} missing=${report.missingArtTotal} verify=${report.verifyTotal} candidates=${report.candidateCount} mode=$accessMode")
        report.copy(meta = report.meta.copy(scanDurationMs = duration), changes = changes, timing = timing)
    }

    suspend fun loadLatestReport(): AnalysisReport? = withContext(Dispatchers.IO) {
        val db = dbHelper.readableDatabase
        val metaCursor = db.rawQuery(
            """
            SELECT id, timestamp_ms, access_mode, usage_access_granted, scan_duration_ms,
                   battery_level_pct, battery_temp_c, thermal_status, thermal_note,
                   total_packages, shared_uid_group_count, shared_uid_package_count,
                   verify_total, verify_system, verify_third_party, candidate_count,
                   sysui_gfx_summary, hw_health_summary
            FROM snapshots ORDER BY id DESC LIMIT 1
            """.trimIndent(),
            null
        )
        metaCursor.use { c ->
            if (!c.moveToFirst()) return@withContext null
            val snapshotId = c.getLong(0)
            val meta = ScanSnapshotMeta(
                timestampMs = c.getLong(1),
                accessMode = AccessMode.valueOf(c.getString(2)),
                usageAccessGranted = c.getInt(3) == 1,
                scanDurationMs = c.getLong(4),
                batteryLevelPct = if (c.isNull(5)) null else c.getInt(5),
                batteryTempC = if (c.isNull(6)) null else c.getDouble(6),
                thermalStatus = if (c.isNull(7)) null else c.getInt(7),
                thermalNote = c.getString(8),
                systemUiGfx = if (c.isNull(16)) null else SystemUiGfxStats.decode(c.getString(16)),
                hardwareHealth = if (c.isNull(17)) null else HardwareHealthSnapshot.decode(c.getString(17))
            )
            val decisions = loadDecisions(db, snapshotId)
            val systemCount = decisions.count { ProtectionReason.SYSTEM_PACKAGE in it.protectionReasons }
            val thirdPartyCount = decisions.size - systemCount
            val sharedGroups = decisions
                .filter { it.sharedUidCount > 1 }
                .groupBy { it.uid }
                .entries
                .sortedWith(compareByDescending<Map.Entry<Int, List<DecisionRecord>>> { it.value.size }.thenBy { it.key })
                .map { (uid, items) ->
                    SharedUidGroupSummary(
                        uid = uid,
                        packages = items.map { it.packageName }.sorted(),
                        verifyCount = items.count { it.artStatus == ArtFilter.VERIFY },
                        speedProfileCount = items.count { it.artStatus == ArtFilter.SPEED_PROFILE },
                        missingOrUnknownCount = items.count {
                            it.artStatus == ArtFilter.MISSING || it.artStatus == ArtFilter.UNKNOWN
                        }
                    )
                }

            val candidateCount = c.getInt(15)
            AnalysisReport(
                meta = meta,
                totalPackages = c.getInt(9),
                thirdPartyPackages = thirdPartyCount,
                systemPackages = systemCount,
                sharedUidGroupCount = c.getInt(10),
                sharedUidPackageCount = c.getInt(11),
                verifyTotal = c.getInt(12),
                verifySystem = c.getInt(13),
                verifyThirdParty = c.getInt(14),
                speedProfileTotal = decisions.count { it.artStatus == ArtFilter.SPEED_PROFILE },
                speedTotal = decisions.count { it.artStatus == ArtFilter.SPEED },
                missingArtTotal = decisions.count { it.artStatus == ArtFilter.MISSING },
                candidateCount = candidateCount,
                isHealthyNoOp = (meta.accessMode == AccessMode.SHIZUKU_READ_ONLY && meta.usageAccessGranted && candidateCount == 0 &&
                    decisions.none { it.outcome == DecisionOutcome.DO_NOTHING_UNCERTAIN }),
                sharedUidGroups = sharedGroups,
                decisions = decisions
            )
        }
    }

    suspend fun importMeasurementJson(jsonText: String): MeasurementEvaluation = withContext(Dispatchers.IO) {
        val input = MeasurementJsonParser.parse(jsonText)
        val evaluation = evaluator.evaluate(input)
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("package_name", input.packageName)
                put("recorded_at_ms", input.recordedAtMs)
                put("verdict", evaluation.verdict.name)
                put("a1_median_ms", evaluation.a1Stats.medianMs)
                put("a1_iqr_ms", evaluation.a1Stats.iqrMs)
                put("b_median_ms", evaluation.bStats.medianMs)
                put("b_iqr_ms", evaluation.bStats.iqrMs)
                put("a2_median_ms", evaluation.a2Stats.medianMs)
                put("a2_iqr_ms", evaluation.a2Stats.iqrMs)
                put("delta_ms", evaluation.deltaMs)
                put("delta_pct", evaluation.deltaPct)
                put("actual_filter_after", input.treatmentB.actualFilterAfter?.raw)
                put("screen_timeout_ok", if (evaluation.verdict != MeasurementVerdict.INVALID_SCREEN_TIMEOUT_NOT_RESTORED) 1 else 0)
                put("reasons", evaluation.reasons.joinToString("\n"))
                put("raw_json", jsonText)
            }
            db.insertOrThrow("measurement_runs", null, cv)

            if (evaluation.shouldTriggerCooldown && evaluation.cooldownReason != null &&
                input.treatmentB.targetFilter == ArtFilter.SPEED_PROFILE && input.versionCode > 0 &&
                (evaluation.cooldownReason == CooldownReason.NO_GAIN ||
                    loadCooldowns(db)[input.packageName]?.reason != CooldownReason.NO_GAIN)) {
                scannedBuilds = null
                val cd = ContentValues().apply {
                    put("package_name", input.packageName)
                    put("reason", evaluation.cooldownReason.name)
                    put("recorded_at_ms", input.recordedAtMs)
                    put("version_code", input.versionCode)
                    put("last_update_time_ms", input.lastUpdateTimeMs)
                    put("expires_at_ms", if (evaluation.cooldownReason == CooldownReason.NO_GAIN)
                        Long.MAX_VALUE else input.recordedAtMs + thresholds.cooldownDurationMs)
                    put("note", evaluation.reasons.firstOrNull().orEmpty())
                }
                db.insertWithOnConflict("cooldowns", null, cd, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        evaluation
    }

    suspend fun loadMeasurements(): List<StoredMeasurement> = withContext(Dispatchers.IO) {
        val db = dbHelper.readableDatabase
        val result = mutableListOf<StoredMeasurement>()
        db.rawQuery(
            """
            SELECT id, package_name, recorded_at_ms, verdict, a1_median_ms, b_median_ms,
                   a2_median_ms, delta_ms, delta_pct, actual_filter_after, reasons, a1_iqr_ms, b_iqr_ms, a2_iqr_ms
            FROM measurement_runs ORDER BY id DESC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                result += StoredMeasurement(
                    id = c.getLong(0),
                    packageName = c.getString(1),
                    recordedAtMs = c.getLong(2),
                    verdict = MeasurementVerdict.valueOf(c.getString(3)),
                    a1MedianMs = if (c.isNull(4)) null else c.getDouble(4),
                    bMedianMs = if (c.isNull(5)) null else c.getDouble(5),
                    a2MedianMs = if (c.isNull(6)) null else c.getDouble(6),
                    deltaMs = if (c.isNull(7)) null else c.getDouble(7),
                    deltaPct = if (c.isNull(8)) null else c.getDouble(8),
                    actualFilterAfter = if (c.isNull(9)) null else c.getString(9),
                    reasons = c.getString(10),
                    spreads = (11..13).map { if (c.isNull(it)) null else c.getDouble(it) }
                )
            }
        }
        result
    }

    @Volatile private var scannedBuilds: Pair<Long, Map<String, com.ihernux.a55opti.engine.RawPackageInfo>>? = null

    fun isLive(report: AnalysisReport?): Boolean =
        report != null && scannedBuilds?.first == report.meta.timestampMs

    private suspend fun compileGuard(pkg: com.ihernux.a55opti.engine.RawPackageInfo? = null): com.ihernux.a55opti.collector.ICompileGuard {
        val power = context.getSystemService(android.os.PowerManager::class.java)
        val job = kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]
        val chargingOnly = settings.chargingOnly
        val guard = object : com.ihernux.a55opti.collector.ICompileGuard.Stub() {
            override fun ready() = safe() && collector.hasUsageAccess() && (pkg == null || collector.unchangedAndSafe(pkg))
            override fun safe(): Boolean {
                val battery = collector.readBatterySnapshot()
                return job?.isActive == true && (!chargingOnly || battery.charging) &&
                    OptimizationEngine.isThermalSafe(power.currentThermalStatus, battery.tempC)
            }
        }
        check(!chargingOnly || collector.readBatterySnapshot().charging) { "Derlemek için şarja bağla veya Ayarlar’dan şarj şartını kapat." }
        return guard
    }

    suspend fun measure(report: AnalysisReport, name: String) = withContext(Dispatchers.IO) {
        val selected = OptimizationEngine.selectTargets(report).single { it.packageName == name }
        val observation = isInstallProfile(selected.artStatus, selected.artReason)
        check(observation || OptimizationEngine.measurementTargets(report).contains(selected))
        val pkg = checkNotNull(scannedBuilds?.takeIf { it.first == report.meta.timestampMs }?.second?.get(name)) {
            "Önce yeniden tara."
        }
        check(pkg.hasLaunchIntent && collector.unchangedAndSafe(pkg)) { "Paket başlatılamıyor veya korumalı." }
        val guard = compileGuard(pkg)
        check(collector.hasUsageAccess()) { "Kullanım erişimi gerekli." }
        scannedBuilds = null
        val db = dbHelper.writableDatabase
        val started = System.currentTimeMillis()
        val window = TestWindows.begin(db, name, started)
        val raw = try {
            checkNotNull(shizukuBridge.withService { svc ->
                if (observation) svc.observeInstallProfile(name, guard) else svc.measureAba(name, guard)
            }) {
                "Shizuku bağlantısı kesildi."
            }
        } finally {
            TestWindows.end(db, window, System.currentTimeMillis())
        }
        check(!raw.startsWith("ERR:")) { raw.removePrefix("ERR:") }
        val json = org.json.JSONObject(raw).put("startedAtMs", started).put("versionCode", pkg.versionCode)
            .put("batteryStartC", report.meta.batteryTempC).put("thermalStart", report.meta.thermalStatus)
            .put("batteryEndC", collector.readBatteryTemperatureC())
            .put("lastUpdateTimeMs", pkg.lastUpdateTimeMs).put("recordedAtMs", System.currentTimeMillis())
        importMeasurementJson(json.toString())
    }

    suspend fun dismissUpdate(report: AnalysisReport) = withContext(Dispatchers.IO) {
        check(isLive(report))
        updates.dismiss(report.meta.timestampMs)
        scannedBuilds = null
    }

    suspend fun runControlledOptimization(
        report: AnalysisReport,
        updateConfirmed: Boolean = false,
        onProgress: (OptimizationProgress) -> Unit
    ): OptimizationSummary = withContext(Dispatchers.IO) {
        val startedAll = System.currentTimeMillis()
        val targets = OptimizationEngine.selectTargets(report)
        if (!report.updateReview?.targets.isNullOrEmpty()) {
            val history = updates.load()
            check(updateConfirmed && history != null && history.time == report.meta.timestampMs &&
                history.pending.keys == report.updateReview?.targets &&
                System.currentTimeMillis() in history.time until history.until &&
                updates.current().changeFrom(history.stamp) == null) {
                AppLocale.t("Bakım için yeniden tara ve onayla.", "Rescan and confirm maintenance.")
            }
        }
        val guard = compileGuard()
        val versionByPkg = checkNotNull(scannedBuilds?.takeIf { it.first == report.meta.timestampMs }?.second) {
            "Önce yeniden tara."
        }
        scannedBuilds = null
        val uidCounts = versionByPkg.values.groupingBy { it.uid }.eachCount()
        val classifier = com.ihernux.a55opti.engine.ProtectionClassifier()
        val completed = mutableListOf<PackageOptItemResult>()
        var stoppedByThermal = false

        val connected = shizukuBridge.withService { svc ->
            for ((idx, target) in targets.withIndex()) {
                val thermal = ShizukuReadOnlyBridge.parseThermalStatus(svc.dumpThermalStatus().orEmpty())
                val tempC = collector.readBatteryTemperatureC()

                onProgress(
                    OptimizationProgress(
                        currentIndex = idx + 1,
                        totalCount = targets.size,
                        currentPackage = target.packageName,
                        currentLabel = target.label,
                        batteryTempC = tempC,
                        thermalStatus = thermal,
                        completed = completed.toList()
                    )
                )

                if (!OptimizationEngine.isThermalSafe(thermal, tempC)) {
                    stoppedByThermal = true
                    completed += PackageOptItemResult(
                        packageName = target.packageName,
                        label = target.label,
                        beforeStatus = target.artStatus,
                        afterStatus = target.artStatus,
                        outcome = PackageOptOutcome.SKIPPED_THERMAL,
                        durationMs = 0L,
                        detail = AppLocale.t(
                            "Sıcaklık yüksek veya ölçüm eksik (termal=${thermal ?: "-"}, pil=${tempC ?: "-"} C).",
                            "High temperature or missing reading (thermal=${thermal ?: "-"}, battery=${tempC ?: "-"} C)."
                        )
                    )
                    break
                }

                val pkg = versionByPkg[target.packageName]
                val prior = DexoptParser.parse(svc.dumpSinglePackageDexopt(target.packageName).orEmpty())[target.packageName]
                val before = prior?.basePrimaryStatus
                val refresh = isInstallProfile(target.artStatus, target.artReason)
                if (!collector.hasUsageAccess() || pkg == null || pkg.uid != target.uid || pkg.lastUpdateTimeMs > report.meta.timestampMs ||
                    classifier.classify(pkg, uidCounts.getValue(pkg.uid)).isNotEmpty() || before != target.artStatus || prior?.basePrimaryReason != target.artReason || !collector.unchangedAndSafe(pkg) ||
                    (!refresh && before != ArtFilter.VERIFY)) {
                    completed += PackageOptItemResult(target.packageName, target.label, target.artStatus,
                        before ?: ArtFilter.MISSING, PackageOptOutcome.FAILED, 0L,
                        AppLocale.t("Durum değişti veya okunamadı. Yeniden tara.", "State changed or unavailable. Rescan."))
                    continue
                }
                val t0 = System.currentTimeMillis()
                val compileOut = svc.compilePackageSpeedProfile(target.packageName, refresh, guard).orEmpty()
                check(compileOut != "ERR:SAFETY") { "Şarj veya ısı kontrolü kesildi. Derleme durduruldu." }
                val afterRaw = svc.dumpSinglePackageDexopt(target.packageName).orEmpty()
                val after = DexoptParser.parse(afterRaw)[target.packageName]
                val afterStatus = after?.basePrimaryStatus
                    ?: ArtFilter.MISSING
                val dur = (System.currentTimeMillis() - t0).coerceAtLeast(1L)

                val item = when {
                    !OptimizationEngine.canVerifyResult(compileOut, afterStatus) -> PackageOptItemResult(
                        packageName = target.packageName,
                        label = target.label,
                        beforeStatus = target.artStatus,
                        afterStatus = afterStatus,
                        outcome = PackageOptOutcome.FAILED,
                        durationMs = dur,
                        detail = compileOut.take(120) + " (ART: ${afterStatus.raw})"
                    )
                    afterStatus == ArtFilter.SPEED_PROFILE && (!refresh || after?.basePrimaryReason == "cmdline") -> PackageOptItemResult(
                        packageName = target.packageName,
                        label = target.label,
                        beforeStatus = target.artStatus,
                        afterStatus = afterStatus,
                        outcome = PackageOptOutcome.COMPILED_VERIFIED,
                        durationMs = dur,
                        detail = "${target.artStatus.raw} (${target.artReason}) → ${afterStatus.raw} (${after?.basePrimaryReason})"
                    )
                    else -> {
                        val pkgMeta = versionByPkg[target.packageName]
                        recordCooldown(
                            packageName = target.packageName,
                            reason = CooldownReason.NO_TRANSITION,
                            versionCode = pkgMeta?.versionCode ?: 0L,
                            lastUpdateTimeMs = pkgMeta?.lastUpdateTimeMs ?: 0L,
                            note = AppLocale.t(
                                "Derleme sonrası durum ${afterStatus.raw} kaldı.",
                                "Post-compile state stayed ${afterStatus.raw}."
                            )
                        )
                        PackageOptItemResult(
                            packageName = target.packageName,
                            label = target.label,
                            beforeStatus = target.artStatus,
                            afterStatus = afterStatus,
                            outcome = PackageOptOutcome.NO_TRANSITION,
                            durationMs = dur,
                            detail = AppLocale.t(
                                "Komut döndü ama durum ${afterStatus.raw} kaldı (soğumaya alındı).",
                                "Command finished but state remained ${afterStatus.raw} (cooldown set)."
                            )
                        )
                    }
                }
                completed += item
                if (compileOut.startsWith("ERR:TIMEOUT")) break
                onProgress(
                    OptimizationProgress(
                        currentIndex = idx + 1,
                        totalCount = targets.size,
                        currentPackage = target.packageName,
                        currentLabel = target.label,
                        batteryTempC = tempC,
                        thermalStatus = thermal,
                        completed = completed.toList()
                    )
                )
            }

            true
        }
        check(connected == true) {
            AppLocale.t("Shizuku işlemi kesildi. Yeniden tara.", "Shizuku operation interrupted. Rescan.")
        }

        if (!report.updateReview?.targets.isNullOrEmpty() && completed.size == targets.size &&
            completed.all { it.outcome == PackageOptOutcome.COMPILED_VERIFIED || it.outcome == PackageOptOutcome.NO_TRANSITION }) {
            updates.dismiss(report.meta.timestampMs)
        }
        OptimizationSummary(
            totalTargets = targets.size,
            verifiedCompiled = completed.count { it.outcome == PackageOptOutcome.COMPILED_VERIFIED },
            noTransitionCount = completed.count { it.outcome == PackageOptOutcome.NO_TRANSITION },
            stoppedByThermal = stoppedByThermal,
            totalDurationMs = (System.currentTimeMillis() - startedAll).coerceAtLeast(1L),
            items = completed
        )
    }

    private fun recordCooldown(
        packageName: String,
        reason: CooldownReason,
        versionCode: Long,
        lastUpdateTimeMs: Long,
        note: String
    ) {
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put("package_name", packageName)
            put("reason", reason.name)
            put("recorded_at_ms", now)
            put("version_code", versionCode)
            put("last_update_time_ms", lastUpdateTimeMs)
            put("expires_at_ms", now + thresholds.cooldownDurationMs)
            put("note", note)
        }
        dbHelper.writableDatabase.insertWithOnConflict("cooldowns", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun loadCooldowns(db: SQLiteDatabase): Map<String, CooldownEntry> {
        val map = mutableMapOf<String, CooldownEntry>()
        db.rawQuery(
            "SELECT package_name, reason, recorded_at_ms, version_code, last_update_time_ms, expires_at_ms, note FROM cooldowns",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val pkg = c.getString(0)
                map[pkg] = CooldownEntry(
                    packageName = pkg,
                    reason = CooldownReason.valueOf(c.getString(1)),
                    recordedAtMs = c.getLong(2),
                    versionCode = c.getLong(3),
                    lastUpdateTimeMs = c.getLong(4),
                    expiresAtMs = c.getLong(5),
                    note = c.getString(6)
                )
            }
        }
        return map
    }

    private fun persistSnapshot(
        db: SQLiteDatabase,
        report: AnalysisReport,
        usageSummaries: Map<String, UsageWindowSummary>
    ) {
        db.beginTransaction()
        try {
            val snapCv = ContentValues().apply {
                put("timestamp_ms", report.meta.timestampMs)
                put("access_mode", report.meta.accessMode.name)
                put("usage_access_granted", if (report.meta.usageAccessGranted) 1 else 0)
                put("scan_duration_ms", report.meta.scanDurationMs)
                put("battery_level_pct", report.meta.batteryLevelPct)
                put("battery_temp_c", report.meta.batteryTempC)
                put("thermal_status", report.meta.thermalStatus)
                put("thermal_note", report.meta.thermalNote)
                put("total_packages", report.totalPackages)
                put("shared_uid_group_count", report.sharedUidGroupCount)
                put("shared_uid_package_count", report.sharedUidPackageCount)
                put("verify_total", report.verifyTotal)
                put("verify_system", report.verifySystem)
                put("verify_third_party", report.verifyThirdParty)
                put("candidate_count", report.candidateCount)
                val gfx = report.meta.systemUiGfx?.encode()
                if (gfx != null) put("sysui_gfx_summary", gfx) else putNull("sysui_gfx_summary")
                val hw = report.meta.hardwareHealth?.encode()
                if (hw != null) put("hw_health_summary", hw) else putNull("hw_health_summary")
            }
            val snapId = db.insertOrThrow("snapshots", null, snapCv)

            val pkgStmt = db.compileStatement(
                """
                INSERT INTO package_states(
                    snapshot_id, package_name, label, uid, shared_uid_count,
                    is_system, is_disabled, is_vm_safe_mode, art_status, art_reason, has_verify_split
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()
            )
            val usageStmt = db.compileStatement(
                """
                INSERT INTO usage_summaries(
                    snapshot_id, package_name, foreground_ms_14d, launch_count_observed,
                    observed_fg_days, observed_launch_days, last_time_used_ms, ema_daily_fg_ms, background_warning
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()
            )
            val decStmt = db.compileStatement(
                """
                INSERT INTO decisions(
                    snapshot_id, package_name, outcome, score, uncertainty, protection_reasons, rationale
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()
            )

            for (d in report.decisions) {
                pkgStmt.clearBindings()
                pkgStmt.bindLong(1, snapId)
                pkgStmt.bindString(2, d.packageName)
                pkgStmt.bindString(3, d.label)
                pkgStmt.bindLong(4, d.uid.toLong())
                pkgStmt.bindLong(5, d.sharedUidCount.toLong())
                pkgStmt.bindLong(6, if (ProtectionReason.SYSTEM_PACKAGE in d.protectionReasons) 1L else 0L)
                pkgStmt.bindLong(7, if (ProtectionReason.DISABLED in d.protectionReasons) 1L else 0L)
                pkgStmt.bindLong(8, if (ProtectionReason.VM_SAFE_MODE in d.protectionReasons) 1L else 0L)
                pkgStmt.bindString(9, d.artStatus.raw)
                pkgStmt.bindString(10, d.artReason)
                pkgStmt.bindLong(11, if (d.hasVerifySplit) 1L else 0L)
                pkgStmt.executeInsert()

                val u = usageSummaries[d.packageName]
                usageStmt.clearBindings()
                usageStmt.bindLong(1, snapId)
                usageStmt.bindString(2, d.packageName)
                usageStmt.bindLong(3, u?.foregroundMs14d ?: 0L)
                if (u?.launchCountObserved == null) usageStmt.bindNull(4)
                else usageStmt.bindLong(4, u.launchCountObserved.toLong())
                usageStmt.bindLong(5, (u?.observedForegroundDays ?: 0).toLong())
                usageStmt.bindLong(6, (u?.observedLaunchDays ?: 0).toLong())
                usageStmt.bindLong(7, u?.lastTimeUsedMs ?: 0L)
                usageStmt.bindDouble(8, u?.emaDailyForegroundMs ?: 0.0)
                usageStmt.bindLong(9, if (u?.backgroundWarning == true) 1L else 0L)
                usageStmt.executeInsert()

                decStmt.clearBindings()
                decStmt.bindLong(1, snapId)
                decStmt.bindString(2, d.packageName)
                decStmt.bindString(3, d.outcome.name)
                decStmt.bindDouble(4, d.score)
                decStmt.bindDouble(5, d.uncertainty)
                decStmt.bindString(6, d.protectionReasons.joinToString(",") { it.name })
                decStmt.bindString(7, d.rationale)
                decStmt.executeInsert()
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun loadDecisions(db: SQLiteDatabase, snapshotId: Long): List<DecisionRecord> {
        val list = mutableListOf<DecisionRecord>()
        db.rawQuery(
            """
            SELECT p.package_name, p.label, p.uid, p.shared_uid_count, p.art_status, p.art_reason,
                   p.has_verify_split, d.outcome, d.score, d.uncertainty, d.protection_reasons, d.rationale,
                   u.foreground_ms_14d, u.launch_count_observed, u.observed_launch_days, u.ema_daily_fg_ms,
                   u.background_warning
            FROM decisions d
            JOIN package_states p ON p.snapshot_id = d.snapshot_id AND p.package_name = d.package_name
            LEFT JOIN usage_summaries u ON u.snapshot_id = d.snapshot_id AND u.package_name = d.package_name
            WHERE d.snapshot_id = ?
            """.trimIndent(),
            arrayOf(snapshotId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val reasonsRaw = c.getString(10).orEmpty()
                val protections = if (reasonsRaw.isBlank()) emptyList()
                else reasonsRaw.split(',').mapNotNull { runCatching { ProtectionReason.valueOf(it) }.getOrNull() }
                list += DecisionRecord(
                    packageName = c.getString(0),
                    label = c.getString(1),
                    uid = c.getInt(2),
                    sharedUidCount = c.getInt(3),
                    outcome = DecisionOutcome.valueOf(c.getString(7)),
                    score = c.getDouble(8),
                    uncertainty = c.getDouble(9),
                    protectionReasons = protections,
                    rationale = c.getString(11),
                    artStatus = ArtFilter.parse(c.getString(4)),
                    artReason = c.getString(5),
                    hasVerifySplit = c.getInt(6) == 1,
                    foregroundMs14d = if (c.isNull(12)) 0L else c.getLong(12),
                    launchCountObserved = if (c.isNull(13)) null else c.getInt(13),
                    observedLaunchDays = if (c.isNull(14)) 0 else c.getInt(14),
                    emaDailyForegroundMs = if (c.isNull(15)) 0.0 else c.getDouble(15),
                    backgroundWarning = !c.isNull(16) && c.getInt(16) == 1
                )
            }
        }
        return list
    }

    private fun pruneOldSnapshots(db: SQLiteDatabase) {
        db.execSQL(
            """
            DELETE FROM snapshots
            WHERE id NOT IN (
                SELECT id FROM snapshots ORDER BY id DESC LIMIT ${A55OptiDatabase.MAX_SNAPSHOTS}
            )
            """.trimIndent()
        )
    }
}
