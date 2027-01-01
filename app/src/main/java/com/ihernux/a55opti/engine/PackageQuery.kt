package com.ihernux.a55opti.engine

/** Policy and ART describe different things. Neither changes the other. */
enum class ArtView(val tr: String, val en: String = tr) {
    ALL("Tümü", "All"), VERIFY("verify"), PROFILE("speed-profile"),
    INSTALL("Kurulum profili", "Install profile"), SPLIT("Split verify"),
    OTHER("Diğer", "Other"), UNKNOWN("Bilinmiyor", "Unknown");

    fun includes(row: DecisionRecord): Boolean = when (this) {
        ALL -> true
        VERIFY -> row.artStatus == ArtFilter.VERIFY
        PROFILE -> row.artStatus == ArtFilter.SPEED_PROFILE
        INSTALL -> isInstallProfile(row.artStatus, row.artReason)
        SPLIT -> row.hasVerifySplit
        UNKNOWN -> row.artStatus == ArtFilter.UNKNOWN || row.artStatus == ArtFilter.MISSING
        OTHER -> !VERIFY.includes(row) && !PROFILE.includes(row) && !UNKNOWN.includes(row)
    }

    fun label(isTr: Boolean) = if (isTr) tr else en
}

data class PackageQuery(
    val decision: DecisionOutcome? = null,
    val art: ArtView = ArtView.ALL,
    val text: String = ""
) {
    fun matches(row: DecisionRecord): Boolean {
        if (decision != null && row.outcome != decision || !art.includes(row)) return false
        val needle = text.trim()
        return needle.isEmpty() || row.packageName.contains(needle, ignoreCase = true) ||
            row.label.contains(needle, ignoreCase = true) || needle == row.uid.toString()
    }
}
