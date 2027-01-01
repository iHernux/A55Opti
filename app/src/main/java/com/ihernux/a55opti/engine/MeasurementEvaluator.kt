package com.ihernux.a55opti.engine

import kotlin.math.abs

class MeasurementEvaluator(
    private val thresholds: EngineThresholds = EngineThresholds()
) {
    fun evaluate(input: MeasurementRunInput): MeasurementEvaluation {
        val reasons = mutableListOf<String>()

        val a1Stats = computePhaseStats(input.baselineA1)
        val bStats = computePhaseStats(input.treatmentB)
        val a2Stats = computePhaseStats(input.controlA2)

        // 1. Ekran zaman asimi geri yukleme kontrolu (zorunlu cihaz testi disiplini)
        val timeoutOk = input.screenTimeoutBeforeMs != null &&
            input.screenTimeoutRestoredMs != null &&
            input.screenTimeoutBeforeMs == input.screenTimeoutRestoredMs
        if (!timeoutOk) {
            reasons += AppLocale.t(
                "Ekran zaman aşımı başlangıç değerine geri yüklenmedi veya doğrulanmadı (${input.screenTimeoutBeforeMs} -> ${input.screenTimeoutRestoredMs}).",
                "Screen timeout was not restored or verified (${input.screenTimeoutBeforeMs} -> ${input.screenTimeoutRestoredMs})."
            )
            return MeasurementEvaluation(
                packageName = input.packageName,
                verdict = MeasurementVerdict.INVALID_SCREEN_TIMEOUT_NOT_RESTORED,
                a1Stats = a1Stats,
                bStats = bStats,
                a2Stats = a2Stats,
                deltaMs = null,
                deltaPct = null,
                reasons = reasons,
                shouldTriggerCooldown = false,
                cooldownReason = null
            )
        }

        if (!input.returnedToPriorApp) {
            reasons += AppLocale.t(
                "Uyarı: Test sonrası önceki sohbete/uygulamaya dönüş doğrulanmadı.",
                "Warning: Return to prior app after test was not verified."
            )
        }

        // 2. Fiili ART gecisi dogrulamasi (Sound Assistant ornegi)
        val target = input.treatmentB.targetFilter
        val actual = input.treatmentB.actualFilterAfter
        if (input.observation) {
            val before = input.baselineA1
            val ok = before.targetFilter == ArtFilter.SPEED_PROFILE &&
                before.actualFilterAfter == ArtFilter.SPEED_PROFILE &&
                isInstallProfile(ArtFilter.SPEED_PROFILE, before.actualReasonAfter.orEmpty()) &&
                target == ArtFilter.SPEED_PROFILE && actual == target && input.treatmentB.actualReasonAfter == "cmdline"
            val enough = listOf(before, input.treatmentB).all { phase ->
                !phase.warmupAlreadyExcluded && phase.launchTimesMs.size == thresholds.minSamplesPerPhase + 1 &&
                    phase.launchTimesMs.all { it in 1..60000 }
            }
            val verdict = when {
                !ok -> MeasurementVerdict.INVALID_NO_ART_TRANSITION
                !enough -> MeasurementVerdict.INVALID_INSUFFICIENT_SAMPLES
                else -> MeasurementVerdict.OBSERVED
            }
            reasons += AppLocale.t(
                "Kurulum profili karşılaştırması. Geri dönüş kontrolü yok. Tek başına kazanç kanıtı sayılmaz.",
                "Install profile comparison without a return control. This alone cannot establish a gain.")
            return MeasurementEvaluation(input.packageName, verdict, a1Stats, bStats, a2Stats,
                null, null, reasons, false, null)
        }
        val controls = listOf(input.baselineA1, input.controlA2)
        if (controls.any { it.targetFilter != ArtFilter.VERIFY || it.actualFilterAfter != ArtFilter.VERIFY } ||
            target !in setOf(ArtFilter.SPEED_PROFILE, ArtFilter.SPEED)) {
            return MeasurementEvaluation(input.packageName, MeasurementVerdict.INVALID_NO_ART_TRANSITION,
                a1Stats, bStats, a2Stats, null, null, listOf(AppLocale.t(
                    "A1 ve A2 verify olmalı, B derlenmiş olmalı.", "Expected verify controls and a compiled treatment.")),
                false, null)
        }
        if (actual == null || actual != target) {
            reasons += AppLocale.t(
                "Hedef ART filtresi ${target.raw} istendi ancak fiili durum ${actual?.raw ?: "boş"} kaldı.",
                "Requested ART filter ${target.raw} but actual state remained ${actual?.raw ?: "empty"}."
            )
            return MeasurementEvaluation(
                packageName = input.packageName,
                verdict = MeasurementVerdict.INVALID_NO_ART_TRANSITION,
                a1Stats = a1Stats,
                bStats = bStats,
                a2Stats = a2Stats,
                deltaMs = null,
                deltaPct = null,
                reasons = reasons,
                shouldTriggerCooldown = true,
                cooldownReason = CooldownReason.NO_TRANSITION
            )
        }

        val minN = thresholds.minSamplesPerPhase
        if ((controls + input.treatmentB).any { phase ->
                phase.warmupAlreadyExcluded || phase.launchTimesMs.size != minN + 1 ||
                    phase.launchTimesMs.any { it !in 1..60000 }
            }) {
            reasons += AppLocale.t(
                "Her fazda 1 ısınma ve tam $minN soğuk açılış gerekli (A1=${a1Stats.sampleCount}, B=${bStats.sampleCount}, A2=${a2Stats.sampleCount}).",
                "Exactly one warmup and $minN cold launches per phase required (A1=${a1Stats.sampleCount}, B=${bStats.sampleCount}, A2=${a2Stats.sampleCount})."
            )
            return MeasurementEvaluation(
                packageName = input.packageName,
                verdict = MeasurementVerdict.INVALID_INSUFFICIENT_SAMPLES,
                a1Stats = a1Stats,
                bStats = bStats,
                a2Stats = a2Stats,
                deltaMs = null,
                deltaPct = null,
                reasons = reasons,
                shouldTriggerCooldown = false,
                cooldownReason = null
            )
        }

        val mA1 = a1Stats.medianMs!!
        val mB = bStats.medianMs!!
        val mA2 = a2Stats.medianMs!!

        // 4. Asiri termal / ortam kaymasi kontrolu (A1 ve A2 arasinda > %25 fark varsa kontrol bozulmus sayilir)
        val avgBaseline = (mA1 + mA2) / 2.0
        val controlDriftPct = if (avgBaseline > 0.0) abs(mA2 - mA1) / avgBaseline * 100.0 else 0.0
        if (controlDriftPct > 25.0) {
            reasons += AppLocale.t(
                "A1 ve A2 kontrol fazları arasında yüksek kayma (%${"%.1f".format(controlDriftPct)}).",
                "High drift between A1 and A2 control phases (${"%.1f".format(controlDriftPct)}%)."
            )
            return MeasurementEvaluation(
                packageName = input.packageName,
                verdict = MeasurementVerdict.INVALID_INCONSISTENT_CONTROL,
                a1Stats = a1Stats,
                bStats = bStats,
                a2Stats = a2Stats,
                deltaMs = null,
                deltaPct = null,
                reasons = reasons,
                shouldTriggerCooldown = false,
                cooldownReason = null
            )
        }

        val refMs = minOf(mA1, mA2)
        val deltaMs = refMs - mB
        val deltaPct = if (refMs > 0.0) (deltaMs / refMs) * 100.0 else 0.0

        val consistent = mB < mA1 && mB < mA2
        val meetsThresholds = deltaMs >= thresholds.minImprovementMs && deltaPct >= thresholds.minImprovementPct

        val noise = maxOf(a1Stats.iqrMs!!, bStats.iqrMs!!, a2Stats.iqrMs!!)
        val required = maxOf(thresholds.minImprovementMs, refMs * thresholds.minImprovementPct / 100.0)
        if ((meetsThresholds && deltaMs <= noise) || (!meetsThresholds && noise >= required)) {
            return MeasurementEvaluation(input.packageName, MeasurementVerdict.INVALID_INCONSISTENT_CONTROL,
                a1Stats, bStats, a2Stats, deltaMs, deltaPct, listOf(AppLocale.t(
                    "Fark ${fmt(deltaMs)} ms, en yüksek IQR ${fmt(noise)} ms. Daha sakin koşullarda tekrarla.", "Gain ${fmt(deltaMs)} ms, largest IQR ${fmt(noise)} ms. Repeat in quieter conditions.")),
                false, null)
        }
        return if (consistent && meetsThresholds) {
            reasons += AppLocale.t(
                "B fazı hem A1 (${fmt(mA1)} ms) hem A2 (${fmt(mA2)} ms) ortancasından belirgin hızlı (${fmt(mB)} ms, kazanç ${fmt(deltaMs)} ms / %${fmt(deltaPct)}).",
                "Phase B is measurably faster than A1 (${fmt(mA1)} ms) and A2 (${fmt(mA2)} ms) medians (${fmt(mB)} ms, gain ${fmt(deltaMs)} ms / ${fmt(deltaPct)}%)."
            )
            MeasurementEvaluation(
                packageName = input.packageName,
                verdict = MeasurementVerdict.VALID_IMPROVEMENT,
                a1Stats = a1Stats,
                bStats = bStats,
                a2Stats = a2Stats,
                deltaMs = deltaMs,
                deltaPct = deltaPct,
                reasons = reasons,
                shouldTriggerCooldown = false,
                cooldownReason = null
            )
        } else {
            reasons += AppLocale.t(
                "Fayda yok, Android’e bırak. Anlamlı iyileşme eşiği (>= ${fmt(thresholds.minImprovementMs)} ms ve >= %${fmt(thresholds.minImprovementPct)}) karşılanmadı (A1=${fmt(mA1)}, B=${fmt(mB)}, A2=${fmt(mA2)}, fark=${fmt(deltaMs)} ms / %${fmt(deltaPct)}).",
                "Improvement threshold (>= ${fmt(thresholds.minImprovementMs)} ms and >= ${fmt(thresholds.minImprovementPct)}%) not met (A1=${fmt(mA1)}, B=${fmt(mB)}, A2=${fmt(mA2)}, delta=${fmt(deltaMs)} ms / ${fmt(deltaPct)}%)."
            )
            MeasurementEvaluation(
                packageName = input.packageName,
                verdict = MeasurementVerdict.VALID_NO_GAIN,
                a1Stats = a1Stats,
                bStats = bStats,
                a2Stats = a2Stats,
                deltaMs = deltaMs,
                deltaPct = deltaPct,
                reasons = reasons,
                shouldTriggerCooldown = true,
                cooldownReason = CooldownReason.NO_GAIN
            )
        }
    }

    fun computePhaseStats(phase: MeasurementPhase): PhaseStats {
        val trimmed = if (phase.warmupAlreadyExcluded) {
            phase.launchTimesMs
        } else {
            phase.launchTimesMs.drop(1)
        }.filter { it > 0L }

        val fullTrimmed = if (phase.warmupAlreadyExcluded) {
            phase.fullLoadTimesMs
        } else {
            phase.fullLoadTimesMs.drop(1)
        }.filter { it > 0L }

        return PhaseStats(
            sampleCount = trimmed.size,
            medianMs = median(trimmed),
            iqrMs = iqr(trimmed),
            fullLoadMedianMs = median(fullTrimmed)
        )
    }

    private fun median(values: List<Long>): Double? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val n = sorted.size
        return if (n % 2 == 1) {
            sorted[n / 2].toDouble()
        } else {
            (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0
        }
    }

    private fun iqr(values: List<Long>): Double? {
        if (values.size < 4) return null
        val sorted = values.sorted()
        val mid = sorted.size / 2
        val lower = sorted.subList(0, mid)
        val upper = if (sorted.size % 2 == 0) sorted.subList(mid, sorted.size) else sorted.subList(mid + 1, sorted.size)
        val q1 = median(lower) ?: return null
        val q3 = median(upper) ?: return null
        return q3 - q1
    }

    private fun fmt(v: Double): String = "%.1f".format(v)
}

internal fun coldLaunchTime(output: String, pkg: String): Long? = launchTime(output, pkg, "COLD")

internal fun retryableLaunch(output: String, pkg: String): Boolean =
    launchTime(output, pkg, "WARM") != null || launchTime(output, pkg, "HOT") != null

private fun launchTime(output: String, pkg: String, state: String): Long? {
    val fields = output.lineSequence().map { it.trim() }.toList()
    fun value(name: String) = fields.singleOrNull { it.startsWith("$name:") }
        ?.substringAfter(":")?.trim()
    if (value("Status") != "ok" || value("LaunchState") != state ||
        value("Activity")?.substringBefore("/") != pkg) return null
    return value("TotalTime")?.toLongOrNull()?.takeIf { it in 1..60000 }
}
