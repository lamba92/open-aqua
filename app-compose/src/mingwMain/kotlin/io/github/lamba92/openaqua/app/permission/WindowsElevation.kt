@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.lamba92.openaqua.app.permission

import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.toKStringFromUtf16
import kotlinx.cinterop.value
import kotlinx.cinterop.wcstr
import platform.windows.BYTEVar
import platform.windows.CloseHandle
import platform.windows.DWORDVar
import platform.windows.ERROR_FILE_NOT_FOUND
import platform.windows.ERROR_INSUFFICIENT_BUFFER
import platform.windows.ERROR_PATH_NOT_FOUND
import platform.windows.GetCurrentDirectoryW
import platform.windows.GetCurrentProcess
import platform.windows.GetExitCodeProcess
import platform.windows.GetLastError
import platform.windows.GetModuleFileNameW
import platform.windows.GetSidIdentifierAuthority
import platform.windows.GetSidSubAuthority
import platform.windows.GetSidSubAuthorityCount
import platform.windows.GetTokenInformation
import platform.windows.HANDLE
import platform.windows.HANDLEVar
import platform.windows.INFINITE
import platform.windows.IsValidSid
import platform.windows.OpenProcessToken
import platform.windows.PSID
import platform.windows.SEE_MASK_FLAG_NO_UI
import platform.windows.SEE_MASK_NOCLOSEPROCESS
import platform.windows.SHELLEXECUTEINFOW
import platform.windows.SID
import platform.windows.SW_HIDE
import platform.windows.SW_SHOWNORMAL
import platform.windows.ShellExecuteExW
import platform.windows.TOKEN_ELEVATION
import platform.windows.TOKEN_QUERY
import platform.windows.TOKEN_USER
import platform.windows.TokenElevation
import platform.windows.TokenUser
import platform.windows.WCHARVar
import platform.windows.WaitForSingleObject

internal sealed interface WindowsCommandResult {
    data class Exited(
        val exitCode: UInt,
    ) : WindowsCommandResult

    data object ExecutableNotFound : WindowsCommandResult

    data class LaunchFailed(
        val win32Error: UInt,
    ) : WindowsCommandResult
}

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

internal fun getCurrentExecutablePath(): String? =
    memScoped {
        val exeBufferSize = 4096
        val exeBuffer = allocArray<WCHARVar>(exeBufferSize)
        val exeLength = GetModuleFileNameW(null, exeBuffer, exeBufferSize.toUInt())
        if (exeLength == 0u || exeLength >= exeBufferSize.toUInt()) {
            null
        } else {
            exeBuffer.toKStringFromUtf16()
        }
    }

internal fun getCurrentUserSidString(): String? =
    memScoped {
        val tokenHandle = alloc<HANDLEVar>()
        if (OpenProcessToken(GetCurrentProcess(), TOKEN_QUERY.toUInt(), tokenHandle.ptr) == 0) {
            return@memScoped null
        }
        try {
            val requiredBytes = alloc<DWORDVar>()
            GetTokenInformation(
                TokenHandle = tokenHandle.value,
                TokenInformationClass = TokenUser,
                TokenInformation = null,
                TokenInformationLength = 0u,
                ReturnLength = requiredBytes.ptr,
            )
            if (GetLastError() != ERROR_INSUFFICIENT_BUFFER.toUInt() || requiredBytes.value == 0u) {
                return@memScoped null
            }
            val buffer = allocArray<BYTEVar>(requiredBytes.value.toInt())
            val success =
                GetTokenInformation(
                    TokenHandle = tokenHandle.value,
                    TokenInformationClass = TokenUser,
                    TokenInformation = buffer,
                    TokenInformationLength = requiredBytes.value,
                    ReturnLength = requiredBytes.ptr,
                )
            if (success == 0) {
                return@memScoped null
            }
            val tokenUser = buffer.reinterpret<TOKEN_USER>()
            formatSidString(tokenUser.pointed.User.Sid)
        } finally {
            CloseHandle(tokenHandle.value)
        }
    }

private fun formatSidString(sid: PSID?): String? {
    if (sid == null || IsValidSid(sid) == 0) return null
    val sidStruct = sid.reinterpret<SID>().pointed
    val revision = sidStruct.Revision.toUInt()
    val authorityPtr = GetSidIdentifierAuthority(sid) ?: return null
    val subAuthorityCountPtr = GetSidSubAuthorityCount(sid) ?: return null
    val subAuthorityCount = subAuthorityCountPtr.pointed.value.toInt()
    val authorityBytes = authorityPtr.pointed.Value
    val authorityValue: ULong =
        (0 until 6).fold(0uL) { acc, i ->
            (acc shl 8) or authorityBytes[i].toULong()
        }
    val formattedAuthority =
        if (authorityBytes[0].toInt() == 0 && authorityBytes[1].toInt() == 0) {
            authorityValue.toString()
        } else {
            "0x${authorityValue.toString(16)}"
        }
    return buildString {
        append("S-")
        append(revision)
        append('-')
        append(formattedAuthority)
        for (i in 0 until subAuthorityCount) {
            val subAuthority = GetSidSubAuthority(sid, i.toUInt()) ?: return null
            append('-')
            append(subAuthority.pointed.value)
        }
    }
}

internal fun relaunchElevated(args: Array<String>): Boolean =
    memScoped {
        val executablePath = getCurrentExecutablePath() ?: return@memScoped false

        val cwdBufferSize = 4096
        val cwdBuffer = allocArray<WCHARVar>(cwdBufferSize)
        val cwdLength = GetCurrentDirectoryW(cwdBufferSize.toUInt(), cwdBuffer)
        val workingDir = if (cwdLength > 0u && cwdLength < cwdBufferSize.toUInt()) cwdBuffer.toKStringFromUtf16() else null

        val launched =
            shellExecute(
                file = executablePath,
                args = args.toList(),
                verb = "runas",
                workingDir = workingDir,
                nShow = SW_SHOWNORMAL,
                mask = 0u,
            )
        launched != null
    }

internal fun runHiddenCommand(
    executable: String,
    args: List<String>,
): WindowsCommandResult {
    val handle =
        shellExecute(
            file = executable,
            args = args,
            verb = null,
            workingDir = null,
            nShow = SW_HIDE,
            mask = (SEE_MASK_NOCLOSEPROCESS or SEE_MASK_FLAG_NO_UI).toUInt(),
        )
    if (handle == null) {
        return when (val error = GetLastError()) {
            ERROR_FILE_NOT_FOUND.toUInt(),
            ERROR_PATH_NOT_FOUND.toUInt(),
            -> WindowsCommandResult.ExecutableNotFound

            else -> WindowsCommandResult.LaunchFailed(error)
        }
    }

    return memScoped {
        try {
            WaitForSingleObject(handle, INFINITE)
            val exitCode = alloc<DWORDVar>()
            if (GetExitCodeProcess(handle, exitCode.ptr) == 0) {
                WindowsCommandResult.LaunchFailed(GetLastError())
            } else {
                WindowsCommandResult.Exited(exitCode.value)
            }
        } finally {
            CloseHandle(handle)
        }
    }
}

private fun shellExecute(
    file: String,
    args: List<String>,
    verb: String?,
    workingDir: String?,
    nShow: Int,
    mask: UInt,
): HANDLE? =
    memScoped {
        val parameters =
            if (args.isEmpty()) {
                null
            } else {
                args.joinToString(" ", transform = ::quoteWindowsArgument)
            }

        val info = alloc<SHELLEXECUTEINFOW>()
        info.cbSize = sizeOf<SHELLEXECUTEINFOW>().toUInt()
        info.fMask = mask
        info.hwnd = null
        info.lpVerb = verb?.wcstr?.ptr
        info.lpFile = file.wcstr.ptr
        info.lpParameters = parameters?.wcstr?.ptr
        info.lpDirectory = workingDir?.wcstr?.ptr
        info.nShow = nShow

        if (ShellExecuteExW(info.ptr) == 0) null else info.hProcess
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
