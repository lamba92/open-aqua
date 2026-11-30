@file:OptIn(NativeRuntimeApi::class)

package io.github.lamba92.openaqua.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.window.rememberWindowState
import co.touchlab.kermit.Logger
import io.github.lamba92.openaqua.app.coroutine.CoroutineScopeProvider
import io.github.lamba92.openaqua.app.di.LocalDI
import io.github.lamba92.openaqua.app.i18n.AppLocaleProvider
import io.github.lamba92.openaqua.app.instance.ForegroundRequestService
import io.github.lamba92.openaqua.app.model.locale
import io.github.lamba92.openaqua.app.model.toPosition
import io.github.lamba92.openaqua.app.model.toSize
import io.github.lamba92.openaqua.app.model.toStoredData
import io.github.lamba92.openaqua.app.platform.ensureSdlVideoInitialized
import io.github.lamba92.openaqua.app.platform.getPlatformDisplayScale
import io.github.lamba92.openaqua.app.repository.AppDataRepository
import io.github.lamba92.openaqua.app.repository.HostFanControlService
import io.github.lamba92.openaqua.app.theme.OpenAquaThemedApp
import io.github.lamba92.openaqua.app.tray.OpenAquaTray
import io.github.lamba92.openaqua.app.window.OpenAquaWindow
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.kodein.di.DI
import org.kodein.di.instance
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi
import kotlin.time.Duration.Companion.seconds

@Composable
fun ApplicationScope.OpenAquaApp(
    di: DI,
    startMinimized: Boolean = false,
) {
    val appDataRepository by di.instance<AppDataRepository>()
    val scopeProvider by di.instance<CoroutineScopeProvider>()
    val foregroundRequestService by di.instance<ForegroundRequestService>()
    val hostFanControlService by di.instance<HostFanControlService>()
    val mainLogger by di.instance<Logger>(tag = "Main")

    val appDataState by appDataRepository.state.collectAsState()
    val storedData =
        when (val state = appDataState) {
            AppDataRepository.State.Loading -> return
            is AppDataRepository.State.Ready -> state.data
        }

    val isTrayEnabled = storedData.minimizeToTrayOnClose || startMinimized
    val shouldStartMinimized = isTrayEnabled && (startMinimized || storedData.startMinimized)
    val windowState =
        rememberWindowState(
            placement = storedData.windowState.placement,
            isMinimized = shouldStartMinimized,
            position = storedData.windowState.toPosition(),
            size = storedData.windowState.toSize(),
        )
    val isWindowVisible = !windowState.isMinimized

    fun exitGracefully() {
        appDataRepository.saveWindowStateSync(windowState.toStoredData(storedData.windowState))
        runBlocking {
            withTimeoutOrNull(2.seconds) {
                hostFanControlService.shutdown()
            }
        }
        scopeProvider.cancelAll()
        foregroundRequestService.close()
        exitApplication()
    }

    LaunchedEffect(foregroundRequestService) {
        foregroundRequestService.focusRequests.collect {
            mainLogger.i { "Focus requested by secondary instance, restoring window..." }
            windowState.isMinimized = false
        }
    }

    LaunchedEffect(windowState.isMinimized) {
        delay(2.seconds)
        if (windowState.isMinimized) {
            mainLogger.i { "Window minimized to tray, triggering garbage collection..." }
            GC.collect()
        }
    }

    if (isTrayEnabled) {
        remember {
            if (!ensureSdlVideoInitialized()) {
                mainLogger.e { "Failed to initialize SDL video subsystem for system tray" }
            }
        }
        OpenAquaTray(
            enabled = isTrayEnabled,
            onOpen = { windowState.isMinimized = false },
            onExit = {
                mainLogger.i { "Application exiting via tray menu..." }
                exitGracefully()
            },
        )
    }

    if (isWindowVisible) {
        AppLocaleProvider(storedData.language.locale) {
            OpenAquaWindow(
                state = windowState,
                onCloseRequest = {
                    if (isTrayEnabled) {
                        appDataRepository.saveWindowStateSync(windowState.toStoredData(storedData.windowState))
                        mainLogger.i { "Window close requested, hiding to tray..." }
                        windowState.isMinimized = true
                    } else {
                        mainLogger.i { "Application closing, cancelling active scopes..." }
                        exitGracefully()
                    }
                },
                storedData = storedData,
                di = di,
            ) {
                // TODO: Remove this workaround once upstream compose-desktop-native addresses
                //       HiDPI scale querying on X11/Windows in Sdl3Backend.pixelDensity (PR to compose-desktop-native).
                val currentDensity = LocalDensity.current
                val platformScale = remember { getPlatformDisplayScale() }
                val effectiveDensity =
                    remember(currentDensity.density, platformScale) {
                        if (currentDensity.density <= 1f && platformScale > 1f) {
                            Density(density = platformScale, fontScale = currentDensity.fontScale)
                        } else {
                            currentDensity
                        }
                    }
                CompositionLocalProvider(
                    LocalDI provides di,
                    LocalDensity provides effectiveDensity,
                ) {
                    OpenAquaThemedApp(storedData)
                }
            }
        }
    }
}
