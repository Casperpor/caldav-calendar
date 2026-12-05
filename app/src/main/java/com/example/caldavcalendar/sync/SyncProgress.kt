package com.example.caldavcalendar.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SyncProgressUi(
    val running: Boolean = false,
    val phase: String = "",
    val total: Int = 0,
    val done: Int = 0,
    val message: String = ""
) {
    val fraction: Float
        get() = if (total <= 0) 0f else (done.toFloat() / total).coerceIn(0f, 1f)
}

/** Единый источник прогресса синхронизации для UI. */
object SyncProgress {
    private val _state = MutableStateFlow(SyncProgressUi())
    val state: StateFlow<SyncProgressUi> = _state.asStateFlow()

    fun start(phase: String) {
        _state.value = SyncProgressUi(running = true, phase = phase)
    }

    fun setTotal(total: Int) {
        _state.value = _state.value.copy(total = total)
    }

    fun advance(done: Int) {
        _state.value = _state.value.copy(done = done)
    }

    fun finish(message: String) {
        _state.value = _state.value.copy(running = false, message = message)
    }

    fun fail(message: String) {
        _state.value = _state.value.copy(running = false, message = message)
    }
}