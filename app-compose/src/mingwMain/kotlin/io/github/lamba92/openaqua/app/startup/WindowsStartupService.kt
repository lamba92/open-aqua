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
import kotlinx.serialization.Serializable
import nl.adaptivity.xmlutil.serialization.XML
import nl.adaptivity.xmlutil.serialization.XmlElement
import nl.adaptivity.xmlutil.serialization.XmlSerialName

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

    private data class TaskQueryState(
        val isRegistered: Boolean,
        val isMinimized: Boolean,
        val registeredCommand: String? = null,
    )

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
                val queried =
                    withContext(Dispatchers.IO) {
                        queryTaskState()
                    }
                state.value =
                    StartupState.Ready(
                        isEnabled = queried.isRegistered,
                        isMinimized = queried.isMinimized,
                        isBusy = false,
                        error = error,
                    )
            }
        }

    private suspend fun refreshState() {
        mutex.withLock {
            var queried =
                withContext(Dispatchers.IO) {
                    queryTaskState()
                }
            var repairError: StartupError? = null
            val currentExecutablePath = executablePathProvider()?.takeIf { it.isNotBlank() }
            if (queried.isRegistered &&
                currentExecutablePath != null &&
                !queried.registeredCommand.equals(currentExecutablePath, ignoreCase = true)
            ) {
                logger.i {
                    "Updating Windows startup task '$taskName' executable path from '${queried.registeredCommand}' to '$currentExecutablePath'"
                }
                repairError =
                    withContext(Dispatchers.IO) {
                        registerStartupTask(minimized = queried.isMinimized)
                    }
                queried =
                    withContext(Dispatchers.IO) {
                        queryTaskState()
                    }
            }
            state.value =
                StartupState.Ready(
                    isEnabled = queried.isRegistered,
                    isMinimized = queried.isMinimized,
                    isBusy = false,
                    error = repairError,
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

    private fun queryTaskState(): TaskQueryState =
        when (val result = runHiddenCommandCapturingStdout("schtasks.exe", listOf("/Query", "/TN", taskName, "/XML"))) {
            is WindowsCommandOutputResult.Exited -> {
                if (result.exitCode == 0u) {
                    TaskQueryState(
                        isRegistered = true,
                        isMinimized = parseWindowsStartupTaskMinimized(result.stdout),
                        registeredCommand = parseWindowsStartupTaskCommand(result.stdout),
                    )
                } else {
                    TaskQueryState(isRegistered = false, isMinimized = false)
                }
            }

            WindowsCommandOutputResult.ExecutableNotFound,
            is WindowsCommandOutputResult.LaunchFailed,
            -> {
                TaskQueryState(isRegistered = false, isMinimized = false)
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

internal const val WINDOWS_TASK_SCHEDULER_NS = "http://schemas.microsoft.com/windows/2004/02/mit/task"

private val windowsTaskXmlSerializer =
    XML {
        indent = 2
        autoPolymorphic = false
        defaultPolicy {
            ignoreUnknownChildren()
        }
    }

@Serializable
@XmlSerialName("Task", WINDOWS_TASK_SCHEDULER_NS, "")
internal data class WindowsStartupTaskXml(
    @XmlSerialName("version", "", "")
    val version: String = "1.2",
    @XmlElement(true)
    val registrationInfo: TaskRegistrationInfoXml? = null,
    @XmlElement(true)
    val triggers: TaskTriggersXml? = null,
    @XmlElement(true)
    val principals: TaskPrincipalsXml? = null,
    @XmlElement(true)
    val settings: TaskSettingsXml? = null,
    @XmlElement(true)
    val actions: TaskActionsXml? = null,
)

@Serializable
@XmlSerialName("RegistrationInfo", WINDOWS_TASK_SCHEDULER_NS, "")
internal data class TaskRegistrationInfoXml(
    @XmlElement(true)
    @XmlSerialName("Description", WINDOWS_TASK_SCHEDULER_NS, "")
    val description: String? = null,
)

@Serializable
@XmlSerialName("Triggers", WINDOWS_TASK_SCHEDULER_NS, "")
internal data class TaskTriggersXml(
    @XmlElement(true)
    val logonTrigger: TaskLogonTriggerXml? = null,
)

@Serializable
@XmlSerialName("LogonTrigger", WINDOWS_TASK_SCHEDULER_NS, "")
internal data class TaskLogonTriggerXml(
    @XmlElement(true)
    @XmlSerialName("Enabled", WINDOWS_TASK_SCHEDULER_NS, "")
    val enabled: Boolean = true,
    @XmlElement(true)
    @XmlSerialName("UserId", WINDOWS_TASK_SCHEDULER_NS, "")
    val userId: String? = null,
)

@Serializable
@XmlSerialName("Principals", WINDOWS_TASK_SCHEDULER_NS, "")
internal data class TaskPrincipalsXml(
    @XmlElement(true)
    val principal: TaskPrincipalXml? = null,
)

@Serializable
@XmlSerialName("Principal", WINDOWS_TASK_SCHEDULER_NS, "")
internal data class TaskPrincipalXml(
    @XmlSerialName("id", "", "")
    val id: String = "Author",
    @XmlElement(true)
    @XmlSerialName("UserId", WINDOWS_TASK_SCHEDULER_NS, "")
    val userId: String? = null,
    @XmlElement(true)
    @XmlSerialName("LogonType", WINDOWS_TASK_SCHEDULER_NS, "")
    val logonType: String = "InteractiveToken",
    @XmlElement(true)
    @XmlSerialName("RunLevel", WINDOWS_TASK_SCHEDULER_NS, "")
    val runLevel: String = WINDOWS_RUN_LEVEL_HIGHEST,
)

@Serializable
@XmlSerialName("Settings", WINDOWS_TASK_SCHEDULER_NS, "")
internal data class TaskSettingsXml(
    @XmlElement(true)
    @XmlSerialName("MultipleInstancesPolicy", WINDOWS_TASK_SCHEDULER_NS, "")
    val multipleInstancesPolicy: String = "IgnoreNew",
    @XmlElement(true)
    @XmlSerialName("DisallowStartIfOnBatteries", WINDOWS_TASK_SCHEDULER_NS, "")
    val disallowStartIfOnBatteries: Boolean = false,
    @XmlElement(true)
    @XmlSerialName("StopIfGoingOnBatteries", WINDOWS_TASK_SCHEDULER_NS, "")
    val stopIfGoingOnBatteries: Boolean = false,
    @XmlElement(true)
    @XmlSerialName("AllowHardTerminate", WINDOWS_TASK_SCHEDULER_NS, "")
    val allowHardTerminate: Boolean = true,
    @XmlElement(true)
    @XmlSerialName("StartWhenAvailable", WINDOWS_TASK_SCHEDULER_NS, "")
    val startWhenAvailable: Boolean = true,
    @XmlElement(true)
    @XmlSerialName("RunOnlyIfNetworkAvailable", WINDOWS_TASK_SCHEDULER_NS, "")
    val runOnlyIfNetworkAvailable: Boolean = false,
    @XmlElement(true)
    @XmlSerialName("AllowStartOnDemand", WINDOWS_TASK_SCHEDULER_NS, "")
    val allowStartOnDemand: Boolean = true,
    @XmlElement(true)
    @XmlSerialName("Enabled", WINDOWS_TASK_SCHEDULER_NS, "")
    val enabled: Boolean = true,
    @XmlElement(true)
    @XmlSerialName("Hidden", WINDOWS_TASK_SCHEDULER_NS, "")
    val hidden: Boolean = false,
    @XmlElement(true)
    @XmlSerialName("RunOnlyIfIdle", WINDOWS_TASK_SCHEDULER_NS, "")
    val runOnlyIfIdle: Boolean = false,
    @XmlElement(true)
    @XmlSerialName("WakeToRun", WINDOWS_TASK_SCHEDULER_NS, "")
    val wakeToRun: Boolean = false,
    @XmlElement(true)
    @XmlSerialName("ExecutionTimeLimit", WINDOWS_TASK_SCHEDULER_NS, "")
    val executionTimeLimit: String = "PT0S",
    @XmlElement(true)
    @XmlSerialName("Priority", WINDOWS_TASK_SCHEDULER_NS, "")
    val priority: Int = 7,
)

@Serializable
@XmlSerialName("Actions", WINDOWS_TASK_SCHEDULER_NS, "")
internal data class TaskActionsXml(
    @XmlSerialName("Context", "", "")
    val context: String = "Author",
    @XmlElement(true)
    val exec: TaskExecXml? = null,
)

@Serializable
@XmlSerialName("Exec", WINDOWS_TASK_SCHEDULER_NS, "")
internal data class TaskExecXml(
    @XmlElement(true)
    @XmlSerialName("Command", WINDOWS_TASK_SCHEDULER_NS, "")
    val command: String? = null,
    @XmlElement(true)
    @XmlSerialName("Arguments", WINDOWS_TASK_SCHEDULER_NS, "")
    val arguments: String? = null,
    @XmlElement(true)
    @XmlSerialName("WorkingDirectory", WINDOWS_TASK_SCHEDULER_NS, "")
    val workingDirectory: String? = null,
)

internal fun buildWindowsStartupTaskXml(
    executablePath: String,
    workingDirectory: String?,
    userSid: String?,
    minimized: Boolean,
    runLevel: String = WINDOWS_RUN_LEVEL_HIGHEST,
): String {
    val cleanUserSid = userSid?.takeIf { it.isNotBlank() }
    val cleanWorkingDir = workingDirectory?.takeIf { it.isNotBlank() }
    val task =
        WindowsStartupTaskXml(
            registrationInfo = TaskRegistrationInfoXml(description = "Launch OpenAqua at user logon"),
            triggers = TaskTriggersXml(logonTrigger = TaskLogonTriggerXml(userId = cleanUserSid)),
            principals =
                TaskPrincipalsXml(
                    principal = TaskPrincipalXml(userId = cleanUserSid, runLevel = runLevel),
                ),
            settings = TaskSettingsXml(),
            actions =
                TaskActionsXml(
                    exec =
                        TaskExecXml(
                            command = executablePath,
                            arguments = if (minimized) STARTUP_MINIMIZED_ARG else null,
                            workingDirectory = cleanWorkingDir,
                        ),
                ),
        )
    return """<?xml version="1.0" encoding="UTF-16"?>""" + "\n" +
        windowsTaskXmlSerializer.encodeToString(WindowsStartupTaskXml.serializer(), task)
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

private fun decodeWindowsStartupTaskXml(xml: String): WindowsStartupTaskXml? =
    runCatching {
        windowsTaskXmlSerializer.decodeFromString(WindowsStartupTaskXml.serializer(), xml)
    }.getOrNull()

internal fun parseWindowsStartupTaskMinimized(xml: String): Boolean {
    val rawArgs =
        decodeWindowsStartupTaskXml(xml)
            ?.actions
            ?.exec
            ?.arguments
            ?.trim()
            ?: return false
    return rawArgs
        .split(Regex("\\s+"))
        .any { token -> token.trim('"') == STARTUP_MINIMIZED_ARG }
}

internal fun parseWindowsStartupTaskCommand(xml: String): String? =
    decodeWindowsStartupTaskXml(xml)
        ?.actions
        ?.exec
        ?.command
        ?.trim()
        ?.trim('"')
        ?.takeIf { it.isNotBlank() }
