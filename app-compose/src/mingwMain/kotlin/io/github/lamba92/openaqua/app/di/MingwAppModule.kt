package io.github.lamba92.openaqua.app.di

import co.touchlab.kermit.Logger
import io.github.lamba92.openaqua.app.permission.HardwareAccessService
import io.github.lamba92.openaqua.app.permission.WindowsHardwareAccessService
import org.kodein.di.DI
import org.kodein.di.bindSingleton
import org.kodein.di.instance

val mingwAppModule =
    DI.Module("mingwAppModule") {
        bindSingleton<HardwareAccessService> {
            WindowsHardwareAccessService(
                scopeProvider = instance(),
                logger = instance<Logger>().withTag("WindowsHardwareAccessService"),
            )
        }
    }

actual val platformAppModule: DI.Module = mingwAppModule
