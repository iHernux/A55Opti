package com.ihernux.a55opti.engine

enum class AccessMode(val labelTr: String, val labelEn: String) {
    NORMAL_ONLY("Yalnız Normal APK", "Normal APK only"),
    SHIZUKU_READ_ONLY("Shizuku (Salt Okunur)", "Shizuku (Read-only)");

    fun label(isTr: Boolean = AppLocale.isTurkish()): String = if (isTr) labelTr else labelEn
}

enum class ArtFilter(val raw: String) {
    SPEED_PROFILE("speed-profile"),
    SPEED("speed"),
    EVERYTHING("everything"),
    VERIFY("verify"),
    SPACE("space"),
    SPACE_PROFILE("space-profile"),
    QUICKEN("quicken"),
    RUN_FROM_APK("run-from-apk"),
    UNKNOWN("unknown"),
    MISSING("missing");

    companion object {
        fun parse(raw: String?): ArtFilter {
            val normalized = raw?.trim()?.lowercase().orEmpty()
            if (normalized.isEmpty()) return MISSING
            return entries.firstOrNull { it.raw == normalized } ?: UNKNOWN
        }
    }
}

data class DexoptEntry(
    val path: String,
    val isBaseApk: Boolean,
    val abi: String,
    val status: ArtFilter,
    val rawStatus: String,
    val reason: String,
    val isPrimaryAbi: Boolean
)

data class PackageArtRecord(
    val packageName: String,
    val basePrimaryStatus: ArtFilter,
    val basePrimaryReason: String,
    val hasVerifySplit: Boolean,
    val entries: List<DexoptEntry>
)

data class RawPackageInfo(
    val packageName: String,
    val label: String,
    val uid: Int,
    val isSystem: Boolean,
    val isUpdatedSystem: Boolean,
    val isEnabled: Boolean,
    val isVmSafeMode: Boolean,
    val isDebuggable: Boolean,
    val isGame: Boolean,
    val isKeyboard: Boolean,
    val isAccessibilityService: Boolean,
    val isWidgetProvider: Boolean,
    val isActiveInstall: Boolean,
    val isLauncherOrHome: Boolean,
    val versionCode: Long,
    val lastUpdateTimeMs: Long,
    val firstInstallTimeMs: Long,
    val hasLaunchIntent: Boolean
)

data class DailyUsageEntry(
    val packageName: String,
    val epochDay: Long,
    val foregroundMs: Long,
    val launchCount: Int
)

data class UsageWindowSummary(
    val packageName: String,
    val foregroundMs14d: Long,
    val launchCountObserved: Int?,
    val observedForegroundDays: Int,
    val observedLaunchDays: Int,
    val lastTimeUsedMs: Long,
    val emaDailyForegroundMs: Double,
    val backgroundWarning: Boolean
)

enum class ProtectionReason(val labelTr: String, val labelEn: String) {
    SYSTEM_PACKAGE("Sistem paketi", "System package"),
    CORE_UID("Çekirdek UID (<10000)", "Core UID (<10000)"),
    SHARED_UID_GROUP("Ortak UID grubu", "Shared UID group"),
    DISABLED("Devre dışı", "Disabled"),
    VM_SAFE_MODE("VM_SAFE_MODE", "VM_SAFE_MODE"),
    DEBUGGABLE("Hata ayıklanabilir", "Debuggable"),
    GAME("Oyun", "Game"), // Read legacy reports only.
    HEALTH_APP("Sağlık / CGM", "Health / CGM"),
    KEYBOARD_IME("Klavye (IME)", "Keyboard (IME)"),
    WIDGET_PROVIDER("Widget sağlayıcı", "Widget provider"),
    ACCESSIBILITY_SERVICE("Erişilebilirlik servisi", "Accessibility service"),
    ACTIVE_INSTALL_OR_STORE("Aktif kurulum / mağaza", "Active install / store"),
    CARRIER_OR_TELEPHONY("Operatör / taşıyıcı", "Carrier / telephony"),
    LAUNCHER_OR_CRITICAL("Başlatıcı / kritik", "Launcher / critical"),
    SAMSUNG_MODULE("Samsung modülü", "Samsung module");

    fun label(isTr: Boolean = AppLocale.isTurkish()): String = if (isTr) labelTr else labelEn
}

enum class DecisionOutcome(val labelTr: String, val labelEn: String) {
    CANDIDATE("Aday", "Candidate"),
    DO_NOTHING_PROTECTED("Korunan", "Protected"),
    DO_NOTHING_ALREADY_OPTIMIZED("Derlenmiş", "Compiled"),
    DO_NOTHING_LOW_USAGE("Düşük kullanım", "Low use"),
    DO_NOTHING_RECENT_UPDATE("Yeni güncelleme", "Recent update"),
    DO_NOTHING_COOLDOWN("Beklemede", "Cooldown"),
    DO_NOTHING_UNCERTAIN("Belirsiz", "Uncertain");

    fun label(isTr: Boolean = AppLocale.isTurkish()): String = if (isTr) labelTr else labelEn
}

data class DecisionRecord(
    val packageName: String,
    val label: String,
    val uid: Int,
    val sharedUidCount: Int,
    val outcome: DecisionOutcome,
    val score: Double,
    val uncertainty: Double,
    val protectionReasons: List<ProtectionReason>,
    val rationale: String,
    val artStatus: ArtFilter,
    val artReason: String,
    val hasVerifySplit: Boolean,
    val foregroundMs14d: Long,
    val launchCountObserved: Int?,
    val observedLaunchDays: Int,
    val emaDailyForegroundMs: Double,
    val backgroundWarning: Boolean
)

enum class CooldownReason(val labelTr: String, val labelEn: String) {
    NO_TRANSITION("ART geçişi oluşmadı", "No ART transition"),
    NO_GAIN("Ölçülen kazanç yok", "No measured gain");

    fun label(isTr: Boolean = AppLocale.isTurkish()): String = if (isTr) labelTr else labelEn
}

data class CooldownEntry(
    val packageName: String,
    val reason: CooldownReason,
    val recordedAtMs: Long,
    val versionCode: Long,
    val lastUpdateTimeMs: Long,
    val expiresAtMs: Long,
    val note: String
)

data class SharedUidGroupSummary(
    val uid: Int,
    val packages: List<String>,
    val verifyCount: Int,
    val speedProfileCount: Int,
    val missingOrUnknownCount: Int
)

data class EngineThresholds(
    val minForegroundMs14d: Long = 5L * 60L * 1000L,
    val minLaunches14d: Int = 10,
    val minObservedLaunchDays: Int = 1,
    val postUpdateCooldownMs: Long = 0L,
    val minForegroundDays: Int = 3,
    val maxUncertaintyForCandidate: Double = 0.30,
    val emaAlpha: Double = 0.25,
    val minImprovementMs: Double = 50.0,
    val minImprovementPct: Double = 8.0,
    val minSamplesPerPhase: Int = 10,
    val cooldownDurationMs: Long = 30L * 24L * 60L * 60L * 1000L
)

data class ScanSnapshotMeta(
    val timestampMs: Long,
    val accessMode: AccessMode,
    val usageAccessGranted: Boolean,
    val scanDurationMs: Long,
    val batteryLevelPct: Int?,
    val batteryTempC: Double?,
    val thermalStatus: Int?,
    val thermalNote: String,
    val systemUiGfx: SystemUiGfxStats? = null,
    val hardwareHealth: HardwareHealthSnapshot? = null,
    val autoBlockerRawState: Int? = null
)

data class AnalysisReport(
    val meta: ScanSnapshotMeta,
    val totalPackages: Int,
    val thirdPartyPackages: Int,
    val systemPackages: Int,
    val sharedUidGroupCount: Int,
    val sharedUidPackageCount: Int,
    val verifyTotal: Int,
    val verifySystem: Int,
    val verifyThirdParty: Int,
    val speedProfileTotal: Int,
    val speedTotal: Int,
    val missingArtTotal: Int,
    val candidateCount: Int,
    val isHealthyNoOp: Boolean,
    val sharedUidGroups: List<SharedUidGroupSummary>,
    val decisions: List<DecisionRecord>,
    val updateReview: UpdateReview? = null,
    val changes: List<ScanChange> = emptyList(),
    val timing: ScanTiming? = null
)

data class MeasurementPhase(
    val name: String,
    val targetFilter: ArtFilter,
    val actualFilterAfter: ArtFilter?,
    val actualReasonAfter: String?,
    val launchTimesMs: List<Long>,
    val fullLoadTimesMs: List<Long> = emptyList(),
    val warmupAlreadyExcluded: Boolean = false
)

data class MeasurementRunInput(
    val packageName: String,
    val recordedAtMs: Long,
    val versionCode: Long,
    val lastUpdateTimeMs: Long = 0L,
    val screenTimeoutBeforeMs: Long?,
    val screenTimeoutTestMs: Long?,
    val screenTimeoutRestoredMs: Long?,
    val returnedToPriorApp: Boolean,
    val baselineA1: MeasurementPhase,
    val treatmentB: MeasurementPhase,
    val controlA2: MeasurementPhase,
    val observation: Boolean = false
)

enum class MeasurementVerdict(val labelTr: String, val labelEn: String) {
    OBSERVED("Önce / sonra", "Before / after"),
    VALID_IMPROVEMENT("Geçerli İyileşme", "Valid Improvement"),
    VALID_NO_GAIN("Geçerli · Kazanç Yok", "Valid · No Gain"),
    INVALID_NO_ART_TRANSITION("Geçersiz · ART Geçmedi", "Invalid · No ART Transition"),
    INVALID_SCREEN_TIMEOUT_NOT_RESTORED("Geçersiz · Ekran Süresi Dönmedi", "Invalid · Timeout Not Restored"),
    INVALID_INSUFFICIENT_SAMPLES("Geçersiz · Yetersiz Örnek", "Invalid · Insufficient Samples"),
    INVALID_INCONSISTENT_CONTROL("Belirsiz · Tekrarla", "Inconclusive · Retest");

    fun label(isTr: Boolean = AppLocale.isTurkish()): String = if (isTr) labelTr else labelEn
}

data class PhaseStats(
    val sampleCount: Int,
    val medianMs: Double?,
    val iqrMs: Double?,
    val fullLoadMedianMs: Double?
)

data class MeasurementEvaluation(
    val packageName: String,
    val verdict: MeasurementVerdict,
    val a1Stats: PhaseStats,
    val bStats: PhaseStats,
    val a2Stats: PhaseStats,
    val deltaMs: Double?,
    val deltaPct: Double?,
    val reasons: List<String>,
    val shouldTriggerCooldown: Boolean,
    val cooldownReason: CooldownReason?
)
