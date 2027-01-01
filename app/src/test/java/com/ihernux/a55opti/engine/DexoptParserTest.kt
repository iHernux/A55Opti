package com.ihernux.a55opti.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DexoptParserTest {
    @Test fun installedProfileAndLocalCompileAreDifferent() {
        for (reason in listOf("install", "install-dm", "bg-dexopt", "cmdline", "first-boot")) {
            val raw = "Dexopt state:\n  [org.reader]\n    path: /data/app/org.reader/base.apk\n" +
                "      arm64: [status=speed-profile] [reason=$reason] [primary-abi]"
            val record = DexoptParser.parse(raw).getValue("org.reader")
            assertEquals(reason, record.basePrimaryReason)
            assertEquals(ArtFilter.SPEED_PROFILE, record.basePrimaryStatus)
            assertEquals(reason.startsWith("install"), isInstallProfile(record.basePrimaryStatus, record.basePrimaryReason))
        }
    }


    @Test
    fun parsesBaseAndSplitApksCorrectly() {
        val sample = listOf(
            "  [com.android.chrome]",
            "    path: /data/app/~~abc==/com.android.chrome-xyz==/base.apk",
            "      arm64: [status=speed-profile] [reason=first-boot] [primary-abi]",
            "    path: /data/app/~~abc==/com.android.chrome-xyz==/split_dev_ui.apk",
            "      arm64: [status=verify] [reason=first-boot] [primary-abi]",
            "  [android]",
            "  [android.auto_generated_rro_vendor__]",
            "    path: /vendor/overlay/framework-res__auto_generated_rro_vendor.apk",
            "      arm64: [status=unknown] [reason=unknown] [primary-abi]",
            "  [com.hasbro.riskbigscreen]",
            "    path: /data/app/~~r==/com.hasbro.riskbigscreen-1==/base.apk",
            "      arm64: [status=verify] [reason=vdex-dm] [primary-abi]"
        ).joinToString("\n")

        val parsed = DexoptParser.parse(sample)

        val chrome = parsed["com.android.chrome"]!!
        assertEquals(ArtFilter.SPEED_PROFILE, chrome.basePrimaryStatus)
        assertEquals("first-boot", chrome.basePrimaryReason)
        assertTrue(chrome.hasVerifySplit)
        assertEquals(2, chrome.entries.size)

        val androidPkg = parsed["android"]!!
        assertEquals(ArtFilter.MISSING, androidPkg.basePrimaryStatus)

        val rro = parsed["android.auto_generated_rro_vendor__"]!!
        assertEquals(ArtFilter.UNKNOWN, rro.basePrimaryStatus)

        val risk = parsed["com.hasbro.riskbigscreen"]!!
        assertEquals(ArtFilter.VERIFY, risk.basePrimaryStatus)
        assertEquals("vdex-dm", risk.basePrimaryReason)
        assertFalse(risk.hasVerifySplit)
    }

    @Test
    fun ignoresLocationLinesAndStopsAtCompilerStats() {
        val sample = listOf(
            "Dexopt state:",
            "  [com.android.chrome]",
            "    path: /data/app/~~abc==/com.android.chrome-xyz==/base.apk",
            "      arm64: [status=speed-profile] [reason=first-boot] [primary-abi]",
            "        [location is /data/app/~~abc==/com.android.chrome-xyz==/oat/arm64/base.odex]",
            "    path: /data/app/~~abc==/com.android.chrome-xyz==/split_chrome.apk",
            "      arm64: [status=speed-profile] [reason=first-boot] [primary-abi]",
            "        [location is /data/app/~~abc==/com.android.chrome-xyz==/oat/arm64/split_chrome.odex]",
            "    path: /data/app/~~abc==/com.android.chrome-xyz==/split_dev_ui.apk",
            "      arm64: [status=verify] [reason=first-boot] [primary-abi]",
            "        [location is /data/app/~~abc==/com.android.chrome-xyz==/oat/arm64/split_dev_ui.odex]",
            "Compiler stats:",
            "  [com.ignored.after.stats]",
            "    path: /data/app/ignored/base.apk",
            "      arm64: [status=verify] [reason=install] [primary-abi]"
        ).joinToString("\n")

        val parsed = DexoptParser.parse(sample)
        val chrome = parsed["com.android.chrome"]!!
        assertEquals(ArtFilter.SPEED_PROFILE, chrome.basePrimaryStatus)
        assertTrue(chrome.hasVerifySplit)
        assertEquals(3, chrome.entries.size)
        assertFalse(parsed.containsKey("com.ignored.after.stats"))
        assertEquals(1, parsed.size)
    }

    @Test
    fun emptyOrMalformedInputDoesNotThrow() {
        assertTrue(DexoptParser.parse("").isEmpty())
        assertTrue(DexoptParser.parse("random garbage line\nno brackets here").isEmpty())
    }
}
