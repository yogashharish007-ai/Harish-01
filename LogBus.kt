package com.memorypuzzle.autosolver.util

import com.memorypuzzle.autosolver.model.LogCategory
import com.memorypuzzle.autosolver.model.LogEntry
import com.memorypuzzle.autosolver.model.SolverSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object LogBus {
    private const val MAX_ENTRIES = 200
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    private val _snapshot = MutableStateFlow(SolverSnapshot())
    val snapshot: StateFlow<SolverSnapshot> = _snapshot.asStateFlow()

    fun emit(category: LogCategory, message: String) {
        val entry = LogEntry(
            timestamp = timeFormat.format(Date()),
            category = category,
            message = message
        )
        val updated = (_logs.value + entry).takeLast(MAX_ENTRIES)
        _logs.value = updated
    }

    fun updateSnapshot(snapshot: SolverSnapshot) {
        _snapshot.value = snapshot
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }
}
