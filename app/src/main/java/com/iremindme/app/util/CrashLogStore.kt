package com.iremindme.app.util

import android.content.Context
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class CrashLogEntry(
    val timestamp: Long,
    val exceptionName: String,
    val message: String? = null,
    val threadName: String = "main",
    val stackTrace: String
)

/**
 * Local ring-buffer crash log store in app-private storage (max 20 entries).
 * Zero automatic uploads; never stores note content, keys, or tokens.
 */
object CrashLogStore {
    private const val DIR_NAME = "crash_logs"
    private const val FILE_NAME = "history.json"
    private const val MAX_ENTRIES = 20

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun historyFile(context: Context): File {
        val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
        return File(dir, FILE_NAME)
    }

    @Synchronized
    fun record(context: Context, entry: CrashLogEntry) {
        runCatching {
            val current = loadAll(context).toMutableList()
            current.add(0, entry)
            val trimmed = current.take(MAX_ENTRIES)
            historyFile(context).writeText(json.encodeToString(trimmed))
        }
    }

    @Synchronized
    fun loadAll(context: Context): List<CrashLogEntry> {
        val file = historyFile(context)
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<CrashLogEntry>>(file.readText())
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun clear(context: Context) {
        runCatching { historyFile(context).delete() }
    }
}
