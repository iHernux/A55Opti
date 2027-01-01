package com.ihernux.a55opti.collector

import com.ihernux.a55opti.engine.DexoptParser
import com.ihernux.a55opti.engine.coldLaunchTime
import com.ihernux.a55opti.engine.retryableLaunch
import org.json.JSONArray
import org.json.JSONObject

/** Runs inside the shell service so cleanup can survive a lost app callback. */
internal class AbaSession(
    private val pkg: String,
    private val guard: ICompileGuard,
    private val dump: (String) -> String
) {
    private fun setting(vararg args: String) =
        BoundedCommand.run(listOf("settings", "--user", "current") + args, 5000).trim()
    private fun timeout() = setting("get", "system", "screen_off_timeout").toLongOrNull()
    private fun writeTimeout(value: Long) {
        setting("put", "system", "screen_off_timeout", value.toString())
        check(timeout() == value) { "Ekran süresini kontrol et ($value ms)." }
    }

    private fun command(vararg args: String): String {
        check(guard.ready()) { "Paket, izin, şarj veya sıcaklık değişti." }
        val result = BoundedCommand.run(args.toList(), 60000, guard::safe)
        check(!result.startsWith("ERR:")) { result.take(80) }
        return result
    }

    private fun state(filter: String) = DexoptParser.parse(dump(pkg))[pkg]?.entries
        ?.firstOrNull { it.isBaseApk && it.isPrimaryAbi && it.status.raw == filter }
        ?: error("ART $filter doğrulanamadı. Ölçüm geçersiz.")

    private fun phase(filter: String, component: String, compile: Boolean = true): JSONObject {
        if (compile) {
            val out = command("pm", "compile", "-m", filter, "-f", pkg)
            check(out.lineSequence().any { it.trim() == "Success" }) { "ART komutu başarısız." }
        }
        state(filter)
        val times = JSONArray()
        var retries = 0
        while (times.length() < 11) {
            command("am", "force-stop", "--user", "current", pkg)
            // A55 can still classify an immediate restart as WARM after force-stop.
            Thread.sleep(1000)
            val launch = command("am", "start", "-W", "--user", "current",
                "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER", "-n", component)
            val time = coldLaunchTime(launch, pkg)
            if (time != null) times.put(time)
            else if (retries >= 2 || !retryableLaunch(launch, pkg)) error("Soğuk açılış doğrulanamadı.")
            else retries++
            Thread.sleep(1000)
        }
        val actual = state(filter)
        return JSONObject().put("targetFilter", filter).put("actualFilterAfter", actual.status.raw)
            .put("discardedRestarts", retries).put("actualReasonAfter", actual.reason).put("launchTimesMs", times)
    }

    fun run(observeInstall: Boolean = false): String {
        check(guard.ready()) { "Paket, şarj veya ısı kontrolü başarısız." }
        // Force-stop may exclude the target from implicit launcher resolution.
        val resolved = command("cmd", "package", "resolve-activity", "--brief", "--user", "current",
            "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER", "-p", pkg)
        val component = checkNotNull(launcherComponent(resolved, pkg)) { "Başlatıcı etkinliği bulunamadı." }
        val old = checkNotNull(timeout()?.takeIf { it > 0 }) { "Ekran süresi okunamadı." }
        val extended = maxOf(old, 1800000L)
        val data = JSONObject().put("packageName", pkg).put("screenTimeoutBeforeMs", old)
            .put("screenTimeoutTestMs", extended)
        try {
            writeTimeout(extended)
            val original = if (observeInstall) "speed-profile" else "verify"
            val initial = state(original)
            if (observeInstall) check(initial.reason in setOf("install", "install-dm")) { "Kurulum profili değişti." }
            data.put("originalFilter", initial.status.raw).put("originalReason", initial.reason)
            data.put("observation", observeInstall)
            data.put("baselineA1", phase(original, component, compile = false))
            check(state(original).reason == initial.reason) { "Ölçüm sırasında ART durumu değişti." }
            data.put("treatmentB", phase("speed-profile", component))
            if (!observeInstall) data.put("controlA2", phase("verify", component))
            check(guard.ready()) { "Paket değişti." }
        } finally {
            try {
                writeTimeout(old)
                data.put("screenTimeoutRestoredMs", old)
            } finally {
                val back = BoundedCommand.run(listOf("am", "start", "-W", "-n",
                    "com.ihernux.a55opti/.ui.MainActivity"), 10000)
                data.put("returnedToPriorApp", back.lineSequence().any { it.trim() == "Status: ok" })
            }
        }
        return data.toString()
    }
}

internal fun launcherComponent(output: String, pkg: String): String? =
    output.lineSequence().map(String::trim).singleOrNull {
        it.startsWith("$pkg/") && it.substringAfter('/').matches(Regex("[A-Za-z0-9_.$]+"))
    }
