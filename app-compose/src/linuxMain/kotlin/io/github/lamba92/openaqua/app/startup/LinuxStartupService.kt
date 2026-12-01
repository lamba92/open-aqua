@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.lamba92.openaqua.app.startup

import co.touchlab.kermit.Logger
import io.github.lamba92.openaqua.app.coroutine.CoroutineScopeProvider
import io.github.lamba92.openaqua.app.coroutine.getScope
import io.github.lamba92.openaqua.kotlinx.io.atomicWriteText
import io.github.lamba92.openaqua.kotlinx.io.createDirectories
import io.github.lamba92.openaqua.kotlinx.io.deleteIfExists
import io.github.lamba92.openaqua.kotlinx.io.exists
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.set
import kotlinx.cinterop.toKString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.files.Path
import platform.posix.getenv
import platform.posix.readlink

internal class LinuxStartupService(
    scopeProvider: CoroutineScopeProvider,
    private val logger: Logger,
    private val desktopFileProvider: () -> Path = ::defaultLinuxAutostartFilePath,
    private val executablePathProvider: () -> String? = ::resolveLinuxExecutablePath,
) : StartupService {
    private val scope = scopeProvider.getScope()
    private val mutex = Mutex()

    override val state: StateFlow<StartupState>
        field = MutableStateFlow<StartupState>(StartupState.Loading)

    init {
        scope.launch {
            refreshState()
        }
    }

    override fun setStartup(
        enabled: Boolean,
        minimized: Boolean,
    ): Job =
        scope.launch {
            mutex.withLock {
                state.update { current ->
                    when (current) {
                        StartupState.Loading -> StartupState.Ready(isEnabled = false, isBusy = true)
                        is StartupState.Ready -> current.copy(isBusy = true, error = null)
                    }
                }
                val error =
                    withContext(Dispatchers.IO) {
                        if (enabled) {
                            writeAutostartEntry(minimized)
                        } else {
                            removeAutostartEntry()
                        }
                    }
                val isRegistered =
                    withContext(Dispatchers.IO) {
                        desktopFileProvider().exists()
                    }
                state.value =
                    StartupState.Ready(
                        isEnabled = isRegistered,
                        isBusy = false,
                        error = error,
                    )
            }
        }

    private suspend fun refreshState() {
        mutex.withLock {
            val isRegistered =
                withContext(Dispatchers.IO) {
                    desktopFileProvider().exists()
                }
            state.value =
                StartupState.Ready(
                    isEnabled = isRegistered,
                    isBusy = false,
                    error = null,
                )
        }
    }

    private fun writeAutostartEntry(minimized: Boolean): StartupError? {
        val executablePath = executablePathProvider()
        if (executablePath.isNullOrBlank()) {
            logger.e { "Failed to resolve executable path for Linux autostart entry" }
            return StartupError.UpdateFailed
        }
        val desktopFile = desktopFileProvider()
        return try {
            desktopFile.parent?.createDirectories()
            desktopFile.atomicWriteText(
                buildLinuxAutostartDesktopEntry(
                    executablePath = executablePath,
                    minimized = minimized,
                ),
            )
            logger.i { "Wrote Linux autostart entry at ${desktopFile.name} (minimized=$minimized)" }
            null
        } catch (e: Exception) {
            logger.e(e) { "Failed to write Linux autostart entry" }
            StartupError.UpdateFailed
        }
    }

    private fun removeAutostartEntry(): StartupError? {
        val desktopFile = desktopFileProvider()
        if (!desktopFile.exists()) {
            return null
        }
        return if (desktopFile.deleteIfExists()) {
            logger.i { "Removed Linux autostart entry" }
            null
        } else {
            logger.w { "Failed to remove Linux autostart entry" }
            StartupError.UpdateFailed
        }
    }
}

internal fun defaultLinuxAutostartFilePath(): Path {
    val home = getenv("HOME")?.toKString() ?: "."
    val xdgConfig = getenv("XDG_CONFIG_HOME")?.toKString()?.takeIf { it.isNotBlank() }
    val configRoot = if (xdgConfig != null) Path(xdgConfig) else Path(home, ".config")
    return Path(configRoot, "autostart", "open-aqua.desktop")
}

internal fun resolveLinuxExecutablePath(): String? {
    val appImagePath = getenv("APPIMAGE")?.toKString()?.takeIf { it.isNotBlank() && Path(it).exists() }
    if (appImagePath != null) {
        return appImagePath
    }
    return memScoped {
        val bufSize = 4096
        val buf = allocArray<ByteVar>(bufSize)
        val len = readlink("/proc/self/exe", buf, (bufSize - 1).convert()).toInt()
        if (len <= 0 || len >= bufSize) {
            null
        } else {
            buf[len] = 0
            buf.toKString()
        }
    }
}

internal fun buildLinuxAutostartDesktopEntry(
    executablePath: String,
    minimized: Boolean,
): String {
    val quotedExecutable = quoteDesktopExecArg(executablePath)
    val execLine = if (minimized) "$quotedExecutable $STARTUP_MINIMIZED_ARG" else quotedExecutable
    return """
        [Desktop Entry]
        Type=Application
        Name=Open Aqua
        Comment=Thermal management and telemetry suite for Aquacomputer devices
        Exec=$execLine
        Icon=io.github.lamba92.openaqua
        Terminal=false
        Categories=Settings;HardwareSettings;System;
        X-GNOME-Autostart-enabled=true
        """.trimIndent() + "\n"
}

private fun quoteDesktopExecArg(arg: String): String {
    val escaped =
        buildString(arg.length) {
            for (ch in arg) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '$' -> append("\\$")
                    '`' -> append("\\`")
                    else -> append(ch)
                }
            }
        }
    return "\"$escaped\""
}
