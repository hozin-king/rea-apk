package com.hozinking.reaapk

/**
 * Pure parsing of rea CLI output (YAML-ish text on stdout).
 * No Android APIs — unit-tested on the JVM.
 */
object OutputParser {

    /** Extracts the `evidence_id: <id>` value from rea output, if present. */
    fun evidenceId(output: String): String? {
        val m = Regex("(?m)^\\s*evidence_id:\\s*(\\S+)\\s*$").find(output)
        return m?.groupValues?.getOrNull(1)
    }

    /** Extracts the `code: <code>` error code from a rea failure block. */
    fun errorCode(output: String): String? {
        val m = Regex("(?m)^code:\\s*(\\S+)\\s*$").find(output)
        return m?.groupValues?.getOrNull(1)
    }

    /** True when the output looks like a rea failure block. */
    fun isFailure(output: String): Boolean =
        output.contains("error: Analysis failed") || errorCode(output) != null

    /** True when the failure is the provider-missing case (the honest
     *  on-Android outcome for analyze/decode tasks). */
    fun isProviderUnavailable(output: String): Boolean {
        val code = errorCode(output) ?: return false
        return code == "capability_unavailable" || code == "provider_unavailable"
    }

    /** First [maxLines] lines of output, for the result preview. */
    fun preview(output: String, maxLines: Int = 120): String {
        val lines = output.lines()
        if (lines.size <= maxLines) return output
        return lines.take(maxLines).joinToString("\n") +
            "\n… (${lines.size - maxLines} baris lagi, lihat file tersimpan)"
    }

    /** Classifies one log line for display: ERROR / WARN / INFO. */
    fun lineKind(line: String): String = when {
        line.startsWith("error:") || line.contains("code: capability_unavailable") ||
            line.contains("code: provider_unavailable") -> "ERROR"
        line.startsWith("warning:") || line.contains("WARN") -> "WARN"
        else -> "INFO"
    }
}
