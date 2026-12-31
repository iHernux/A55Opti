package com.ihernux.a55opti.collector

internal object DexoptOutput {
    internal fun filterDexopt(raw: String, targetPackage: String?): String {
        if ("DUMP TIMEOUT" in raw || "DUMP FAILED" in raw) return "ERR:INCOMPLETE_DUMP"
        return buildString {
            var selected = false
            for (source in raw.lineSequence()) {
                // pm art dump starts at column zero, dumpsys indents the same structure.
                val line = if (targetPackage == null) source else "  $source"
                if (line.startsWith("Compiler stats:")) break
                val header = PKG_LINE_RE.matchEntire(line)
                if (header != null) {
                    selected = targetPackage == null || header.groupValues[1] == targetPackage
                    if (selected) appendLine(line)
                } else if (selected && (PATH_LINE_RE.matches(line) ||
                    ("[status=" in line && ABI_LINE_RE.matches(line)))) {
                    appendLine(line)
                }
            }
        }
    }
    private val PKG_LINE_RE = Regex("^  \\[([a-zA-Z0-9_.]+)]\\s*$")
    private val PATH_LINE_RE = Regex("^    path:\\s+.+$")
    private val ABI_LINE_RE = Regex("^      [a-zA-Z0-9_.-]+:.*$")
}
