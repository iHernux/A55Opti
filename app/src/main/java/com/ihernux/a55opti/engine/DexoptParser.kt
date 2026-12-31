package com.ihernux.a55opti.engine

object DexoptParser {
    // Yalniz 2 bosluk girintili, bosluksuz gecerli paket adlari; "[location is ...]" satirlarini atlar.
    private val PACKAGE_HEADER_RE = Regex("^  \\[([a-zA-Z0-9_.]+)]\\s*$")
    private val PATH_RE = Regex("^\\s*path:\\s*(.+)\\s*$")
    private val ABI_LINE_RE = Regex("^\\s*([a-zA-Z0-9_.-]+):\\s*(.*)$")
    private val STATUS_RE = Regex("\\[status=([^\\]]+)]")
    private val REASON_RE = Regex("\\[reason=([^\\]]+)]")

    fun parse(rawDump: String): Map<String, PackageArtRecord> {
        if (rawDump.isBlank()) return emptyMap()

        val collected = linkedMapOf<String, MutableList<DexoptEntry>>()
        var currentPkg: String? = null
        var currentPath = ""
        var seenDexoptHeader = false

        for (line in rawDump.lineSequence()) {
            if (line.startsWith("Dexopt state:")) {
                seenDexoptHeader = true
                continue
            }
            if (seenDexoptHeader && line.startsWith("Compiler stats:")) {
                break
            }

            val pkgMatch = PACKAGE_HEADER_RE.matchEntire(line)
            if (pkgMatch != null) {
                currentPkg = pkgMatch.groupValues[1].trim()
                currentPath = ""
                collected.getOrPut(currentPkg) { mutableListOf() }
                continue
            }

            val pkg = currentPkg ?: continue

            val pathMatch = PATH_RE.matchEntire(line)
            if (pathMatch != null) {
                currentPath = pathMatch.groupValues[1].trim()
                continue
            }

            val statusMatch = STATUS_RE.find(line) ?: continue
            val abiMatch = ABI_LINE_RE.matchEntire(line) ?: continue
            val abi = abiMatch.groupValues[1].trim()
            val rest = abiMatch.groupValues[2]
            val rawStatus = statusMatch.groupValues[1].trim()
            val reason = REASON_RE.find(rest)?.groupValues?.get(1)?.trim().orEmpty()
            val isPrimaryAbi = rest.contains("[primary-abi]")
            val fileName = currentPath.substringAfterLast('/')
            val isBaseApk = fileName.isNotEmpty() &&
                !fileName.startsWith("split_") &&
                fileName.endsWith(".apk", ignoreCase = true)

            collected.getOrPut(pkg) { mutableListOf() }.add(
                DexoptEntry(
                    path = currentPath,
                    isBaseApk = isBaseApk,
                    abi = abi,
                    status = ArtFilter.parse(rawStatus),
                    rawStatus = rawStatus,
                    reason = reason,
                    isPrimaryAbi = isPrimaryAbi
                )
            )
        }

        return collected.mapValues { (pkg, entries) ->
            val primaryBase = entries.firstOrNull { it.isBaseApk && it.isPrimaryAbi }
                ?: entries.firstOrNull { it.isPrimaryAbi }
                ?: entries.firstOrNull { it.isBaseApk }
                ?: entries.firstOrNull()

            val hasVerifySplit = entries.any { !it.isBaseApk && it.status == ArtFilter.VERIFY }
            PackageArtRecord(
                packageName = pkg,
                basePrimaryStatus = primaryBase?.status ?: ArtFilter.MISSING,
                basePrimaryReason = primaryBase?.reason.orEmpty(),
                hasVerifySplit = hasVerifySplit,
                entries = entries
            )
        }
    }
}
