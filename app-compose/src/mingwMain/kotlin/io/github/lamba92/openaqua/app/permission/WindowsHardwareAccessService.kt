@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlin.concurrent.atomics.ExperimentalAtomicApi::class)

package io.github.lamba92.openaqua.app.permission

import co.touchlab.kermit.Logger
import io.github.lamba92.openaqua.app.coroutine.CoroutineScopeProvider
import io.github.lamba92.openaqua.app.coroutine.getScope
import io.github.lamba92.openaqua.model.every
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.toKStringFromUtf16
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.windows.CloseServiceHandle
import platform.windows.DWORDVar
import platform.windows.ERROR_ALREADY_EXISTS
import platform.windows.ERROR_MORE_DATA
import platform.windows.ERROR_SUCCESS
import platform.windows.ERROR_SUCCESS_REBOOT_REQUIRED
import platform.windows.HKEYVar
import platform.windows.HKEY_LOCAL_MACHINE
import platform.windows.KEY_READ
import platform.windows.OpenSCManagerW
import platform.windows.OpenServiceW
import platform.windows.REG_EXPAND_SZ
import platform.windows.REG_SZ
import platform.windows.RegCloseKey
import platform.windows.RegOpenKeyExW
import platform.windows.RegQueryValueExW
import platform.windows.SC_MANAGER_CONNECT
import platform.windows.SERVICE_QUERY_STATUS
import platform.windows.WCHARVar
import kotlin.concurrent.atomics.AtomicReference
import kotlin.time.Duration.Companion.seconds

private const val PAWNIO_UNINSTALL_REG_KEY = "SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\PawnIO"
private const val PAWNIO_SERVICE_NAME = "PawnIO"
private const val WINGET_ALREADY_INSTALLED_EXIT_CODE = 0x8A15002Bu
private val WINGET_INSTALL_ARGS =
    listOf(
        "install",
        "--id",
        "namazso.PawnIO",
        "--exact",
        "--silent",
        "--accept-package-agreements",
        "--accept-source-agreements",
    )

class WindowsHardwareAccessService(
    scopeProvider: CoroutineScopeProvider,
    private val logger: Logger,
) : HardwareAccessService {
    private val scope = scopeProvider.getScope()
    private val lastError = AtomicReference<WindowsPawnIoInstallError?>(null)

    override val state: StateFlow<HardwareAccessState>
        field = MutableStateFlow<HardwareAccessState>(HardwareAccessState.Initializing)

    init {
        scope.every(2.seconds) {
            checkAccessInternal()
        }
    }

    private fun checkAccessInternal(force: Boolean = false) {
        val installed = isPawnIoInstalled()
        state.update { current ->
            if (!force && current is HardwareAccessState.Requesting) {
                return@update current
            }
            val newState =
                if (installed) {
                    lastError.store(null)
                    HardwareAccessState.Granted
                } else {
                    HardwareAccessState.Denied.WindowsPawnIoMissing(error = lastError.load())
                }
            if (current != newState) {
                logger.i { "Windows hardware access state changed from $current to $newState" }
            }
            newState
        }
    }

    override fun requestAccess() {
        var transitioned = false
        state.update { current ->
            if (current is HardwareAccessState.Denied.WindowsPawnIoMissing) {
                transitioned = true
                HardwareAccessState.Requesting.WindowsPawnIo
            } else {
                current
            }
        }
        if (!transitioned) return
        lastError.store(null)
        scope.launch {
            var error: WindowsPawnIoInstallError? = null
            try {
                logger.i { "Attempting PawnIO driver installation via winget" }
                error =
                    withContext(Dispatchers.IO) {
                        installPawnIoViaWinget()
                    }
            } finally {
                lastError.store(error)
                checkAccessInternal(force = true)
            }
        }
    }

    private fun installPawnIoViaWinget(): WindowsPawnIoInstallError? =
        when (val result = runHiddenCommand("winget.exe", WINGET_INSTALL_ARGS)) {
            WindowsCommandResult.ExecutableNotFound -> {
                logger.w { "winget.exe was not found on PATH" }
                WindowsPawnIoInstallError.WingetNotFound
            }

            is WindowsCommandResult.LaunchFailed -> {
                logger.w { "Failed to launch winget.exe (Win32 error ${result.win32Error})" }
                WindowsPawnIoInstallError.InstallFailed
            }

            is WindowsCommandResult.Exited -> {
                when (result.exitCode) {
                    0u,
                    ERROR_ALREADY_EXISTS.toUInt(),
                    WINGET_ALREADY_INSTALLED_EXIT_CODE,
                    -> {
                        logger.i { "winget finished installing PawnIO (exitCode=${result.exitCode})" }
                        null
                    }

                    ERROR_SUCCESS_REBOOT_REQUIRED.toUInt() -> {
                        logger.w { "PawnIO installation reported reboot required (3010)" }
                        WindowsPawnIoInstallError.RebootRequired
                    }

                    else -> {
                        logger.w { "winget exited with code 0x${result.exitCode.toString(16)}" }
                        WindowsPawnIoInstallError.InstallFailed
                    }
                }
            }
        }

    private fun isPawnIoInstalled(): Boolean = hasPawnIoRegistryEntry() && hasPawnIoKernelService()

    private fun hasPawnIoRegistryEntry(): Boolean =
        memScoped {
            val hKey = alloc<HKEYVar>()
            val openResult =
                RegOpenKeyExW(
                    hKey = HKEY_LOCAL_MACHINE,
                    lpSubKey = PAWNIO_UNINSTALL_REG_KEY,
                    ulOptions = 0u,
                    samDesired = KEY_READ.toUInt(),
                    phkResult = hKey.ptr,
                )
            if (openResult != ERROR_SUCCESS) {
                return@memScoped false
            }
            try {
                val valueType = alloc<DWORDVar>()
                val bufferChars = 256
                val dataBuffer = allocArray<WCHARVar>(bufferChars)
                val dataSizeBytes = alloc<DWORDVar>()
                dataSizeBytes.value = (bufferChars * 2).toUInt()
                val queryResult =
                    RegQueryValueExW(
                        hKey = hKey.value,
                        lpValueName = "DisplayVersion",
                        lpReserved = null,
                        lpType = valueType.ptr,
                        lpData = dataBuffer.reinterpret(),
                        lpcbData = dataSizeBytes.ptr,
                    )
                if (queryResult != ERROR_SUCCESS && queryResult != ERROR_MORE_DATA) {
                    return@memScoped false
                }
                val isStringType = valueType.value == REG_SZ.toUInt() || valueType.value == REG_EXPAND_SZ.toUInt()
                isStringType && dataBuffer.toKStringFromUtf16().isNotBlank()
            } finally {
                RegCloseKey(hKey.value)
            }
        }

    private fun hasPawnIoKernelService(): Boolean {
        val scm = OpenSCManagerW(null, null, SC_MANAGER_CONNECT.toUInt()) ?: return false
        return try {
            val service = OpenServiceW(scm, PAWNIO_SERVICE_NAME, SERVICE_QUERY_STATUS.toUInt()) ?: return false
            CloseServiceHandle(service)
            true
        } finally {
            CloseServiceHandle(scm)
        }
    }
}
