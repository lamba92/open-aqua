@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.lamba92.openaqua.app.permission

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.toKStringFromUtf16
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.cinterop.wcstr
import platform.windows.BYTEVar
import platform.windows.CREATE_NO_WINDOW
import platform.windows.CloseHandle
import platform.windows.CreatePipe
import platform.windows.CreateProcessW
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
import platform.windows.HANDLE_FLAG_INHERIT
import platform.windows.INFINITE
import platform.windows.IsValidSid
import platform.windows.OpenProcessToken
import platform.windows.PROCESS_INFORMATION
import platform.windows.PSID
import platform.windows.ReadFile
import platform.windows.SECURITY_ATTRIBUTES
import platform.windows.SEE_MASK_FLAG_NO_UI
import platform.windows.SEE_MASK_NOCLOSEPROCESS
import platform.windows.SHELLEXECUTEINFOW
import platform.windows.SID
import platform.windows.STARTF_USESHOWWINDOW
import platform.windows.STARTF_USESTDHANDLES
import platform.windows.STARTUPINFOW
import platform.windows.SW_HIDE
import platform.windows.SW_SHOWNORMAL
import platform.windows.SetHandleInformation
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

internal sealed interface WindowsCommandOutputResult {
    data class Exited(
        val exitCode: UInt,
        val stdout: String,
    ) : WindowsCommandOutputResult

    data object ExecutableNotFound : WindowsCommandOutputResult

    data class LaunchFailed(
        val win32Error: UInt,
    ) : WindowsCommandOutputResult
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

internal fun runHiddenCommandCapturingStdout(
    executable: String,
    args: List<String>,
): WindowsCommandOutputResult =
    memScoped {
        val securityAttributes = alloc<SECURITY_ATTRIBUTES>()
        securityAttributes.nLength = sizeOf<SECURITY_ATTRIBUTES>().toUInt()
        securityAttributes.lpSecurityDescriptor = null
        securityAttributes.bInheritHandle = 1

        val readPipe = alloc<HANDLEVar>()
        val writePipe = alloc<HANDLEVar>()
        if (CreatePipe(readPipe.ptr, writePipe.ptr, securityAttributes.ptr, 0u) == 0) {
            return@memScoped WindowsCommandOutputResult.LaunchFailed(GetLastError())
        }

        val readHandle = readPipe.value
        val writeHandle = writePipe.value
        if (readHandle == null || writeHandle == null) {
            readHandle?.let { CloseHandle(it) }
            writeHandle?.let { CloseHandle(it) }
            return@memScoped WindowsCommandOutputResult.LaunchFailed(GetLastError())
        }

        var writeHandleClosed = false
        try {
            if (SetHandleInformation(readHandle, HANDLE_FLAG_INHERIT.toUInt(), 0u) == 0) {
                return@memScoped WindowsCommandOutputResult.LaunchFailed(GetLastError())
            }

            val startupInfo = alloc<STARTUPINFOW>()
            startupInfo.cb = sizeOf<STARTUPINFOW>().toUInt()
            startupInfo.dwFlags = (STARTF_USESHOWWINDOW or STARTF_USESTDHANDLES).toUInt()
            startupInfo.wShowWindow = SW_HIDE.toUShort()
            startupInfo.hStdOutput = writeHandle

            val processInfo = alloc<PROCESS_INFORMATION>()
            val commandLine =
                buildString {
                    append(quoteWindowsArgument(executable))
                    for (arg in args) {
                        append(' ')
                        append(quoteWindowsArgument(arg))
                    }
                }

            val created =
                CreateProcessW(
                    lpApplicationName = null,
                    lpCommandLine = commandLine.wcstr.getPointer(this),
                    lpProcessAttributes = null,
                    lpThreadAttributes = null,
                    bInheritHandles = 1,
                    dwCreationFlags = CREATE_NO_WINDOW.toUInt(),
                    lpEnvironment = null,
                    lpCurrentDirectory = null,
                    lpStartupInfo = startupInfo.ptr,
                    lpProcessInformation = processInfo.ptr,
                )
            if (created == 0) {
                return@memScoped when (val error = GetLastError()) {
                    ERROR_FILE_NOT_FOUND.toUInt(),
                    ERROR_PATH_NOT_FOUND.toUInt(),
                    -> WindowsCommandOutputResult.ExecutableNotFound

                    else -> WindowsCommandOutputResult.LaunchFailed(error)
                }
            }

            CloseHandle(writeHandle)
            writeHandleClosed = true

            val processHandle = processInfo.hProcess
            val threadHandle = processInfo.hThread
            try {
                val outputBytes = mutableListOf<Byte>()
                val chunk = ByteArray(4096)
                val bytesRead = alloc<DWORDVar>()
                chunk.usePinned { pinned ->
                    while (true) {
                        val readOk =
                            ReadFile(
                                hFile = readHandle,
                                lpBuffer = pinned.addressOf(0),
                                nNumberOfBytesToRead = chunk.size.toUInt(),
                                lpNumberOfBytesRead = bytesRead.ptr,
                                lpOverlapped = null,
                            )
                        val count = bytesRead.value.toInt()
                        if (readOk == 0 || count <= 0) {
                            break
                        }
                        for (i in 0 until count) {
                            outputBytes.add(chunk[i])
                        }
                    }
                }

                if (processHandle != null) {
                    WaitForSingleObject(processHandle, INFINITE)
                    val exitCode = alloc<DWORDVar>()
                    if (GetExitCodeProcess(processHandle, exitCode.ptr) == 0) {
                        return@memScoped WindowsCommandOutputResult.LaunchFailed(GetLastError())
                    }
                    return@memScoped WindowsCommandOutputResult.Exited(
                        exitCode = exitCode.value,
                        stdout = decodeCommandStdout(outputBytes.toByteArray()),
                    )
                }
                WindowsCommandOutputResult.LaunchFailed(GetLastError())
            } finally {
                threadHandle?.let { CloseHandle(it) }
                processHandle?.let { CloseHandle(it) }
            }
        } finally {
            if (!writeHandleClosed) {
                CloseHandle(writeHandle)
            }
            CloseHandle(readHandle)
        }
    }

private fun decodeCommandStdout(bytes: ByteArray): String =
    when {
        bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> {
            buildString((bytes.size - 2) / 2) {
                var i = 2
                while (i + 1 < bytes.size) {
                    val lo = bytes[i].toInt() and 0xFF
                    val hi = bytes[i + 1].toInt() and 0xFF
                    append(((hi shl 8) or lo).toChar())
                    i += 2
                }
            }
        }

        bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte() -> {
            bytes.decodeToString(startIndex = 3, endIndex = bytes.size)
        }

        else -> {
            bytes.decodeToString()
        }
    }
