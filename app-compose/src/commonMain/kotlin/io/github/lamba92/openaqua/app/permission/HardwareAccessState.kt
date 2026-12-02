package io.github.lamba92.openaqua.app.permission

sealed interface HardwareAccessState {
    data object Initializing : HardwareAccessState

    data object Granted : HardwareAccessState

    sealed interface Denied : HardwareAccessState {
        data object LinuxUdevRulesMissing : Denied

        data class WindowsPawnIoMissing(
            val error: WindowsPawnIoInstallError? = null,
        ) : Denied
    }

    sealed interface Requesting : HardwareAccessState {
        data object LinuxUdevRules : Requesting

        data object WindowsPawnIo : Requesting
    }
}

sealed interface WindowsPawnIoInstallError {
    data object WingetNotFound : WindowsPawnIoInstallError

    data object RebootRequired : WindowsPawnIoInstallError

    data object InstallFailed : WindowsPawnIoInstallError
}
