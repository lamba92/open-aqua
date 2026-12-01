package io.github.lamba92.openaqua.app

import com.compose.sdl.nativeComposeApp
import io.github.lamba92.openaqua.app.di.rememberOpenAquaDI
import io.github.lamba92.openaqua.app.instance.acquireOrNotify
import io.github.lamba92.openaqua.app.platform.ensureSdlVideoInitialized
import io.github.lamba92.openaqua.app.platform.initGraphicsEnvironment
import io.github.lamba92.openaqua.app.startup.STARTUP_MINIMIZED_ARG
import org.kodein.di.DI

fun runOpenAquaApp(
    vararg overrideModules: DI.Module,
    args: Array<String> = emptyArray(),
) {
    initGraphicsEnvironment()
    acquireOrNotify()
    ensureSdlVideoInitialized()
    nativeComposeApp {
        OpenAquaApp(
            di = rememberOpenAquaDI(overrideModules = overrideModules),
            startMinimized = STARTUP_MINIMIZED_ARG in args,
        )
    }
}
