package com.ihernux.a55opti.engine

fun isInstallProfile(filter: ArtFilter, reason: String) =
    filter == ArtFilter.SPEED_PROFILE && reason in setOf("install", "install-dm")

enum class OptimizationMode(val labelTr: String, val labelEn: String) {
    SELECTIVE_FAST("Akıllı Seçici", "Smart Selective"),
    UPDATE_MAINTENANCE("Büyük Güncelleme Bakımı", "Update Maintenance");

    fun label(isTr: Boolean = AppLocale.isTurkish()): String = if (isTr) labelTr else labelEn
}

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
    val mode: OptimizationMode,
    val currentIndex: Int,
    val totalCount: Int,
    val currentPackage: String?,
    val currentLabel: String?,
    val batteryTempC: Double?,
    val thermalStatus: Int?,
    val completed: List<PackageOptItemResult>
)

data class OptimizationSummary(
    val mode: OptimizationMode,
    val totalTargets: Int,
    val verifiedCompiled: Int,
    val noTransitionCount: Int,
    val stoppedByThermal: Boolean,
    val bgDexoptRan: Boolean,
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

    fun isThermalSafe(
        thermalStatus: Int?,
        batteryTempC: Double?,
        maxThermalStatus: Int = 4,
        maxBatteryTempC: Double = 40.0
    ): Boolean {
        return thermalStatus != null && thermalStatus in 0 until maxThermalStatus &&
            batteryTempC != null && batteryTempC.isFinite() && batteryTempC in -20.0..<maxBatteryTempC
    }

    /**
     * Yalniz sert korumasi olmayan ucuncu taraf verify paketlerini secer.
     * SELECTIVE_FAST: yalniz duzenli kullanilan CANDIDATE paketler.
     * UPDATE_MAINTENANCE: sogumada olmayan tum korumasiz ucuncu taraf verify paketler.
     */
    fun selectTargets(report: AnalysisReport, mode: OptimizationMode): List<DecisionRecord> = when (mode) {
        OptimizationMode.SELECTIVE_FAST -> report.decisions.filter {
            it.outcome == DecisionOutcome.CANDIDATE &&
                it.protectionReasons.isEmpty() &&
                (it.artStatus == ArtFilter.VERIFY || isInstallProfile(it.artStatus, it.artReason)) &&
                validatePackageName(it.packageName)
        }
        OptimizationMode.UPDATE_MAINTENANCE -> report.decisions.filter {
            it.protectionReasons.isEmpty() &&
                it.artStatus == ArtFilter.VERIFY &&
                it.outcome != DecisionOutcome.DO_NOTHING_COOLDOWN &&
                validatePackageName(it.packageName)
        }
    }
}
