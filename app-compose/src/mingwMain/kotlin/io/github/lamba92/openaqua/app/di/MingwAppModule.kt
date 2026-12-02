package io.github.lamba92.openaqua.app.di

import co.touchlab.kermit.Logger
import io.github.lamba92.openaqua.app.permission.HardwareAccessService
import io.github.lamba92.openaqua.app.permission.WindowsHardwareAccessService
import io.github.lamba92.openaqua.app.startup.StartupService
import io.github.lamba92.openaqua.app.startup.WindowsStartupService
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
        bindSingleton<StartupService> {
            WindowsStartupService(
                scopeProvider = instance(),
                baseAppDataDir = instance(),
                logger = instance<Logger>().withTag("WindowsStartupService"),
            )
        }
    }

actual val platformAppModule: DI.Module = mingwAppModule
