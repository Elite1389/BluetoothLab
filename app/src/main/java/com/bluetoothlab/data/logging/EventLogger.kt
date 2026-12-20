package com.bluetoothlab.data.logging

import com.bluetoothlab.core.utilities.formatTime
import com.bluetoothlab.domain.model.LogEvent
import com.bluetoothlab.domain.model.Severity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

/** Records events that actually happened (callbacks, user actions, state changes). Thread-safe. */
class EventLogger {
    private val counter = AtomicLong(0)
    private val _events = MutableStateFlow<List<LogEvent>>(emptyList())
    val events: StateFlow<List<LogEvent>> = _events.asStateFlow()

    fun log(category: String, message: String, severity: Severity = Severity.INFO) {
        val e = LogEvent(counter.incrementAndGet(), System.currentTimeMillis(), category, message, severity)
        _events.update { (it + e).takeLast(MAX_EVENTS) }
    }

    fun clear() { _events.value = emptyList() }

    fun exportText(): String = _events.value.joinToString("\n") {
        "[${formatTime(it.timestampMs)}] ${it.severity.name} ${it.category} ${it.message}"
    }

    private companion object { const val MAX_EVENTS = 500 }
}
