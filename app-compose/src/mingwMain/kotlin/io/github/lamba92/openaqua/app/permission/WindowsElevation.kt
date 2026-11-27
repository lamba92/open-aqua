@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.lamba92.openaqua.app.permission

import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.toKStringFromUtf16
import kotlinx.cinterop.value
import kotlinx.cinterop.wcstr
import platform.windows.CloseHandle
import platform.windows.DWORDVar
import platform.windows.GetCurrentDirectoryW
import platform.windows.GetCurrentProcess
import platform.windows.GetModuleFileNameW
import platform.windows.GetTokenInformation
import platform.windows.HANDLEVar
import platform.windows.OpenProcessToken
import platform.windows.SHELLEXECUTEINFOW
import platform.windows.SW_SHOWNORMAL
import platform.windows.ShellExecuteExW
import platform.windows.TOKEN_ELEVATION
import platform.windows.TOKEN_QUERY
import platform.windows.TokenElevation
import platform.windows.WCHARVar

internal fun isProcessElevated(): Boolean =
    memScoped {
        val tokenHandle = alloc<HANDLEVar>()
        if (OpenProcessToken(GetCurrentProcess(), TOKEN_QUERY.toUInt(), tokenHandle.ptr) == 0) {
            return@memScoped false
        }
        try {
            val elevation = alloc<TOKEN_ELEVATION>()
            val returnLength = alloc<DWORDVar>()
            val success =
                GetTokenInformation(
                    TokenHandle = tokenHandle.value,
                    TokenInformationClass = TokenElevation,
                    TokenInformation = elevation.ptr,
                    TokenInformationLength = sizeOf<TOKEN_ELEVATION>().toUInt(),
                    ReturnLength = returnLength.ptr,
                )
            success != 0 && elevation.TokenIsElevated != 0u
        } finally {
            CloseHandle(tokenHandle.value)
        }
    }

internal fun relaunchElevated(args: Array<String>): Boolean =
    memScoped {
        val exeBufferSize = 4096
        val exeBuffer = allocArray<WCHARVar>(exeBufferSize)
        val exeLength = GetModuleFileNameW(null, exeBuffer, exeBufferSize.toUInt())
        if (exeLength == 0u || exeLength >= exeBufferSize.toUInt()) {
            return@memScoped false
        }
        val executablePath = exeBuffer.toKStringFromUtf16()

        val cwdBufferSize = 4096
        val cwdBuffer = allocArray<WCHARVar>(cwdBufferSize)
        val cwdLength = GetCurrentDirectoryW(cwdBufferSize.toUInt(), cwdBuffer)
        val workingDir = if (cwdLength > 0u && cwdLength < cwdBufferSize.toUInt()) cwdBuffer else null

        val parameters =
            if (args.isEmpty()) {
                null
            } else {
                args.joinToString(" ", transform = ::quoteWindowsArgument)
            }

        val info = alloc<SHELLEXECUTEINFOW>()
        info.cbSize = sizeOf<SHELLEXECUTEINFOW>().toUInt()
        info.fMask = 0u
        info.hwnd = null
        info.lpVerb = "runas".wcstr.ptr
        info.lpFile = executablePath.wcstr.ptr
        info.lpParameters = parameters?.wcstr?.ptr
        info.lpDirectory = workingDir
        info.nShow = SW_SHOWNORMAL

        ShellExecuteExW(info.ptr) != 0
    }

private fun quoteWindowsArgument(arg: String): String {
    if (arg.isEmpty()) return "\"\""
    if (arg.none { it == ' ' || it == '\t' || it == '"' }) return arg
    return buildString {
        append('"')
        var backslashes = 0
        for (ch in arg) {
            when (ch) {
                '\\' -> {
                    backslashes++
                }

                '"' -> {
                    repeat(backslashes * 2 + 1) { append('\\') }
                    append('"')
                    backslashes = 0
                }

                else -> {
                    repeat(backslashes) { append('\\') }
                    append(ch)
                    backslashes = 0
                }
            }
        }
        repeat(backslashes * 2) { append('\\') }
        append('"')
    }
}
