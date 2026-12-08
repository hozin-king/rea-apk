package com.hozinking.reaapk

// Uji unit JVM untuk logika murni (tanpa perangkat Android).
// Dijalankan lewat test/run-tests.sh. Bukan bagian APK.

private var passed = 0
private var failed = 0

private fun check(name: String, cond: Boolean, detail: String = "") {
    if (cond) {
        passed++
        println("PASS: $name")
    } else {
        failed++
        println("FAIL: $name $detail")
    }
}

private fun checkEq(name: String, expected: Any?, actual: Any?) =
    check(name, expected == actual, "(diharapkan=$expected, dapat=$actual)")

fun main() {
    val workDir = "/tmp/rea-work"

    // 1. ReaTasks: argumen tiap tugas.
    checkEq("doctor args", listOf("doctor"), ReaTask.byId("doctor")!!.buildArgs(null, workDir))
    checkEq("capabilities args", listOf("capabilities"), ReaTask.byId("capabilities")!!.buildArgs(null, workDir))
    checkEq("config args", listOf("config"), ReaTask.byId("config")!!.buildArgs(null, workDir))
    checkEq("analyze args", listOf("analyze", "/tmp/a.apk"), ReaTask.byId("analyze")!!.buildArgs("/tmp/a.apk", workDir))
    checkEq("decode args", listOf("decode-android-resources", "/tmp/a.apk"), ReaTask.byId("decode-resources")!!.buildArgs("/tmp/a.apk", workDir))
    check("task tak dikenal null", ReaTask.byId("tidak-ada") == null)

    // Tugas butuh target -> null tanpa target.
    check("analyze tanpa target null", ReaTask.byId("analyze")!!.buildArgs(null, workDir) == null)
    check("extract tanpa target null", ReaTask.byId("extract")!!.buildArgs(null, workDir) == null)
    check("doctor tanpa target jalan", ReaTask.byId("doctor")!!.buildArgs(null, workDir) != null)

    // extract: target + output-root + evidence_output.
    val ext = ReaTask.byId("extract")!!.buildArgs("/sdcard/Download/app.apk", workDir)!!
    checkEq("extract cmd", "extract-artifact", ext[0])
    checkEq("extract target", "/sdcard/Download/app.apk", ext[1])
    check("extract punya output-root", ext.contains("--output-root"))
    check("extract punya evidence_output", ext.contains("--evidence_output"))
    check("extract output di workDir", ext[ext.indexOf("--output-root") + 1].startsWith("$workDir/extract/"))
    check("extract evidence .json", ext[ext.indexOf("--evidence_output") + 1].endsWith(".json"))

    // 2. Ketersediaan tugas di Android (hasil verifikasi 2026-12-08).
    check("doctor tersedia di android", ReaTask.byId("doctor")!!.availableOnAndroid)
    check("capabilities tersedia di android", ReaTask.byId("capabilities")!!.availableOnAndroid)
    check("extract tersedia di android", ReaTask.byId("extract")!!.availableOnAndroid)
    check("config tersedia di android", ReaTask.byId("config")!!.availableOnAndroid)
    check("analyze TIDAK tersedia di android", !ReaTask.byId("analyze")!!.availableOnAndroid)
    check("decode TIDAK tersedia di android", !ReaTask.byId("decode-resources")!!.availableOnAndroid)

    // 3. Nama file.
    checkEq("basename", "app.apk", ReaTask.FileNameOf("/sdcard/Download/app.apk"))
    checkEq("basename tanpa dir", "x.dex", ReaTask.FileNameOf("x.dex"))
    checkEq("sanitize", "app_apk", ReaTask.sanitizeFileName("app apk"))
    checkEq("sanitize kosong", "target", ReaTask.sanitizeFileName("///"))
    check("sanitize panjang dibatasi", ReaTask.sanitizeFileName("a".repeat(200)).length <= 80)

    // 4. ProviderStatus: hanya rea bawaan yang tersedia di Android.
    checkEq("jumlah provider", 9, ProviderStatus.ALL.size)
    checkEq("provider tersedia", listOf("rea-builtin"), ProviderStatus.available().map { it.id })
    val unavail = ProviderStatus.unavailable().map { it.id }
    check("ghidra tidak tersedia", "ghidra" in unavail)
    check("hopper tidak tersedia", "hopper" in unavail)
    check("ida tidak tersedia", "ida" in unavail)
    check("jadx tidak tersedia", "jadx" in unavail)
    check("apktool tidak tersedia", "apktool" in unavail)
    check("frida tidak tersedia", "frida" in unavail)
    check("statusText ada OK dan X", ProviderStatus.statusText().contains("[OK]") && ProviderStatus.statusText().contains("[X]"))
    check("jadx punya env var", ProviderStatus.ALL.first { it.id == "jadx" }.envVar == "REA_JADX_MCP_JAR")

    // 5. OutputParser.
    val okOut = "summary:\n  evidence_id: ev_abc123\n  subject:\n    name: app.apk\n"
    checkEq("evidenceId", "ev_abc123", OutputParser.evidenceId(okOut))
    checkEq("evidenceId tak ada", null, OutputParser.evidenceId("tidak ada id di sini"))
    val failOut = "error: Analysis failed\ncode: capability_unavailable\ncategory: unsupported_provider\n"
    checkEq("errorCode", "capability_unavailable", OutputParser.errorCode(failOut))
    check("isFailure true", OutputParser.isFailure(failOut))
    check("isFailure false untuk ok", !OutputParser.isFailure(okOut))
    check("providerUnavailable capability", OutputParser.isProviderUnavailable(failOut))
    check("providerUnavailable provider_unavailable",
        OutputParser.isProviderUnavailable("error: Analysis failed\ncode: provider_unavailable\n"))
    check("providerUnavailable false untuk ok", !OutputParser.isProviderUnavailable(okOut))
    val long = (1..200).joinToString("\n") { "baris $it" }
    val prev = OutputParser.preview(long, 120)
    check("preview dipotong", prev.lines().size < 200 && prev.contains("baris lagi"))
    checkEq("preview pendek utuh", "a\nb", OutputParser.preview("a\nb", 120))
    checkEq("lineKind ERROR", "ERROR", OutputParser.lineKind("error: Analysis failed"))
    checkEq("lineKind INFO", "INFO", OutputParser.lineKind("summary:"))
    checkEq("lineKind WARN", "WARN", OutputParser.lineKind("warning: hati-hati"))

    // 6. ResultStore: nama file aman + round-trip.
    val dir = java.io.File("/tmp/rea-apk-test-results").apply { deleteRecursively(); mkdirs() }
    val saved = ResultStore.save(dir, "extract", "/sdcard/Download/app.apk", "isi hasil")
    check("result tersimpan", saved.exists())
    checkEq("result isi", "isi hasil", saved.readText())
    check("result nama aman", !saved.name.contains("/"))
    check("result terdaftar", ResultStore.list(dir).size == 1)
    dir.deleteRecursively()

    println("---")
    println("lolos=$passed gagal=$failed")
    if (failed > 0) kotlin.system.exitProcess(1)
}
