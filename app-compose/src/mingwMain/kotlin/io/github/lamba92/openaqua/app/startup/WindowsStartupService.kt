package io.github.lamba92.openaqua.app.startup

import co.touchlab.kermit.Logger
import io.github.lamba92.openaqua.app.coroutine.CoroutineScopeProvider
import io.github.lamba92.openaqua.app.coroutine.getScope
import io.github.lamba92.openaqua.app.model.BaseAppDataDir
import io.github.lamba92.openaqua.app.permission.WindowsCommandOutputResult
import io.github.lamba92.openaqua.app.permission.WindowsCommandResult
import io.github.lamba92.openaqua.app.permission.getCurrentExecutablePath
import io.github.lamba92.openaqua.app.permission.getCurrentUserSidString
import io.github.lamba92.openaqua.app.permission.runHiddenCommand
import io.github.lamba92.openaqua.app.permission.runHiddenCommandCapturingStdout
import io.github.lamba92.openaqua.kotlinx.io.deleteIfExists
import io.github.lamba92.openaqua.kotlinx.io.resolve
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
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

internal const val WINDOWS_STARTUP_TASK_NAME = "OpenAqua"
internal const val WINDOWS_RUN_LEVEL_HIGHEST = "HighestAvailable"

internal class WindowsStartupService(
    scopeProvider: CoroutineScopeProvider,
    private val baseAppDataDir: BaseAppDataDir,
    private val logger: Logger,
    private val taskName: String = WINDOWS_STARTUP_TASK_NAME,
    private val runLevel: String = WINDOWS_RUN_LEVEL_HIGHEST,
    private val executablePathProvider: () -> String? = ::getCurrentExecutablePath,
    private val userSidProvider: () -> String? = ::getCurrentUserSidString,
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
                        StartupState.Loading -> StartupState.Ready(isEnabled = false, isMinimized = false, isBusy = true)
                        is StartupState.Ready -> current.copy(isBusy = true, error = null)
                    }
                }
                val error =
                    withContext(Dispatchers.IO) {
                        if (enabled) {
                            registerStartupTask(minimized)
                        } else {
                            unregisterStartupTask()
                        }
                    }
                val (registered, isMinimized) =
                    withContext(Dispatchers.IO) {
                        queryTaskState()
                    }
                state.value =
                    StartupState.Ready(
                        isEnabled = registered,
                        isMinimized = isMinimized,
                        isBusy = false,
                        error = error,
                    )
            }
        }

    private suspend fun refreshState() {
        mutex.withLock {
            val (registered, isMinimized) =
                withContext(Dispatchers.IO) {
                    queryTaskState()
                }
            state.value =
                StartupState.Ready(
                    isEnabled = registered,
                    isMinimized = isMinimized,
                    isBusy = false,
                    error = null,
                )
        }
    }

    private fun isTaskRegistered(): Boolean =
        when (val result = runHiddenCommand("schtasks.exe", listOf("/Query", "/TN", taskName))) {
            is WindowsCommandResult.Exited -> result.exitCode == 0u

            WindowsCommandResult.ExecutableNotFound,
            is WindowsCommandResult.LaunchFailed,
            -> false
        }

    private fun queryTaskState(): Pair<Boolean, Boolean> =
        when (val result = runHiddenCommandCapturingStdout("schtasks.exe", listOf("/Query", "/TN", taskName, "/XML"))) {
            is WindowsCommandOutputResult.Exited -> {
                if (result.exitCode == 0u) {
                    true to parseWindowsStartupTaskMinimized(result.stdout)
                } else {
                    false to false
                }
            }

            WindowsCommandOutputResult.ExecutableNotFound,
            is WindowsCommandOutputResult.LaunchFailed,
            -> {
                false to false
            }
        }

    private fun registerStartupTask(minimized: Boolean): StartupError? {
        val executablePath = executablePathProvider()
        if (executablePath.isNullOrBlank()) {
            logger.e { "Failed to resolve executable path for Windows startup task" }
            return StartupError.UpdateFailed
        }
        val workingDirectory = executablePath.substringBeforeLast('\\', missingDelimiterValue = "").ifBlank { null }
        val userSid = userSidProvider()
        val xml =
            buildWindowsStartupTaskXml(
                executablePath = executablePath,
                workingDirectory = workingDirectory,
                userSid = userSid,
                minimized = minimized,
                runLevel = runLevel,
            )
        val xmlPath: Path = baseAppDataDir.path.resolve("startup-task.xml")
        return try {
            SystemFileSystem.sink(xmlPath, append = false).buffered().use { sink ->
                sink.write(encodeUtf16LeWithBom(xml))
            }
            val result =
                runHiddenCommand(
                    "schtasks.exe",
                    listOf("/Create", "/TN", taskName, "/XML", xmlPath.toString(), "/F"),
                )
            when (result) {
                is WindowsCommandResult.Exited -> {
                    if (result.exitCode == 0u) {
                        logger.i { "Registered Windows startup task '$taskName' (minimized=$minimized)" }
                        null
                    } else {
                        logger.w { "schtasks /Create failed with exitCode=${result.exitCode}" }
                        StartupError.UpdateFailed
                    }
                }

                WindowsCommandResult.ExecutableNotFound -> {
                    logger.w { "schtasks.exe was not found" }
                    StartupError.UpdateFailed
                }

                is WindowsCommandResult.LaunchFailed -> {
                    logger.w { "Failed to launch schtasks.exe (win32Error=${result.win32Error})" }
                    StartupError.UpdateFailed
                }
            }
        } catch (e: Exception) {
            logger.e(e) { "Failed to write or register Windows startup task XML" }
            StartupError.UpdateFailed
        } finally {
            xmlPath.deleteIfExists()
        }
    }

    private fun unregisterStartupTask(): StartupError? {
        if (!isTaskRegistered()) {
            return null
        }
        return when (val result = runHiddenCommand("schtasks.exe", listOf("/Delete", "/TN", taskName, "/F"))) {
            is WindowsCommandResult.Exited -> {
                if (result.exitCode == 0u || !isTaskRegistered()) {
                    logger.i { "Removed Windows startup task '$taskName'" }
                    null
                } else {
                    logger.w { "schtasks /Delete failed with exitCode=${result.exitCode}" }
                    StartupError.UpdateFailed
                }
            }

            WindowsCommandResult.ExecutableNotFound,
            is WindowsCommandResult.LaunchFailed,
            -> {
                logger.w { "Failed to run schtasks /Delete" }
                StartupError.UpdateFailed
            }
        }
    }
}

internal fun buildWindowsStartupTaskXml(
    executablePath: String,
    workingDirectory: String?,
    userSid: String?,
    minimized: Boolean,
    runLevel: String = WINDOWS_RUN_LEVEL_HIGHEST,
): String {
    val userIdElement =
        userSid
            ?.takeIf { it.isNotBlank() }
            ?.let { "      <UserId>${escapeXmlText(it)}</UserId>\n" }
            ?: ""
    val argumentsElement =
        if (minimized) {
            "      <Arguments>$STARTUP_MINIMIZED_ARG</Arguments>\n"
        } else {
            ""
        }
    val workingDirElement =
        workingDirectory
            ?.takeIf { it.isNotBlank() }
            ?.let { "      <WorkingDirectory>${escapeXmlText(it)}</WorkingDirectory>\n" }
            ?: ""

    return buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-16"?>""")
        appendLine("""<Task version="1.2" xmlns="http://schemas.microsoft.com/windows/2004/02/mit/task">""")
        appendLine("""  <RegistrationInfo>""")
        appendLine("""    <Description>Launch OpenAqua at user logon</Description>""")
        appendLine("""  </RegistrationInfo>""")
        appendLine("""  <Triggers>""")
        appendLine("""    <LogonTrigger>""")
        appendLine("""      <Enabled>true</Enabled>""")
        append(userIdElement)
        appendLine("""    </LogonTrigger>""")
        appendLine("""  </Triggers>""")
        appendLine("""  <Principals>""")
        appendLine("""    <Principal id="Author">""")
        append(userIdElement)
        appendLine("""      <LogonType>InteractiveToken</LogonType>""")
        appendLine("""      <RunLevel>${escapeXmlText(runLevel)}</RunLevel>""")
        appendLine("""    </Principal>""")
        appendLine("""  </Principals>""")
        appendLine("""  <Settings>""")
        appendLine("""    <MultipleInstancesPolicy>IgnoreNew</MultipleInstancesPolicy>""")
        appendLine("""    <DisallowStartIfOnBatteries>false</DisallowStartIfOnBatteries>""")
        appendLine("""    <StopIfGoingOnBatteries>false</StopIfGoingOnBatteries>""")
        appendLine("""    <AllowHardTerminate>true</AllowHardTerminate>""")
        appendLine("""    <StartWhenAvailable>true</StartWhenAvailable>""")
        appendLine("""    <RunOnlyIfNetworkAvailable>false</RunOnlyIfNetworkAvailable>""")
        appendLine("""    <AllowStartOnDemand>true</AllowStartOnDemand>""")
        appendLine("""    <Enabled>true</Enabled>""")
        appendLine("""    <Hidden>false</Hidden>""")
        appendLine("""    <RunOnlyIfIdle>false</RunOnlyIfIdle>""")
        appendLine("""    <WakeToRun>false</WakeToRun>""")
        appendLine("""    <ExecutionTimeLimit>PT0S</ExecutionTimeLimit>""")
        appendLine("""    <Priority>7</Priority>""")
        appendLine("""  </Settings>""")
        appendLine("""  <Actions Context="Author">""")
        appendLine("""    <Exec>""")
        appendLine("""      <Command>${escapeXmlText(executablePath)}</Command>""")
        append(argumentsElement)
        append(workingDirElement)
        appendLine("""    </Exec>""")
        appendLine("""  </Actions>""")
        append("""</Task>""")
    }
}

internal fun encodeUtf16LeWithBom(text: String): ByteArray {
    val bytes = ByteArray(2 + text.length * 2)
    bytes[0] = 0xFF.toByte()
    bytes[1] = 0xFE.toByte()
    for (i in text.indices) {
        val code = text[i].code
        bytes[2 + i * 2] = (code and 0xFF).toByte()
        bytes[2 + i * 2 + 1] = ((code ushr 8) and 0xFF).toByte()
    }
    return bytes
}

private fun escapeXmlText(value: String): String =
    buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

private val ARGUMENTS_TAG_REGEX =
    Regex("<Arguments>(.*?)</Arguments>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

internal fun parseWindowsStartupTaskMinimized(xml: String): Boolean {
    val rawArgs =
        ARGUMENTS_TAG_REGEX
            .find(xml)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
            ?: return false
    return rawArgs
        .split(Regex("\\s+"))
        .any { token -> token.trim('"') == STARTUP_MINIMIZED_ARG }
}
