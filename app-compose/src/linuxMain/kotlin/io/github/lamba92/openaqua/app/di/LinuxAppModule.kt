package io.github.lamba92.openaqua.app.di

import co.touchlab.kermit.Logger
import io.github.lamba92.openaqua.app.permission.HardwareAccessService
import io.github.lamba92.openaqua.app.permission.LinuxHardwareAccessService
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
    }

actual val platformAppModule: DI.Module = linuxAppModule
