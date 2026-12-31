package com.ihernux.a55opti.engine

import com.ihernux.a55opti.collector.DexoptOutput
import org.junit.Assert.*
import org.junit.Test

class DexoptOutputTest {
    private val single = """[org.example.one]
  path: /data/app/org.example.one/base.apk
    arm64: [status=verify] [reason=first-boot] [primary-abi]
  known secondary dex files:
    path: /data/user/0/org.example.one/plugin.dex
      arm64: [status=speed] [reason=cmdline] [primary-abi]"""
    private val full = "Dexopt state:\n" + single.prependIndent("  ")

    @Test fun interruptedSnapshotIsNeverAccepted() {
        val partial = full + "\n*** SERVICE 'package' DUMP TIMEOUT (10000ms) EXPIRED ***"
        assertTrue(DexoptOutput.filterDexopt(partial, null).startsWith("ERR:"))
    }

    @Test fun fullAndSingleCommandsReturnTheSamePrimaryFilter() {
        val bulk = DexoptParser.parse(DexoptOutput.filterDexopt(full, null))
        val one = DexoptParser.parse(DexoptOutput.filterDexopt(single, "org.example.one"))
        assertEquals(bulk, one)
        assertEquals(ArtFilter.VERIFY, one.getValue("org.example.one").basePrimaryStatus)
        assertEquals(1, one.getValue("org.example.one").entries.size)
        assertEquals("", DexoptOutput.filterDexopt(single, "org.example.other"))
    }

    @Test fun matchPrivateDeviceSnapshotIfProvided() {
        val dump = System.getenv("A55_FULL_DEXOPT") ?: return
        val packages = java.io.File(requireNotNull(System.getenv("A55_PACKAGES"))).readLines().toSet()
        val records = DexoptParser.parse(DexoptOutput.filterDexopt(java.io.File(dump).readText(), null))
        assertTrue(records.keys.containsAll(packages))
        val counts = packages.groupingBy { records.getValue(it).basePrimaryStatus }.eachCount()
        println("A55 packages=${packages.size} records=${records.size} filters=$counts")
        assertTrue(counts.getOrDefault(ArtFilter.VERIFY, 0) > 0)
    }
}
