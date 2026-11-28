package io.github.lamba92.openaqua.app.feature.permission

import io.github.lamba92.openaqua.app.permission.HardwareAccessState

data class PermissionState(
    val permissionState: HardwareAccessState = HardwareAccessState.Initializing,
)

sealed interface PermissionEvent {
    data object RequestPermissions : PermissionEvent
}

sealed interface PermissionEffect
