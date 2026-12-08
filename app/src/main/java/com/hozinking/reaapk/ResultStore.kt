package com.hozinking.reaapk

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Saves rea run outputs under the app's private files dir.
 * Files: results/<yyyyMMdd-HHmmss>-<task>.txt — never leaves the phone
 * unless the user shares them.
 */
object ResultStore {

    fun save(resultsDir: File, taskId: String, targetName: String?, output: String): File {
        resultsDir.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val safeTask = taskId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val safeTarget = targetName
            ?.substringAfterLast('/')
            ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
            ?.take(40)
            ?.ifBlank { null }
        val name = buildString {
            append(stamp).append('-').append(safeTask)
            if (safeTarget != null) append('-').append(safeTarget)
            append(".txt")
        }
        val file = File(resultsDir, name)
        file.writeText(output)
        return file
    }

    fun list(resultsDir: File): List<File> {
        if (!resultsDir.exists()) return emptyList()
        return resultsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".txt") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }
}
