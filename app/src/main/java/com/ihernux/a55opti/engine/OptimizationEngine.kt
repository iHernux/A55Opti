package com.ihernux.a55opti.engine

fun isInstallProfile(filter: ArtFilter, reason: String) =
    filter == ArtFilter.SPEED_PROFILE && reason in setOf("install", "install-dm")

enum class PackageOptOutcome(val labelTr: String, val labelEn: String) {
    COMPILED_VERIFIED("Derlendi", "Compiled"),
    NO_TRANSITION("Değişmedi", "Unchanged"),
    SKIPPED_THERMAL("Isı durdurdu", "Thermal stop"),
    FAILED("Hata", "Failed");

    fun label(isTr: Boolean = AppLocale.isTurkish()): String = if (isTr) labelTr else labelEn
}

data class PackageOptItemResult(
    val packageName: String,
    val label: String,
    val beforeStatus: ArtFilter,
    val afterStatus: ArtFilter,
    val outcome: PackageOptOutcome,
    val durationMs: Long,
    val detail: String
)

data class OptimizationProgress(
    val currentIndex: Int,
    val totalCount: Int,
    val currentPackage: String?,
    val currentLabel: String?,
    val batteryTempC: Double?,
    val thermalStatus: Int?,
    val completed: List<PackageOptItemResult>
)

data class OptimizationSummary(
    val totalTargets: Int,
    val verifiedCompiled: Int,
    val noTransitionCount: Int,
    val stoppedByThermal: Boolean,
    val totalDurationMs: Long,
    val items: List<PackageOptItemResult>
)

object OptimizationEngine {
    private val VALID_PACKAGE_RE = Regex("^[a-zA-Z0-9_.]+$")

    fun validatePackageName(packageName: String): Boolean =
        packageName != "com.ihernux.a55opti" && packageName.isNotEmpty() && packageName.length <= 255 && VALID_PACKAGE_RE.matches(packageName)

    fun jobFinished(output: String) = !output.startsWith("ERR:") &&
        output.lineSequence().any { it.trim() == "Job finished." }

    fun canVerifyResult(output: String, after: ArtFilter): Boolean =
        output.lineSequence().any { it.trim() == "Success" } &&
            after in setOf(ArtFilter.VERIFY, ArtFilter.SPEED_PROFILE)

    fun isCharging(plugged: Int, status: Int): Boolean = plugged > 0 &&
        (status == android.os.BatteryManager.BATTERY_STATUS_CHARGING ||
            status == android.os.BatteryManager.BATTERY_STATUS_FULL)

    fun isThermalSafe(
        thermalStatus: Int?,
        batteryTempC: Double?,
        maxThermalStatus: Int = android.os.PowerManager.THERMAL_STATUS_SEVERE,
        maxBatteryTempC: Double = 40.0
    ): Boolean {
        return thermalStatus != null && thermalStatus in 0 until maxThermalStatus &&
            batteryTempC != null && batteryTempC.isFinite() && batteryTempC in -20.0..<maxBatteryTempC
    }

    fun measurementTargets(report: AnalysisReport): List<DecisionRecord> =
        selectTargets(report).filter { it.artStatus == ArtFilter.VERIFY }

    fun selectTargets(report: AnalysisReport): List<DecisionRecord> =
        report.decisions.filter {
            it.outcome == DecisionOutcome.CANDIDATE &&
                it.protectionReasons.isEmpty() &&
                (it.artStatus == ArtFilter.VERIFY || isInstallProfile(it.artStatus, it.artReason)) &&
                validatePackageName(it.packageName)
        }
}
