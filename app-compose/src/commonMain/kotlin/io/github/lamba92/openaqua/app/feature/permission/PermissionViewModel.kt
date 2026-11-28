package io.github.lamba92.openaqua.app.feature.permission

import io.github.lamba92.openaqua.app.coroutine.CoroutineScopeProvider
import io.github.lamba92.openaqua.app.coroutine.LoggingScope
import io.github.lamba92.openaqua.app.coroutine.getScope
import io.github.lamba92.openaqua.app.mvi.MVIViewModel
import io.github.lamba92.openaqua.app.mvi.viewModelLogger
import io.github.lamba92.openaqua.app.permission.HardwareAccessService
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PermissionViewModel(
    private val hardwareAccessService: HardwareAccessService,
    scopeProvider: CoroutineScopeProvider,
) : MVIViewModel<PermissionState, PermissionEvent, PermissionEffect> {
    override val viewModelScope: LoggingScope = scopeProvider.getScope()

    override val state: StateFlow<PermissionState>
        field = MutableStateFlow(PermissionState())

    override val effects: SharedFlow<PermissionEffect>
        field = MutableSharedFlow()

    init {
        hardwareAccessService
            .state
            .onEach { accessState ->
                state.update { it.copy(permissionState = accessState) }
            }.launchIn(viewModelScope)
    }

    override fun onEvent(event: PermissionEvent): Job =
        viewModelScope.launch {
            when (event) {
                PermissionEvent.RequestPermissions -> requestAccess()
            }
        }

    private fun requestAccess() {
        viewModelLogger.i { "Requesting hardware access" }
        hardwareAccessService.requestAccess()
    }
}
