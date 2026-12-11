package com.vinedroid.diagnostics

import com.vinedroid.domain.model.DiagnosticEntry
import com.vinedroid.domain.model.DiagnosticLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DiagnosticLogger(
    private val maxEntries: Int = 500,
    private val logFile: File? = null
) {
    private val _entries = MutableStateFlow<List<DiagnosticEntry>>(emptyList())
    val entries: StateFlow<List<DiagnosticEntry>> = _entries.asStateFlow()

    private val lock = Any()
    private val formatter = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun info(tag: String, message: String) = log(DiagnosticLevel.INFO, tag, message)

    fun warn(tag: String, message: String) = log(DiagnosticLevel.WARN, tag, message)

    fun error(tag: String, message: String) = log(DiagnosticLevel.ERROR, tag, message)

    fun log(level: DiagnosticLevel, tag: String, message: String) {
        val now = System.currentTimeMillis()
        val entry = DiagnosticEntry(
            timestampEpochMs = now,
            level = level,
            tag = tag,
            message = message
        )
        synchronized(lock) {
            val updated = (_entries.value + entry).takeLast(maxEntries)
            _entries.value = updated
            if (logFile != null) {
                runCatching {
                    logFile.parentFile?.mkdirs()
                    val ts = formatter.format(Date(now))
                    logFile.appendText("[$ts] [${level.name}] [$tag] $message\n")
                }
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            _entries.value = emptyList()
        }
    }

    fun exportAsText(): String {
        val snapshot = _entries.value
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        return snapshot.joinToString("\n") { entry ->
            "${sdf.format(Date(entry.timestampEpochMs))} [${entry.level}] [${entry.tag}] ${entry.message}"
        }
    }
}
