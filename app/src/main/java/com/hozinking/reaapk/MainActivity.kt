package com.hozinking.reaapk

import android.app.AlertDialog
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.text.method.ScrollingMovementMethod
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var nodeRuntime: NodeRuntime
    private var targetFile: File? = null
    private var targetName: String? = null
    private var currentTask: ReaTask = ReaTask.ALL[0]
    private val outputBuilder = StringBuilder()

    @Volatile private var busy = false
    @Volatile private var currentProcess: Process? = null

    private val pickTarget = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { onTargetPicked(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        nodeRuntime = NodeRuntime(this)

        findViewById<TextView>(R.id.tvLog).movementMethod = ScrollingMovementMethod()
        findViewById<TextView>(R.id.tvResult).movementMethod = ScrollingMovementMethod()

        val spinner = findViewById<Spinner>(R.id.spTask)
        spinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            ReaTask.ALL.map { it.label },
        )
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, pos: Int, id: Long) {
                currentTask = ReaTask.ALL[pos]
                updateTaskNote()
            }
            override fun onNothingSelected(parent: AdapterView<*>) {}
        }

        findViewById<Button>(R.id.btnPickTarget).setOnClickListener { pickTarget.launch("*/*") }
        findViewById<Button>(R.id.btnRun).setOnClickListener { runTask() }
        findViewById<Button>(R.id.btnStop).setOnClickListener {
            currentProcess?.destroyForcibly()
            appendLog("Berhenti diminta user…")
        }
        findViewById<Button>(R.id.btnSave).setOnClickListener { saveResult() }
        findViewById<Button>(R.id.btnClearLog).setOnClickListener {
            outputBuilder.clear()
            findViewById<TextView>(R.id.tvLog).text = ""
            findViewById<TextView>(R.id.tvResult).text = ""
        }
        findViewById<Button>(R.id.btnProviders).setOnClickListener { showProviders() }
        findViewById<Button>(R.id.btnSettings).setOnClickListener { showSettings() }

        updateTaskNote()
        Thread {
            runOnUiThread {
                findViewById<TextView>(R.id.tvRuntimeStatus).text =
                    if (nodeRuntime.isReady) "Runtime: siap (Node 26.14.0 + rea 7.0.0)"
                    else "Runtime: belum diekstrak — akan disiapkan saat pertama jalan (sekali saja, beberapa menit)"
            }
        }.start()
    }

    private fun updateTaskNote() {
        val note = currentTask.description + "\n" + currentTask.androidNote +
            if (!currentTask.availableOnAndroid) "\n" + getString(R.string.task_unavailable_note) else ""
        findViewById<TextView>(R.id.tvTaskNote).text = note
    }

    private fun onTargetPicked(uri: Uri) {
        try {
            val name = contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) c.getString(idx) else null
                } else null
            } ?: "target"
            val dir = File(cacheDir, "picked").apply { mkdirs() }
            val out = File(dir, File(name).name)
            contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            }
            targetFile = out
            targetName = name
            findViewById<TextView>(R.id.tvTarget).text =
                "Target: $name (${formatSize(out.length())})"
            appendLog("Target dipilih: $name")
        } catch (e: Exception) {
            Toast.makeText(this, "Gagal membaca file: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun runTask() {
        if (busy) {
            Toast.makeText(this, R.string.busy, Toast.LENGTH_SHORT).show()
            return
        }
        val workDir = File(filesDir, "rea-work").apply { mkdirs() }
        val args = currentTask.buildArgs(targetFile?.absolutePath, workDir.absolutePath)
        if (args == null) {
            Toast.makeText(this, R.string.no_target, Toast.LENGTH_LONG).show()
            return
        }
        busy = true
        outputBuilder.clear()
        runOnUiThread {
            findViewById<TextView>(R.id.tvLog).text = ""
            findViewById<TextView>(R.id.tvResult).text = ""
            findViewById<TextView>(R.id.tvRuntimeStatus).text = getString(R.string.runtime_preparing)
        }
        appendLog("$ rea ${args.joinToString(" ")}")
        val extraEnv = loadProviderEnv()
        Thread {
            try {
                nodeRuntime.ensureRuntime { msg ->
                    runOnUiThread { findViewById<TextView>(R.id.tvRuntimeStatus).text = msg }
                }
                runOnUiThread {
                    findViewById<TextView>(R.id.tvRuntimeStatus).text = getString(R.string.runtime_ready)
                }
                val exit = nodeRuntime.runRea(args, extraEnv, 600_000) { line ->
                    appendLog(line)
                }
                runOnUiThread {
                    val output = outputBuilder.toString()
                    findViewById<TextView>(R.id.tvResult).text = OutputParser.preview(output)
                    val ev = OutputParser.evidenceId(output)
                    if (ev != null) appendLog("Evidence ID: $ev")
                    if (OutputParser.isProviderUnavailable(output)) {
                        appendLog("—\nTugas ini butuh provider analisis (Ghidra/Hopper/IDA/jadx) yang tidak tersedia di Android. Itu batas rea di HP, bukan crash aplikasi.")
                    }
                    appendLog("Selesai, exit code $exit.")
                    if (exit != 0 && !OutputParser.isFailure(output)) {
                        appendLog("rea keluar dengan kode $exit tanpa blok error yang dikenal.")
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { appendLog("GAGAL: ${e.message}") }
            } finally {
                busy = false
            }
        }.start()
    }

    private fun saveResult() {
        val output = outputBuilder.toString()
        if (output.isBlank()) {
            Toast.makeText(this, "Belum ada hasil untuk disimpan.", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val file = ResultStore.save(
                File(filesDir, "results"),
                currentTask.id,
                targetName,
                output,
            )
            Toast.makeText(this, getString(R.string.saved_to, file.absolutePath), Toast.LENGTH_LONG).show()
            appendLog("Hasil disimpan: ${file.absolutePath}")
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.save_failed, e.message), Toast.LENGTH_LONG).show()
        }
    }

    private fun showProviders() {
        AlertDialog.Builder(this)
            .setTitle("Status provider di Android")
            .setMessage(ProviderStatus.statusText())
            .setPositiveButton(R.string.close, null)
            .show()
    }

    /**
     * Provider settings. Stored in SharedPreferences on the phone only,
     * never committed to the repo. Honest note in the dialog: desktop and
     * Java providers cannot run on Android, so these values only matter
     * if a provider ever becomes available on-device.
     */
    private fun showSettings() {
        val prefs = getSharedPreferences("rea_provider_env", Context.MODE_PRIVATE)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 16)
        }
        val note = TextView(this).apply {
            text = "Pengaturan provider rea (disimpan lokal di HP saja).\n" +
                "Jujur: provider desktop (Ghidra/Hopper/IDA) dan Java (jadx/apktool) " +
                "tidak bisa jalan di Android, jadi isian ini belum berguna di HP — " +
                "disimpan untuk kalau suatu saat ada provider yang bisa jalan di perangkat."
            textSize = 13f
        }
        layout.addView(note)
        val keys = listOf(
            "REA_JADX_MCP_JAR" to "JAR jadx-headless-mcp (butuh Java)",
            "REA_APKTOOL_COMMAND" to "Perintah apktool (butuh Java)",
            "GHIDRA_INSTALL_DIR" to "Direktori Ghidra 12.x",
            "HOPPER_LAUNCHER_PATH" to "Launcher Hopper",
            "REA_IDA_MCP_CONFIG" to "Registrasi IDA MCP (JSON)",
            "REA_KUNA_COMMAND" to "Perintah kuna",
        )
        val fields = mutableMapOf<String, EditText>()
        for ((key, hint) in keys) {
            val label = TextView(this).apply { text = key; textSize = 13f }
            val field = EditText(this).apply {
                setText(prefs.getString(key, "") ?: "")
                this.hint = hint
                textSize = 13f
            }
            layout.addView(label)
            layout.addView(field)
            fields[key] = field
        }
        AlertDialog.Builder(this)
            .setTitle("Pengaturan provider")
            .setView(layout)
            .setPositiveButton("Simpan") { _, _ ->
                val ed = prefs.edit()
                for ((key, field) in fields) ed.putString(key, field.text.toString().trim())
                ed.apply()
                Toast.makeText(this, "Pengaturan disimpan di HP.", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun loadProviderEnv(): Map<String, String> {
        val prefs = getSharedPreferences("rea_provider_env", Context.MODE_PRIVATE)
        val keys = listOf(
            "REA_JADX_MCP_JAR", "REA_APKTOOL_COMMAND", "GHIDRA_INSTALL_DIR",
            "HOPPER_LAUNCHER_PATH", "REA_IDA_MCP_CONFIG", "REA_KUNA_COMMAND",
        )
        return keys.associateWith { prefs.getString(it, "") ?: "" }
            .filterValues { it.isNotBlank() }
    }

    private fun appendLog(line: String) {
        outputBuilder.append(line).append("\n")
        runOnUiThread {
            val tv = findViewById<TextView>(R.id.tvLog)
            tv.append(line + "\n")
            val scroll = tv.layout?.getLineTop(tv.lineCount) ?: 0
            if (scroll > tv.height) tv.scrollTo(0, scroll - tv.height)
        }
    }

    private fun formatSize(bytes: Long): String = when {
        bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / 1048576.0)
        bytes >= 1024 -> "%.1f KB".format(bytes / 1024.0)
        else -> "$bytes byte"
    }
}
