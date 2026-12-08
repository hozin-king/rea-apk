package com.hozinking.reaapk

/**
 * Provider availability matrix for rea on Android.
 *
 * Source of truth: `rea doctor` on rea-agents 7.0.0 (2026-12-08) plus the
 * provider docs in the rea repo (docs/providers). A provider is
 * [availableOnAndroid] only when its engine can actually run on an
 * Android phone. Everything else is listed honestly as unavailable with
 * the concrete reason — the app never pretends a provider works.
 *
 * Desktop engines (Ghidra, Hopper, IDA, JEB, Cutter, Kuna) are x86_64 /
 * macOS / Windows desktop programs. jadx and apktool need a Java runtime:
 * Termux openjdk-17 is ~213 MB installed (plus jadx-headless-mcp jar
 * 42.6 MB and apktool jar 24.6 MB) — bundling that into an APK is not
 * feasible, so both are marked unavailable. Frida needs a frida-server
 * on the target device and is out of scope for this app.
 */
data class ProviderInfo(
    val id: String,
    val name: String,
    val availableOnAndroid: Boolean,
    val reason: String,
    /** Environment variable rea reads for this provider (if any). */
    val envVar: String?,
)

object ProviderStatus {
    val ALL: List<ProviderInfo> = listOf(
        ProviderInfo(
            id = "ghidra",
            name = "Ghidra 12.x",
            availableOnAndroid = false,
            reason = "Program desktop (Linux/macOS/Windows) + butuh Java. Tidak ada build Android.",
            envVar = "GHIDRA_INSTALL_DIR",
        ),
        ProviderInfo(
            id = "hopper",
            name = "Hopper",
            availableOnAndroid = false,
            reason = "Program desktop macOS/Linux berbayar. Tidak ada build Android.",
            envVar = "HOPPER_LAUNCHER_PATH",
        ),
        ProviderInfo(
            id = "ida",
            name = "IDA Pro + IDA MCP",
            availableOnAndroid = false,
            reason = "Program desktop berbayar + registrasi MCP eksternal. Tidak ada build Android.",
            envVar = "REA_IDA_MCP_CONFIG",
        ),
        ProviderInfo(
            id = "kuna",
            name = "Kuna",
            availableOnAndroid = false,
            reason = "Binary desktop bring-your-own, tidak ada build Android.",
            envVar = "REA_KUNA_COMMAND",
        ),
        ProviderInfo(
            id = "jadx",
            name = "jadx (jadx-headless-mcp 0.8.0)",
            availableOnAndroid = false,
            reason = "Butuh Java: Termux openjdk-17 ~213 MB terpasang + jar 42,6 MB — tidak layak di-bundle ke APK.",
            envVar = "REA_JADX_MCP_JAR",
        ),
        ProviderInfo(
            id = "apktool",
            name = "apktool 2.11.1",
            availableOnAndroid = false,
            reason = "Butuh Java (lihat jadx). Decode resource APK tidak bisa jalan di HP.",
            envVar = "REA_APKTOOL_COMMAND",
        ),
        ProviderInfo(
            id = "frida",
            name = "Frida (live instrumentation)",
            availableOnAndroid = false,
            reason = "Butuh frida-server di perangkat target + root; di luar cakupan aplikasi ini.",
            envVar = null,
        ),
        ProviderInfo(
            id = "rizin",
            name = "Rizin / Cutter",
            availableOnAndroid = false,
            reason = "Tool desktop; tidak di-bundle di aplikasi ini.",
            envVar = null,
        ),
        ProviderInfo(
            id = "rea-builtin",
            name = "REA bawaan (extract, doctor, capabilities, Evidence)",
            availableOnAndroid = true,
            reason = "Logika murni di dalam rea dist (JavaScript) — jalan di Node embedded tanpa provider.",
            envVar = null,
        ),
    )

    fun available(): List<ProviderInfo> = ALL.filter { it.availableOnAndroid }
    fun unavailable(): List<ProviderInfo> = ALL.filter { !it.availableOnAndroid }

    /** One-line status text shown in the app. */
    fun statusText(): String = buildString {
        append("Provider di Android:\n")
        for (p in ALL) {
            append(if (p.availableOnAndroid) "  [OK]  " else "  [X]   ")
            append(p.name).append(" — ").append(p.reason).append("\n")
        }
    }
}
