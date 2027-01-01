package com.ihernux.a55opti.engine

/** Alternatives use total foreground time over the same post-update window. */
internal class UsagePolicy(private val limits: EngineThresholds, refresh: Boolean) {
    private val factor = if (refresh) 2 else 1
    private val minimum = limits.minForegroundMs14d * factor
    private val intensive = maxOf(minimum, 30 * 60_000L * factor)
    private val longGame = maxOf(minimum, 60 * 60_000L * factor)
    private val days = limits.minForegroundDays
    private val visits = limits.minLaunches14d

    fun match(usage: UsageWindowSummary, game: Boolean): String? {
        val ms = usage.foregroundMs14d
        val count = usage.launchCountObserved ?: 0
        if (usage.observedForegroundDays < 1 || ms < minimum || ms <= 0) return null
        return when {
            count >= visits -> AppLocale.t("Sık kullanım", "Frequent use")
            usage.observedForegroundDays >= days -> AppLocale.t("Düzenli kullanım", "Regular use")
            ms >= intensive && count >= 2 -> AppLocale.t("Yoğun kullanım", "Intensive use")
            game && ms >= longGame -> AppLocale.t("Uzun oyun süresi", "Long gameplay")
            else -> null
        }
    }

    fun requirements(game: Boolean): String {
        val short = minimum / 60_000
        val long = intensive / 60_000
        val play = longGame / 60_000
        val standard = AppLocale.t(
            "$short dk ve ($visits giriş veya $days gün) ya da $long dk ve 2 giriş",
            "$short min and ($visits visits or $days days), or $long min and 2 visits")
        return if (game) standard + AppLocale.t(" veya $play dk oyun", " or $play min of play") else standard
    }
}
