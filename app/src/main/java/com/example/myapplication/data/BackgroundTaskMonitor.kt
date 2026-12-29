// FIX: Zentralen BackgroundTaskMonitor mit Live-Fortschrittsbalken für E-Mail-Abfrage, OCR/PDF-Import, Sync, Rückruf-Check und alle Hintergrund-Tasks integriert.
package com.example.myapplication.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BackgroundTaskState(
    val isRunning: Boolean = false,
    val title: String = "",
    val detail: String = "",
    val progress: Float? = null,
    val isSuccess: Boolean = false
)

object BackgroundTaskMonitor {
    private val _state = MutableStateFlow(BackgroundTaskState())
    val state: StateFlow<BackgroundTaskState> = _state.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.Default)
    private var autoDismissJob: Job? = null

    fun updateTask(title: String, detail: String = "", progress: Float? = null) {
        autoDismissJob?.cancel()
        _state.update {
            BackgroundTaskState(
                isRunning = true,
                title = title,
                detail = detail,
                progress = progress,
                isSuccess = false
            )
        }
    }

    fun finishTask(successMessage: String) {
        autoDismissJob?.cancel()
        _state.update {
            BackgroundTaskState(
                isRunning = true,
                title = successMessage,
                detail = "",
                progress = 1.0f,
                isSuccess = true
            )
        }
        autoDismissJob = scope.launch {
            delay(2000L)
            _state.update {
                it.copy(isRunning = false)
            }
        }
    }

    fun hide() {
        autoDismissJob?.cancel()
        _state.update { BackgroundTaskState(isRunning = false) }
    }
}
