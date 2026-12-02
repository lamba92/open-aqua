package io.github.lamba92.openaqua.app.di

import co.touchlab.kermit.Logger
import io.github.lamba92.openaqua.app.permission.HardwareAccessService
import io.github.lamba92.openaqua.app.permission.LinuxHardwareAccessService
import io.github.lamba92.openaqua.app.startup.LinuxStartupService
import io.github.lamba92.openaqua.app.startup.StartupService
import org.kodein.di.DI
import org.kodein.di.bindSingleton
import org.kodein.di.instance

val linuxAppModule =
    DI.Module("linuxAppModule") {
        bindSingleton<HardwareAccessService> {
            LinuxHardwareAccessService(
                scopeProvider = instance(),
                logger = instance<Logger>().withTag("LinuxHardwareAccessService"),
            )
        }
        bindSingleton<StartupService> {
            LinuxStartupService(
                scopeProvider = instance(),
                logger = instance<Logger>().withTag("LinuxStartupService"),
            )
        }
    }

actual val platformAppModule: DI.Module = linuxAppModule
