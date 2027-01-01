package com.ihernux.a55opti.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.ihernux.a55opti.engine.SystemStamp
import com.ihernux.a55opti.engine.UpdateHistory
import com.ihernux.a55opti.engine.UpdateKind
import org.json.JSONObject

internal class SystemUpdateStore(context: Context) {
    private val prefs = context.getSharedPreferences("system_update", Context.MODE_PRIVATE)
    private val pm = context.packageManager

    @Suppress("DEPRECATION")
    fun current(): SystemStamp {
        val apex = runCatching {
            pm.getInstalledPackages(PackageManager.MATCH_APEX).filter { it.isApex }
                .associate { it.packageName to it.longVersionCode }.toSortedMap()
        }.getOrDefault(emptyMap<String, Long>())
        val metadata = runCatching {
            pm.getPackageInfo("com.google.android.modulemetadata", 0).versionName.orEmpty()
        }.getOrDefault("")
        val oneUi = runCatching {
            ProcessBuilder("/system/bin/getprop", "ro.build.version.oneui").start()
                .inputStream.bufferedReader().use { it.readLine()?.toIntOrNull()?.toString().orEmpty() }
        }.getOrDefault("")
        return SystemStamp(Build.VERSION.SDK_INT, Build.FINGERPRINT, Build.VERSION.SECURITY_PATCH,
            oneUi, (apex["com.google.android.art"] ?: apex["com.android.art"])?.toString().orEmpty(),
            metadata, apex.entries.joinToString("|") { "${it.key}=${it.value}" })
    }

    fun load(): UpdateHistory? = runCatching {
        val json = JSONObject(prefs.getString("history", null) ?: return null)
        fun map(key: String) = json.getJSONObject(key).let { o -> o.keys().asSequence().associateWith { o.getString(it) } }
        UpdateHistory(SystemStamp(json.getInt("sdk"), json.getString("build"), json.getString("patch"),
            json.getString("ui"), json.getString("art"), json.getString("meta"), json.getString("modules")),
            json.getLong("time"), map("compiled"), map("pending"),
            json.optString("kind").takeIf { it.isNotEmpty() }?.let { UpdateKind.valueOf(it) }, json.getLong("until"))
    }.getOrNull()

    fun save(history: UpdateHistory) {
        val json = with(history.stamp) {
            JSONObject().put("sdk", sdk).put("build", build).put("patch", patch).put("ui", oneUi)
                .put("art", art).put("meta", metadata).put("modules", modules)
        }.put("time", history.time).put("compiled", JSONObject(history.compiled))
            .put("pending", JSONObject(history.pending)).put("kind", history.kind?.name.orEmpty())
            .put("until", history.until)
        check(prefs.edit().putString("history", json.toString()).commit()) { "Sistem kaydı saklanamadı." }
    }

    fun dismiss(timestamp: Long) {
        val old = load() ?: return
        if (old.time == timestamp) save(old.copy(pending = emptyMap(), kind = null, until = 0L))
    }
}
