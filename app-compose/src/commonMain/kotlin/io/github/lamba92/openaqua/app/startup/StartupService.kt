package io.github.lamba92.openaqua.app.startup

import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow

const val STARTUP_MINIMIZED_ARG = "--minimized"

sealed interface StartupError {
    data object UpdateFailed : StartupError
}

sealed interface StartupState {
    data object Loading : StartupState

    data class Ready(
        val isEnabled: Boolean,
        val isMinimized: Boolean = false,
        val isBusy: Boolean = false,
        val error: StartupError? = null,
    ) : StartupState
}

interface StartupService {
    val state: StateFlow<StartupState>

    fun setStartup(
        enabled: Boolean,
        minimized: Boolean,
    ): Job
}
