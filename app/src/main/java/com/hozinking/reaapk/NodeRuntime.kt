package com.hozinking.reaapk

import android.content.Context
import android.util.Log
import java.io.File

/**
 * Runs the embedded rea-agents CLI (7.0.0) on the Termux arm64 Node.js
 * runtime (26.14.0).
 *
 * Layout in assets (generated at CI time, NOT committed):
 *   assets/node/bin/node, assets/node/lib/   (Termux Node closure)
 *   assets/rea/                                  (pruned rea-agents bundle:
 *     package.json, scripts/rea.mjs, dist/, node_modules/ pruned,
 *     skills/, assets/, bridge/, mcp.json — see vendor-rea.sh)
 *
 * Everything is copied to the app's files dir on first use, because assets
 * cannot be executed in place. First-run extraction is large (~270 MB)
 * and takes a few minutes on a phone; progress is reported per file.
 *
 * Node runs as one child process per task; stdout is streamed line by
 * line to the caller. LD_LIBRARY_PATH points at the bundled libs (the
 * binary's RUNPATH is the Termux prefix, which does not exist on the
 * phone — LD_LIBRARY_PATH is searched first). HOME is set to a private
 * dir so rea's config stays inside the app.
 */
class NodeRuntime(private val context: Context) {

    companion object {
        private const val TAG = "NodeRuntime"
        private const val VERSION_FILE = "runtime/version.txt"
        private const val RUNTIME_VERSION = "node-26.14.0-rea-7.0.0-1"
    }

    private val runtimeDir: File get() = File(context.filesDir, "runtime")
    private val nodeBin: File get() = File(runtimeDir, "bin/node")
    private val reaScript: File get() = File(runtimeDir, "rea/scripts/rea.mjs")
    private val homeDir: File get() = File(runtimeDir, "home")

    val isReady: Boolean
        get() {
            val vf = File(context.filesDir, VERSION_FILE)
            return nodeBin.exists() && reaScript.exists() &&
                vf.exists() && vf.readText().trim() == RUNTIME_VERSION
        }

    /** Copies the runtime out of assets when missing or outdated. */
    @Throws(Exception::class)
    fun ensureRuntime(onProgress: (String) -> Unit = {}) {
        if (isReady) return
        onProgress("menyiapkan runtime (ekstrak Node + rea, sekali saja)…")
        runtimeDir.deleteRecursively()
        val binDir = File(runtimeDir, "bin").apply { mkdirs() }
        val libDir = File(runtimeDir, "lib").apply { mkdirs() }
        homeDir.mkdirs()
        var count = 0
        copyAsset("node/bin/node", File(binDir, "node"))
        count++
        context.assets.list("node/lib")?.forEach { name ->
            copyAsset("node/lib/$name", File(libDir, name))
            count++
        }
        onProgress("runtime node tersalin ($count file), lanjut ekstrak rea…")
        copyAssetTree("rea", File(runtimeDir, "rea")) { n ->
            count = n
            if (n % 200 == 0) onProgress("mengekstrak rea… ($n file)")
        }
        nodeBin.setExecutable(true, false)
        val vf = File(context.filesDir, VERSION_FILE)
        vf.parentFile?.mkdirs()
        vf.writeText(RUNTIME_VERSION)
        Log.i(TAG, "runtime extracted to $runtimeDir ($count files)")
    }

    private fun copyAsset(assetPath: String, dest: File) {
        dest.parentFile?.mkdirs()
        context.assets.open(assetPath).use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        }
    }

    /** Recursively copies an asset subtree. AssetManager.list() returns an
     *  empty array for files, which is how files are distinguished here. */
    private fun copyAssetTree(assetPath: String, dest: File, onCount: (Int) -> Unit) {
        var count = 0
        fun walk(path: String, out: File) {
            val children = context.assets.list(path)
            if (children.isNullOrEmpty()) {
                copyAsset(path, out)
                count++
                onCount(count)
            } else {
                out.mkdirs()
                for (child in children) walk("$path/$child", File(out, child))
            }
        }
        walk(assetPath, dest)
    }

    /**
     * Runs `rea <args>` once and streams stdout lines to [onLine] (called
     * on a background thread). Returns the process exit code. Throws on
     * spawn failure or timeout. [extraEnv] carries provider settings from
     * the app's Settings screen (stored locally on the phone only).
     */
    @Throws(Exception::class)
    fun runRea(
        args: List<String>,
        extraEnv: Map<String, String>,
        timeoutMs: Long,
        onLine: (String) -> Unit,
    ): Int {
        ensureRuntime()
        if (!nodeBin.exists() || !reaScript.exists()) {
            throw IllegalStateException("runtime belum siap (node/rea hilang)")
        }
        val cmd = listOf(nodeBin.absolutePath, reaScript.absolutePath) + args
        val pb = ProcessBuilder(cmd)
        val env = pb.environment()
        env["LD_LIBRARY_PATH"] = File(runtimeDir, "lib").absolutePath
        env["HOME"] = homeDir.absolutePath
        env["TMPDIR"] = context.cacheDir.absolutePath
        env["REA_NO_COLOR"] = "1"
        for ((k, v) in extraEnv) {
            if (v.isNotBlank()) env[k] = v
        }
        pb.redirectErrorStream(true)
        val process = pb.start()

        val readerThread = Thread {
            try {
                process.inputStream.bufferedReader().forEachLine { line ->
                    onLine(line)
                }
            } catch (_: Exception) {
            }
        }.apply { isDaemon = true; start() }

        val finished = process.waitFor(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
        if (!finished) {
            process.destroyForcibly()
            throw IllegalStateException("rea timeout (${timeoutMs / 1000} dtk)")
        }
        readerThread.join(2000)
        return process.exitValue()
    }
}
