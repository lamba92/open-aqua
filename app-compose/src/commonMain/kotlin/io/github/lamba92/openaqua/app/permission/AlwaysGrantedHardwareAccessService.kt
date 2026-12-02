package io.github.lamba92.openaqua.app.permission

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object AlwaysGrantedHardwareAccessService : HardwareAccessService {
    override val state: StateFlow<HardwareAccessState> =
        MutableStateFlow(HardwareAccessState.Granted)

    override fun requestAccess() {}
}
