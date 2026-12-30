package com.example.core.logs

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogLevel { INFO, WARN, ERROR }

data class LogEntry(
    val id: Long,
    val timestamp: String,
    val level: LogLevel,
    val tag: String,
    val message: String
)

/**
 * Canal reactivo real que sincroniza los eventos de descarga, entorno y stdout/stderr nativos
 * con el archivo latestlog.txt de la instancia y la consola visual en vivo.
 */
class LogBus {
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    private var nextId = 1L
    private var activeLogFile: File? = null

    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    @Synchronized
    fun bindFile(file: File, reset: Boolean = true) {
        file.parentFile?.mkdirs()
        if (reset) {
            file.writeText("")
            _entries.value = emptyList()
        }
        activeLogFile = file
    }

    @Synchronized
    fun log(level: LogLevel, tag: String, message: String) {
        val ts = timeFormat.format(Date())
        val entry = LogEntry(
            id = nextId++,
            timestamp = ts,
            level = level,
            tag = tag,
            message = message
        )
        _entries.update { current ->
            val updated = current + entry
            if (updated.size > 600) updated.takeLast(600) else updated
        }
        activeLogFile?.let { file ->
            runCatching {
                FileWriter(file, true).use { fw ->
                    fw.write("[$ts] [${level.name}] [$tag] $message\n")
                }
            }
        }
    }

    fun exportText(): String = _entries.value.joinToString("\n") {
        "[${it.timestamp}] [${it.level.name}] [${it.tag}] ${it.message}"
    }
}
