package com.ihernux.a55opti.engine

import java.util.Locale

enum class AppLanguageMode(val code: String) {
    SYSTEM("system"),
    TR("tr"),
    EN("en");

    companion object {
        fun fromCode(code: String?): AppLanguageMode = when (code?.lowercase(Locale.US)) {
            "tr" -> TR
            "en" -> EN
            else -> SYSTEM
        }
    }
}

object AppLocale {
    @Volatile
    var mode: AppLanguageMode = AppLanguageMode.SYSTEM

    fun isTurkish(systemLocale: Locale = Locale.getDefault()): Boolean = when (mode) {
        AppLanguageMode.TR -> true
        AppLanguageMode.EN -> false
        AppLanguageMode.SYSTEM -> systemLocale.language.equals("tr", ignoreCase = true)
    }

    fun t(tr: String, en: String): String = if (isTurkish()) tr else en

    fun t(isTr: Boolean, tr: String, en: String): String = if (isTr) tr else en
}
