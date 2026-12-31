package com.ihernux.a55opti.collector

import android.content.Context
import com.ihernux.a55opti.engine.AppLanguageMode
import com.ihernux.a55opti.engine.AppLocale

object AppLanguagePrefs {
    private const val PREFS = "a55opti_prefs"
    private const val KEY_LANG_MODE = "app_language_mode"

    fun load(context: Context): AppLanguageMode {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LANG_MODE, AppLanguageMode.SYSTEM.code)
        return AppLanguageMode.fromCode(raw)
    }

    fun save(context: Context, mode: AppLanguageMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANG_MODE, mode.code)
            .apply()
        AppLocale.mode = mode
    }

    fun sync(context: Context): AppLanguageMode {
        val mode = load(context)
        AppLocale.mode = mode
        return mode
    }
}
