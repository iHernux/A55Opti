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
        cooldowns: Map<String, CooldownEntry>,
        recovery: Map<String, Int> = emptyMap()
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
                nowMs = nowMs,
                recoveryDays = recovery[pkg.packageName]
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
            isHealthyNoOp = shizukuAvailable && meta.usageAccessGranted && candidateCount == 0 &&
                decisions.none { it.outcome == DecisionOutcome.DO_NOTHING_UNCERTAIN },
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
        nowMs: Long,
        recoveryDays: Int?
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
                    "Birincil ART derleme durumu bilinmiyor (${artStatus.raw}).",
                    "Primary ART compile state could not be read (${artStatus.raw})."
                )
            )
        }

        if (artStatus in setOf(ArtFilter.RUN_FROM_APK, ArtFilter.QUICKEN)) {
            return Triple(DecisionOutcome.DO_NOTHING_UNCERTAIN, 0.0, AppLocale.t(
                "Bu ART durumu seçici derleme kapsamı dışında.",
                "This ART filter is outside the selective compile policy."))
        }
        val refresh = isInstallProfile(artStatus, artReason)
        if (artStatus != ArtFilter.VERIFY && !refresh) {
            val reasonPart = if (artReason.isNotBlank()) " ($artReason)" else ""
            return Triple(
                DecisionOutcome.DO_NOTHING_ALREADY_OPTIMIZED,
                0.0,
                AppLocale.t(
                    "Zaten ${artStatus.raw}$reasonPart durumunda. Ek kazanç ölçülmedi.",
                    "Already ${artStatus.raw}$reasonPart. No further gain measured."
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
                if (cooldown.expiresAtMs == Long.MAX_VALUE) {
                    AppLocale.t(
                        "${cooldown.reason.label()}. Güncellenene kadar Android’e bırakıldı.",
                        "${cooldown.reason.label()}. Left to Android until the next update."
                    )
                } else {
                    val minutes = 1 + (cooldown.expiresAtMs - nowMs - 1) / 60_000
                    val remaining = when {
                        minutes >= 1440 -> AppLocale.t("${minutes / 1440} gün ${minutes / 60 % 24} sa", "${minutes / 1440} d ${minutes / 60 % 24} h")
                        minutes >= 60 -> AppLocale.t("${minutes / 60} sa ${minutes % 60} dk", "${minutes / 60} h ${minutes % 60} min")
                        else -> AppLocale.t("$minutes dk", "$minutes min")
                    }
                    AppLocale.t(
                        "${cooldown.reason.label()}. Yaklaşık $remaining sonra tekrar değerlendirilebilir.",
                        "${cooldown.reason.label()}. Eligible for reassessment in about $remaining."
                    )
                }
            )
        }

        // Only relax the normal usage threshold. All hard checks above remain in force.
        if (recoveryDays != null && artStatus == ArtFilter.VERIFY && usage != null &&
            uncertainty <= thresholds.maxUncertaintyForCandidate) {
            return Triple(DecisionOutcome.CANDIDATE, 100.0, AppLocale.t(
                "Güncelleme sonrası derleme durumu verify’a döndü. Son $recoveryDays günde en az 1 dk kullanıldı.",
                "Previously compiled, now verify after a system change. Used for at least 1 min in $recoveryDays days."))
        }
        val policy = UsagePolicy(thresholds, refresh)
        val days = usage?.observedForegroundDays ?: 0
        val minutes = (usage?.foregroundMs14d ?: 0L) / 60_000
        val visits = usage?.launchCountObserved?.toString() ?: "—"
        val observed = AppLocale.t("$days gün · $minutes dk · $visits giriş", "$days days · $minutes min · $visits visits")
        if (refresh && usage != null && usage.foregroundMs14d > 0 && usage.lastTimeUsedMs <= lastChangedMs) {
            return Triple(DecisionOutcome.DO_NOTHING_LOW_USAGE, 0.0,
                AppLocale.t("Güncelleme sonrası kullanım doğrulanamadı.", "Post-update use is unconfirmed."))
        }
        val route = usage?.let { policy.match(it, pkg.isGame) }
        if (usage == null || route == null) {
            val rule = policy.requirements(pkg.isGame)
            return Triple(DecisionOutcome.DO_NOTHING_LOW_USAGE, 0.0, AppLocale.t(
                "Son 14 günde son kurulum veya güncellemeden sonra $observed. Gereken $rule.",
                "Last 14 days since install or update · $observed. Requires $rule."))
        }
        if (uncertainty > thresholds.maxUncertaintyForCandidate) {
            return Triple(DecisionOutcome.DO_NOTHING_UNCERTAIN, 0.0,
                AppLocale.t("Kullanım verisi yetersiz.", "Usage evidence incomplete."))
        }
        val score = min(100.0, days * 5.0 + usage.foregroundMs14d / 60000.0)
        val detail = if (refresh) AppLocale.t(
            "Kurulum profili ($artReason). Yerel profil varsa yenilenecek.",
            "Install profile ($artReason). Refresh with local data if available.")
        else AppLocale.t("verify durumunda, derleme adayı.", "Currently verify, eligible to compile.")
        return Triple(DecisionOutcome.CANDIDATE, score,
            "$route · $observed. $detail")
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
