package com.ihernux.a55opti.engine

import org.json.JSONArray
import org.json.JSONObject

/**
 * Harici olarak yürütülen A-B-A ölçüm sonuçlarını salt okunur olarak içe aktarmak için
 * sıfır bağımlılıklı JSON ayrıştırıcısı.
 */
object MeasurementJsonParser {
    fun parse(jsonText: String): MeasurementRunInput {
        val root = JSONObject(jsonText)
        val pkg = root.getString("packageName").trim()
        require(pkg.isNotEmpty()) { AppLocale.t("packageName boş olamaz.", "packageName cannot be empty.") }

        val timeoutBefore = if (root.isNull("screenTimeoutBeforeMs")) null else root.optLong("screenTimeoutBeforeMs")
        val timeoutTest = if (root.isNull("screenTimeoutTestMs")) null else root.optLong("screenTimeoutTestMs")
        val timeoutRestored = if (root.isNull("screenTimeoutRestoredMs")) null else root.optLong("screenTimeoutRestoredMs")

        return MeasurementRunInput(
            packageName = pkg,
            recordedAtMs = root.optLong("recordedAtMs", System.currentTimeMillis()),
            versionCode = root.optLong("versionCode", 0L),
            lastUpdateTimeMs = root.optLong("lastUpdateTimeMs", 0L),
            screenTimeoutBeforeMs = timeoutBefore,
            screenTimeoutTestMs = timeoutTest,
            screenTimeoutRestoredMs = timeoutRestored,
            returnedToPriorApp = root.optBoolean("returnedToPriorApp", false),
            baselineA1 = parsePhase(root.getJSONObject("baselineA1"), "A1"),
            treatmentB = parsePhase(root.getJSONObject("treatmentB"), "B"),
            controlA2 = if (root.optBoolean("observation", false))
                MeasurementPhase("Unavailable", ArtFilter.MISSING, null, null, emptyList())
                else parsePhase(root.getJSONObject("controlA2"), "A2"),
            observation = root.optBoolean("observation", false)
        )
    }

    private fun parsePhase(obj: JSONObject, defaultName: String): MeasurementPhase {
        val target = ArtFilter.parse(obj.optString("targetFilter", ""))
        val actualRaw = if (obj.isNull("actualFilterAfter")) null else obj.optString("actualFilterAfter", "")
        val actual = if (actualRaw.isNullOrBlank()) null else ArtFilter.parse(actualRaw)
        return MeasurementPhase(
            name = obj.optString("name", defaultName),
            targetFilter = target,
            actualFilterAfter = actual,
            actualReasonAfter = if (obj.isNull("actualReasonAfter")) null else obj.optString("actualReasonAfter"),
            launchTimesMs = parseLongArray(obj.optJSONArray("launchTimesMs")),
            fullLoadTimesMs = parseLongArray(obj.optJSONArray("fullLoadTimesMs")),
            warmupAlreadyExcluded = obj.optBoolean("warmupAlreadyExcluded", false)
        )
    }

    private fun parseLongArray(arr: JSONArray?): List<Long> {
        if (arr == null) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                add(arr.getLong(i))
            }
        }
    }

    fun sampleTemplateJson(): String = """
        {
          "packageName": "${AppLocale.t("ornek.paket.adi", "com.example.app")}",
          "versionCode": 1,
          "screenTimeoutBeforeMs": 30000,
          "screenTimeoutTestMs": 600000,
          "screenTimeoutRestoredMs": 30000,
          "returnedToPriorApp": true,
          "baselineA1": {
            "targetFilter": "verify",
            "actualFilterAfter": "verify",
            "actualReasonAfter": "vdex-dm",
            "launchTimesMs": [900, 740, 750, 760, 755, 745, 740, 750, 760, 755, 745]
          },
          "treatmentB": {
            "targetFilter": "speed-profile",
            "actualFilterAfter": "speed-profile",
            "actualReasonAfter": "cmdline",
            "launchTimesMs": [780, 620, 635, 630, 640, 625, 620, 635, 630, 640, 625]
          },
          "controlA2": {
            "targetFilter": "verify",
            "actualFilterAfter": "verify",
            "actualReasonAfter": "cmdline",
            "launchTimesMs": [880, 745, 760, 752, 748, 755, 745, 760, 752, 748, 755]
          }
        }
    """.trimIndent()
}
