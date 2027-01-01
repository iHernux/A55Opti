package com.ihernux.a55opti.engine

enum class UpdateKind(val tr: String, val en: String, val days: Int) {
    ANDROID("Android sürümü değişti", "Android version changed", 30),
    ONE_UI("One UI sürümü değişti", "One UI version changed", 30),
    ART("ART modülü değişti", "ART module changed", 30),
    SECURITY("Güvenlik yaması değişti", "Security patch changed", 14),
    FIRMWARE("Sistem derlemesi değişti", "System build changed", 14),
    MODULE("Sistem modülleri değişti", "System modules changed", 14)
}

data class UpdateReview(val kind: UpdateKind, val affected: Int, val targets: Set<String>)

internal data class SystemStamp(
    val sdk: Int, val build: String, val patch: String, val oneUi: String,
    val art: String, val metadata: String, val modules: String
) {
    fun changeFrom(old: SystemStamp?): UpdateKind? {
        old ?: return null
        fun changed(a: String, b: String) = a.isNotBlank() && b.isNotBlank() && a != b
        return when {
            sdk != old.sdk -> UpdateKind.ANDROID
            changed(oneUi, old.oneUi) -> UpdateKind.ONE_UI
            changed(art, old.art) -> UpdateKind.ART
            changed(patch, old.patch) -> UpdateKind.SECURITY
            changed(build, old.build) -> UpdateKind.FIRMWARE
            changed(metadata, old.metadata) || changed(modules, old.modules) -> UpdateKind.MODULE
            else -> null
        }
    }

    fun retainingMissing(old: SystemStamp?) = if (old == null) this else copy(
        patch = patch.ifBlank { old.patch }, oneUi = oneUi.ifBlank { old.oneUi },
        art = art.ifBlank { old.art }, metadata = metadata.ifBlank { old.metadata },
        modules = modules.ifBlank { old.modules })
}

internal data class UpdateHistory(
    val stamp: SystemStamp, val time: Long, val compiled: Map<String, String>,
    val pending: Map<String, String> = emptyMap(), val kind: UpdateKind? = null, val until: Long = 0L
) {
    fun window(current: SystemStamp, now: Long): UpdateKind? =
        current.changeFrom(stamp) ?: kind?.takeIf { now >= time && now < until && pending.isNotEmpty() }
}

internal data class UpdateScan(
    val next: UpdateHistory, val kind: UpdateKind?, val affected: Set<String>
) {
    fun hasRecentUse(entries: List<DailyUsageEntry>, today: Long): Boolean {
        val days = kind?.days ?: return false
        return entries.filter { it.epochDay in (today - days + 1)..today }
            .sumOf { it.foregroundMs.coerceAtLeast(0L) } >= 60_000L
    }

    companion object {
        private const val DAY = 86_400_000L

        fun compare(previous: UpdateHistory?, stamp: SystemStamp, now: Long, packages: List<RawPackageInfo>,
                    records: Map<String, PackageArtRecord>): UpdateScan {
            val old = previous?.takeIf { now >= it.time && now - it.time <= 45 * DAY }
            val changed = stamp.changeFrom(old?.stamp)
            val kind = old?.window(stamp, now)
            val source = when {
                changed != null -> old?.compiled.orEmpty()
                kind != null -> old.pending
                else -> emptyMap()
            }
            val compiled = mutableMapOf<String, String>()
            val affected = mutableMapOf<String, String>()
            for (pkg in packages) {
                val name = pkg.packageName
                val art = records[name] ?: continue
                val key = "${pkg.uid}/${pkg.versionCode}/${pkg.firstInstallTimeMs}/${pkg.lastUpdateTimeMs}"
                when (art.basePrimaryStatus) {
                    ArtFilter.SPEED_PROFILE, ArtFilter.SPEED, ArtFilter.EVERYTHING -> compiled[name] = key
                    ArtFilter.VERIFY -> if (source[name] == key && art.basePrimaryReason != "cmdline" &&
                        pkg.lastUpdateTimeMs > 0 && pkg.lastUpdateTimeMs <= (old?.time ?: 0L)) {
                        affected[name] = key
                    }
                    else -> Unit
                }
            }
            val until = if (changed != null) now + 7 * DAY else old?.until ?: 0L
            val next = UpdateHistory(stamp.retainingMissing(old?.stamp), now, compiled, affected,
                kind?.takeIf { affected.isNotEmpty() }, until)
            return UpdateScan(next, kind, affected.keys)
        }
    }
}
