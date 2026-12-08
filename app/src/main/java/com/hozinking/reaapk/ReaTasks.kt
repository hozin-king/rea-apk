package com.hozinking.reaapk

/**
 * Task definitions for the rea CLI exposed in the app UI.
 *
 * rea is an agent-driven, local-only reverse-engineering CLI. It does NOT
 * call an LLM itself — the reasoning agent is the caller. That is why there
 * is no LLM API key anywhere in this app: rea needs none. What it needs
 * are analysis providers (Ghidra / Hopper / IDA / jadx / apktool), and on
 * Android those are unavailable — see ProviderStatus.
 *
 * [availableOnAndroid] is the honest verdict for each task, verified on
 * 2026-12-08 against rea-agents 7.0.0 with zero providers configured:
 * `doctor`, `capabilities` and `extract-artifact` run; `analyze` and
 * `decode-android-resources` fail inside rea with a provider error.
 */
data class ReaTask(
    val id: String,
    val label: String,
    val description: String,
    val needsTarget: Boolean,
    val availableOnAndroid: Boolean,
    val androidNote: String,
) {
    /**
     * Builds the exact rea CLI argv for this task. [target] is the absolute
     * path of the picked file (required when [needsTarget]); [workDir] is
     * the app work directory used for extract output and Evidence files.
     * Returns null when required input is missing.
     */
    fun buildArgs(target: String?, workDir: String): List<String>? {
        if (needsTarget && target.isNullOrBlank()) return null
        return when (id) {
            "doctor" -> listOf("doctor")
            "capabilities" -> listOf("capabilities")
            "config" -> listOf("config")
            "extract" -> {
                val out = "$workDir/extract/${sanitizeFileName(FileNameOf(target!!))}"
                val ev = "$workDir/evidence/extract-${System.currentTimeMillis()}.json"
                listOf(
                    "extract-artifact", target,
                    "--output-root", out,
                    "--evidence_output", ev,
                )
            }
            "analyze" -> listOf("analyze", target!!)
            "decode-resources" -> listOf("decode-android-resources", target!!)
            else -> null
        }
    }

    companion object {
        val ALL: List<ReaTask> = listOf(
            ReaTask(
                id = "doctor",
                label = "Doctor — cek kesiapan rea",
                description = "rea doctor: cek Node, host, dan provider apa saja yang terpasang.",
                needsTarget = false,
                availableOnAndroid = true,
                androidNote = "Jalan di Android. Provider akan dilaporkan tidak tersedia.",
            ),
            ReaTask(
                id = "capabilities",
                label = "Capabilities — daftar kemampuan provider",
                description = "rea capabilities: kemampuan tiap provider dan efek sampingnya.",
                needsTarget = false,
                availableOnAndroid = true,
                androidNote = "Jalan di Android.",
            ),
            ReaTask(
                id = "extract",
                label = "Extract artifact — bongkar isi file",
                description = "rea extract-artifact: ekstrak isi APK/ZIP/dll dengan aman + Evidence JSON.",
                needsTarget = true,
                availableOnAndroid = true,
                androidNote = "Jalan di Android, tanpa provider. Untuk APK: keluar classes.dex, AndroidManifest.xml (biner), res, resources.arsc.",
            ),
            ReaTask(
                id = "analyze",
                label = "Analyze — ringkasan analisis",
                description = "rea analyze: ringkasan inventory binary dari target.",
                needsTarget = true,
                availableOnAndroid = false,
                androidNote = "Butuh provider (Ghidra/Hopper/IDA/Kuna/jadx). Tidak ada satu pun yang bisa jalan di Android — rea akan menolak dengan pesan provider_unavailable.",
            ),
            ReaTask(
                id = "decode-resources",
                label = "Decode Android resources",
                description = "rea decode-android-resources: decode manifest & resource APK via apktool.",
                needsTarget = true,
                availableOnAndroid = false,
                androidNote = "Butuh apktool + Java. JDK Termux ~213 MB terpasang dan tidak layak di-bundle ke APK — ditandai tidak tersedia.",
            ),
            ReaTask(
                id = "config",
                label = "Config — lihat pengaturan provider",
                description = "rea config: tampilkan pengaturan provider yang tersimpan.",
                needsTarget = false,
                availableOnAndroid = true,
                androidNote = "Jalan di Android. Pengaturan disimpan lokal di HP.",
            ),
        )

        fun byId(id: String): ReaTask? = ALL.firstOrNull { it.id == id }

        /** Basename of a path, without directories. */
        fun FileNameOf(path: String): String = path.substringAfterLast('/')

        /** Makes a string safe to use as a single path segment. */
        fun sanitizeFileName(name: String): String {
            val clean = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                .trim('_', '.')
            return clean.ifBlank { "target" }.take(80)
        }
    }
}
