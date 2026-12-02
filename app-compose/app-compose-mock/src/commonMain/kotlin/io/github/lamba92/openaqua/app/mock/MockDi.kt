package io.github.lamba92.openaqua.app.mock

import io.github.lamba92.openaqua.app.permission.AlwaysGrantedHardwareAccessService
import io.github.lamba92.openaqua.app.permission.HardwareAccessService
import io.github.lamba92.openaqua.app.startup.StartupService
import io.github.lamba92.openaqua.app.startup.StartupState
import io.github.lamba92.openaqua.engine.device.hardware.RawHidDeviceTransport
import io.github.lamba92.openaqua.engine.host.hardware.HostHardwareController
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.kodein.di.DI
import org.kodein.di.bindSingleton

private object MockStartupService : StartupService {
    override val state: StateFlow<StartupState>
        field = MutableStateFlow<StartupState>(StartupState.Ready(isEnabled = false))

    override fun setStartup(
        enabled: Boolean,
        minimized: Boolean,
    ): Job {
        state.value = StartupState.Ready(isEnabled = enabled)
        return Job().apply { complete() }
    }
}

val mockEngineModule =
    DI.Module("mockEngineModule") {
        bindSingleton<RawHidDeviceTransport>(overrides = true) { MockRawHidDeviceTransport }
        bindSingleton<HostHardwareController>(overrides = true) { MockHostHardwareController }
        bindSingleton<HardwareAccessService>(overrides = true) { AlwaysGrantedHardwareAccessService }
        bindSingleton<StartupService>(overrides = true) { MockStartupService }
    }
