package com.ihernux.a55opti.engine

import kotlin.math.min

class DecisionEngine(
    private val thresholds: EngineThresholds = EngineThresholds(),
    private val classifier: ProtectionClassifier = ProtectionClassifier()
) {
    fun analyze(
        meta: ScanSnapshotMeta,
        packages: List<RawPackageInfo>,
        artRecords: Map<String, PackageArtRecord>,
        usageSummaries: Map<String, UsageWindowSummary>,
        cooldowns: Map<String, CooldownEntry>
    ): AnalysisReport {
        val uidCounts = packages.groupingBy { it.uid }.eachCount()
        val nowMs = meta.timestampMs
        val shizukuAvailable = meta.accessMode == AccessMode.SHIZUKU_READ_ONLY

        val decisions = packages.sortedBy { it.packageName }.map { pkg ->
            val sharedCount = uidCounts[pkg.uid] ?: 1
            val art = artRecords[pkg.packageName]
            val artStatus = if (shizukuAvailable) art?.basePrimaryStatus ?: ArtFilter.MISSING else ArtFilter.MISSING
            val artReason = if (shizukuAvailable) art?.basePrimaryReason.orEmpty() else ""
            val hasVerifySplit = shizukuAvailable && (art?.hasVerifySplit == true)
            val usage = usageSummaries[pkg.packageName]
            val fgMs = usage?.foregroundMs14d ?: 0L
            val launches = usage?.launchCountObserved
            val launchDays = usage?.observedLaunchDays ?: 0
            val emaMs = usage?.emaDailyForegroundMs ?: 0.0
            val bgWarning = usage?.backgroundWarning ?: false

            val protections = classifier.classify(pkg, sharedCount)
            val uncertainty = computeUncertainty(
                usageAccessGranted = meta.usageAccessGranted,
                shizukuAvailable = shizukuAvailable,
                artStatus = artStatus,
                observedLaunchDays = launchDays,
                hasUsageSummary = usage != null
            )

            val (outcome, score, rationale) = decideOne(
                pkg = pkg,
                protections = protections,
                shizukuAvailable = shizukuAvailable,
                usageAccessGranted = meta.usageAccessGranted,
                artStatus = artStatus,
                artReason = artReason,
                usage = usage,
                cooldown = cooldowns[pkg.packageName],
                uncertainty = uncertainty,
                nowMs = nowMs
            )

            DecisionRecord(
                packageName = pkg.packageName,
                label = pkg.label.ifBlank { pkg.packageName },
                uid = pkg.uid,
                sharedUidCount = sharedCount,
                outcome = outcome,
                score = score,
                uncertainty = uncertainty,
                protectionReasons = protections,
                rationale = rationale,
                artStatus = artStatus,
                artReason = artReason,
                hasVerifySplit = hasVerifySplit,
                foregroundMs14d = fgMs,
                launchCountObserved = launches,
                observedLaunchDays = launchDays,
                emaDailyForegroundMs = emaMs,
                backgroundWarning = bgWarning
            )
        }

        val sharedUidGroups = packages
            .groupBy { it.uid }
            .filter { it.value.size > 1 }
            .entries
            .sortedWith(compareByDescending<Map.Entry<Int, List<RawPackageInfo>>> { it.value.size }.thenBy { it.key })
            .map { (uid, groupPkgs) ->
                val statuses = groupPkgs.map { p ->
                    if (shizukuAvailable) artRecords[p.packageName]?.basePrimaryStatus ?: ArtFilter.MISSING
                    else ArtFilter.MISSING
                }
                SharedUidGroupSummary(
                    uid = uid,
                    packages = groupPkgs.map { it.packageName }.sorted(),
                    verifyCount = statuses.count { it == ArtFilter.VERIFY },
                    speedProfileCount = statuses.count { it == ArtFilter.SPEED_PROFILE },
                    missingOrUnknownCount = statuses.count { it == ArtFilter.MISSING || it == ArtFilter.UNKNOWN }
                )
            }

        val pkgByName = packages.associateBy { it.packageName }
        val systemCount = packages.count { it.isSystem || it.isUpdatedSystem }
        val thirdPartyCount = packages.size - systemCount
        val verifySystem = decisions.count { d ->
            val p = pkgByName[d.packageName]
            d.artStatus == ArtFilter.VERIFY && (p?.isSystem == true || p?.isUpdatedSystem == true)
        }
        val verifyThirdParty = decisions.count { d ->
            val p = pkgByName[d.packageName]
            d.artStatus == ArtFilter.VERIFY && !(p?.isSystem == true || p?.isUpdatedSystem == true)
        }
        val candidateCount = decisions.count { it.outcome == DecisionOutcome.CANDIDATE }

        return AnalysisReport(
            meta = meta,
            totalPackages = packages.size,
            thirdPartyPackages = thirdPartyCount,
            systemPackages = systemCount,
            sharedUidGroupCount = sharedUidGroups.size,
            sharedUidPackageCount = sharedUidGroups.sumOf { it.packages.size },
            verifyTotal = verifySystem + verifyThirdParty,
            verifySystem = verifySystem,
            verifyThirdParty = verifyThirdParty,
            speedProfileTotal = decisions.count { it.artStatus == ArtFilter.SPEED_PROFILE },
            speedTotal = decisions.count { it.artStatus == ArtFilter.SPEED },
            missingArtTotal = decisions.count { it.artStatus == ArtFilter.MISSING },
            candidateCount = candidateCount,
            isHealthyNoOp = shizukuAvailable && meta.usageAccessGranted && candidateCount == 0,
            sharedUidGroups = sharedUidGroups,
            decisions = decisions.sortedWith(
                compareBy<DecisionRecord> { outcomeSortRank(it.outcome) }
                    .thenByDescending { it.score }
                    .thenBy { it.packageName }
            )
        )
    }

    private fun decideOne(
        pkg: RawPackageInfo,
        protections: List<ProtectionReason>,
        shizukuAvailable: Boolean,
        usageAccessGranted: Boolean,
        artStatus: ArtFilter,
        artReason: String,
        usage: UsageWindowSummary?,
        cooldown: CooldownEntry?,
        uncertainty: Double,
        nowMs: Long
    ): Triple<DecisionOutcome, Double, String> {
        if (protections.isNotEmpty()) {
            val text = protections.joinToString(", ") { it.label() }
            return Triple(
                DecisionOutcome.DO_NOTHING_PROTECTED,
                0.0,
                AppLocale.t(
                    "Sert koruma nedeniyle dokunulmuyor: $text.",
                    "Skipped due to hard protection: $text."
                )
            )
        }

        if (!usageAccessGranted || !shizukuAvailable) {
            val missing = buildList {
                if (!usageAccessGranted) add(AppLocale.t("kullanım erişimi", "usage access"))
                if (!shizukuAvailable) add(AppLocale.t("Shizuku ART durumu", "Shizuku ART state"))
            }.joinToString(AppLocale.t(" ve ", " and "))
            return Triple(
                DecisionOutcome.DO_NOTHING_UNCERTAIN,
                0.0,
                AppLocale.t(
                    "Eksik veri ($missing) nedeniyle işlem önerilmiyor.",
                    "No action recommended due to missing data ($missing)."
                )
            )
        }

        if (artStatus == ArtFilter.MISSING || artStatus == ArtFilter.UNKNOWN) {
            return Triple(
                DecisionOutcome.DO_NOTHING_UNCERTAIN,
                0.0,
                AppLocale.t(
                    "Birincil ART derleme durumu okunamadı (${artStatus.raw}).",
                    "Primary ART compile state could not be read (${artStatus.raw})."
                )
            )
        }

        if (artStatus != ArtFilter.VERIFY) {
            val reasonPart = if (artReason.isNotBlank()) " ($artReason)" else ""
            return Triple(
                DecisionOutcome.DO_NOTHING_ALREADY_OPTIMIZED,
                0.0,
                AppLocale.t(
                    "Zaten ${artStatus.raw}$reasonPart durumunda; ek derleme gereksiz.",
                    "Already ${artStatus.raw}$reasonPart; extra compile unnecessary."
                )
            )
        }

        val lastChangedMs = maxOf(pkg.lastUpdateTimeMs, pkg.firstInstallTimeMs)
        if (thresholds.postUpdateCooldownMs > 0L && lastChangedMs > 0L &&
            (nowMs - lastChangedMs) < thresholds.postUpdateCooldownMs
        ) {
            val remainingHours = ((thresholds.postUpdateCooldownMs - (nowMs - lastChangedMs)) / 3_600_000L) + 1L
            return Triple(
                DecisionOutcome.DO_NOTHING_RECENT_UPDATE,
                0.0,
                AppLocale.t(
                    "Yeni kurulum/güncelleme sonrası 48 saat bekleme aktif (~$remainingHours sa kaldı).",
                    "48h post-install/update grace period active (~${remainingHours}h left)."
                )
            )
        }

        if (cooldown != null && isCooldownActive(cooldown, pkg, nowMs)) {
            return Triple(
                DecisionOutcome.DO_NOTHING_COOLDOWN,
                0.0,
                AppLocale.t(
                    "Soğumada (${cooldown.reason.label()}); sürüm güncellenmedikçe tekrar önerilmez.",
                    "In cooldown (${cooldown.reason.label()}); skipped until updated."
                )
            )
        }

        val isRecentlyUpdatedLauncher = pkg.hasLaunchIntent &&
            lastChangedMs > 0L &&
            thresholds.recentUpdateEligibleWindowMs > 0L &&
            (nowMs - lastChangedMs) <= thresholds.recentUpdateEligibleWindowMs
        if (isRecentlyUpdatedLauncher) {
            val usageBoost = if (usage != null) {
                min(20.0, (usage.foregroundMs14d.toDouble() / (30.0 * 60_000.0)) * 20.0)
            } else {
                0.0
            }
            val score = ((80.0 + usageBoost) * 10.0).toInt() / 10.0
            return Triple(
                DecisionOutcome.CANDIDATE,
                score,
                AppLocale.t(
                    "Yakın zamanda güncellendi ve ham (verify) durumda; optimize edilmeye hazır.",
                    "Recently updated and in verify state; ready to optimize."
                )
            )
        }

        if (usage == null) {
            return Triple(
                DecisionOutcome.DO_NOTHING_UNCERTAIN,
                0.0,
                AppLocale.t(
                    "Ön plan kullanım özeti yok; eksik gözlem sıfır sayılmadığı için bekleniyor.",
                    "No foreground usage summary yet; missing observation is not treated as zero."
                )
            )
        }

        val launches = usage.launchCountObserved
        val bgSuffix = if (usage.backgroundWarning) {
            AppLocale.t(
                " (Arka plan tüketim uyarısı tek başına derleme gerekçesi değildir.)",
                " (Background warning alone is not a compile trigger.)"
            )
        } else {
            ""
        }

        if (usage.foregroundMs14d < thresholds.minForegroundMs14d) {
            val min = usage.foregroundMs14d / 60_000L
            val threshMin = thresholds.minForegroundMs14d / 60_000L
            return Triple(
                DecisionOutcome.DO_NOTHING_LOW_USAGE,
                0.0,
                AppLocale.t(
                    "Son 14 günde ön plan kullanımı düşük ($min dk < $threshMin dk).$bgSuffix",
                    "Low 14-day foreground usage ($min min < $threshMin min).$bgSuffix"
                )
            )
        }

        if (launches == null || usage.observedLaunchDays < thresholds.minObservedLaunchDays) {
            return Triple(
                DecisionOutcome.DO_NOTHING_UNCERTAIN,
                0.0,
                AppLocale.t(
                    "Açılış sayısı penceresi yetersiz (${usage.observedLaunchDays} gün); ölçüm belirsiz.$bgSuffix",
                    "Insufficient launch observation window (${usage.observedLaunchDays}d); uncertain.$bgSuffix"
                )
            )
        }

        if (launches < thresholds.minLaunches14d) {
            return Triple(
                DecisionOutcome.DO_NOTHING_LOW_USAGE,
                0.0,
                AppLocale.t(
                    "Gözlemlenen açılış sayısı düşük ($launches < ${thresholds.minLaunches14d}).$bgSuffix",
                    "Low observed launch count ($launches < ${thresholds.minLaunches14d}).$bgSuffix"
                )
            )
        }

        if (uncertainty > thresholds.maxUncertaintyForCandidate) {
            return Triple(
                DecisionOutcome.DO_NOTHING_UNCERTAIN,
                0.0,
                AppLocale.t(
                    "Belirsizlik eşik üstünde (${"%.2f".format(uncertainty)} > ${thresholds.maxUncertaintyForCandidate}).",
                    "Uncertainty above threshold (${"%.2f".format(uncertainty)} > ${thresholds.maxUncertaintyForCandidate})."
                )
            )
        }

        val fgScore = min(1.0, usage.foregroundMs14d.toDouble() / (60.0 * 60_000.0))
        val launchScore = min(1.0, launches.toDouble() / 20.0)
        val emaScore = min(1.0, usage.emaDailyForegroundMs / (10.0 * 60_000.0))
        val score = ((fgScore * 0.45) + (launchScore * 0.30) + (emaScore * 0.25)) * (1.0 - uncertainty * 0.4) * 100.0

        return Triple(
            DecisionOutcome.CANDIDATE,
            (score * 10.0).toInt() / 10.0,
            AppLocale.t(
                "Verify adayı: 14g ${usage.foregroundMs14d / 60_000L} dk, $launches açılış (${usage.observedLaunchDays}g pencere).$bgSuffix",
                "Verify candidate: 14d ${usage.foregroundMs14d / 60_000L} min, $launches launches (${usage.observedLaunchDays}d window).$bgSuffix"
            )
        )
    }

    private fun isCooldownActive(
        cooldown: CooldownEntry,
        pkg: RawPackageInfo,
        nowMs: Long
    ): Boolean {
        val sameBuild = cooldown.versionCode == pkg.versionCode &&
            (cooldown.lastUpdateTimeMs == 0L || cooldown.lastUpdateTimeMs == pkg.lastUpdateTimeMs)
        return sameBuild && nowMs < cooldown.expiresAtMs
    }

    private fun computeUncertainty(
        usageAccessGranted: Boolean,
        shizukuAvailable: Boolean,
        artStatus: ArtFilter,
        observedLaunchDays: Int,
        hasUsageSummary: Boolean
    ): Double {
        var u = 0.0
        if (!usageAccessGranted) u += 0.45
        if (!shizukuAvailable) u += 0.45
        if (artStatus == ArtFilter.MISSING || artStatus == ArtFilter.UNKNOWN) u += 0.25
        if (!hasUsageSummary) u += 0.20
        if (observedLaunchDays in 1 until thresholds.minObservedLaunchDays) u += 0.25
        if (observedLaunchDays == 0 && usageAccessGranted) u += 0.30
        return u.coerceIn(0.0, 1.0)
    }

    private fun outcomeSortRank(outcome: DecisionOutcome): Int = when (outcome) {
        DecisionOutcome.CANDIDATE -> 0
        DecisionOutcome.DO_NOTHING_COOLDOWN -> 1
        DecisionOutcome.DO_NOTHING_RECENT_UPDATE -> 2
        DecisionOutcome.DO_NOTHING_UNCERTAIN -> 3
        DecisionOutcome.DO_NOTHING_LOW_USAGE -> 4
        DecisionOutcome.DO_NOTHING_ALREADY_OPTIMIZED -> 5
        DecisionOutcome.DO_NOTHING_PROTECTED -> 6
    }
}
