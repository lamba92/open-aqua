@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlin.concurrent.atomics.ExperimentalAtomicApi::class)

package io.github.lamba92.openaqua.app.permission

import co.touchlab.kermit.Logger
import io.github.lamba92.openaqua.app.coroutine.CoroutineScopeProvider
import io.github.lamba92.openaqua.app.coroutine.getScope
import io.github.lamba92.openaqua.kotlinx.io.exists
import io.github.lamba92.openaqua.kotlinx.io.listDirectory
import io.github.lamba92.openaqua.kotlinx.io.readText
import io.github.lamba92.openaqua.kotlinx.io.resolve
import io.github.lamba92.openaqua.kotlinx.io.useLines
import io.github.lamba92.openaqua.model.device.DeviceRegistry
import io.github.lamba92.openaqua.model.every
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.io.files.Path
import platform.posix.access
import platform.posix.system
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.time.Duration.Companion.seconds

private fun checkDeviceNodesAccessible(nodes: List<Path>): Boolean =
    nodes.all { node ->
        // R_OK (4) | W_OK (2) = 6
        access(node.toString(), 6) == 0
    }

private fun runElevatedUdevScript(
    script: String,
    logger: Logger,
): Boolean {
    val escapedScript = script.replace("'", "'\\''")
    val commandsToTry =
        listOf(
            "pkexec sh -c '$escapedScript'",
            "flatpak-spawn --host pkexec sh -c '$escapedScript'",
            "kdesu -- sh -c '$escapedScript'",
        )

    for (cmd in commandsToTry) {
        logger.i { "Attempting elevated command with: $cmd" }
        if (system(cmd) == 0) {
            logger.i { "Successfully executed elevated command" }
            return true
        }
    }
    return false
}

class LinuxHardwareAccessService(
    scopeProvider: CoroutineScopeProvider,
    private val logger: Logger,
) : HardwareAccessService {
    private val scope = scopeProvider.getScope()
    private val isRunningElevatedScript = AtomicBoolean(false)

    override val state: StateFlow<HardwareAccessState>
        field = MutableStateFlow<HardwareAccessState>(HardwareAccessState.Initializing)

    init {
        scope.every(2.seconds) {
            checkAccessInternal()
        }
    }

    private fun checkAccessInternal(force: Boolean = false) {
        val ruleFile = Path("/etc/udev/rules.d/60-open-aqua.rules")
        val hasRule =
            ruleFile.exists() &&
                runCatching { ruleFile.readText() }.getOrNull()?.contains("0c70", ignoreCase = true) == true

        val detectedAquaDevNodes = findAquaHidrawDeviceNodes()
        val newState =
            when {
                !hasRule -> HardwareAccessState.Denied.LinuxUdevRulesMissing
                detectedAquaDevNodes.isNotEmpty() -> checkDeviceNodesPermission(detectedAquaDevNodes)
                else -> HardwareAccessState.Granted
            }

        state.update { current ->
            if (!force && current is HardwareAccessState.Requesting) {
                return@update current
            }
            if (current != newState) {
                logger.i { "Linux hardware access state changed from $current to $newState" }
            }
            newState
        }
    }

    private fun checkDeviceNodesPermission(nodes: List<Path>): HardwareAccessState =
        if (checkDeviceNodesAccessible(nodes)) {
            HardwareAccessState.Granted
        } else {
            HardwareAccessState.Denied.LinuxUdevRulesMissing
        }

    private fun findAquaHidrawDeviceNodes(): List<Path> {
        val hidrawDir = Path("/sys/class/hidraw")
        if (!hidrawDir.exists()) return emptyList()

        return buildList {
            for (devDir in hidrawDir.listDirectory()) {
                if (isAquaHidrawDirectory(devDir)) {
                    add(Path("/dev", devDir.name))
                }
            }
        }
    }

    private fun isAquaHidrawDirectory(devDir: Path): Boolean {
        val uevent = devDir.resolve("device/uevent")
        return uevent.exists() &&
            runCatching {
                uevent.useLines { lines -> lines.any(::isAquaHidIdLine) }
            }.getOrDefault(false)
    }

    private fun isAquaHidIdLine(line: String): Boolean {
        val trimmed = line.trim()
        if (!trimmed.startsWith("HID_ID=")) return false

        val parts = trimmed.substringAfter("HID_ID=").split(":")
        if (parts.size < 3) return false

        val vendorId = parts[1].toIntOrNull(16)
        val productId = parts[2].toIntOrNull(16) ?: return false

        return vendorId == DeviceRegistry.AQUACOMPUTER_VENDOR_ID &&
            DeviceRegistry.findByProductId(productId) != null
    }

    override fun requestAccess() {
        executeElevatedScript(
            script = LINUX_UDEV_RULE_INSTALL_SCRIPT,
            actionName = "installation",
            setRequestingState = true,
        )
    }

    override fun removeAccess() {
        executeElevatedScript(
            script = LINUX_UDEV_RULE_UNINSTALL_SCRIPT,
            actionName = "removal",
            setRequestingState = false,
        )
    }

    private fun executeElevatedScript(
        script: String,
        actionName: String,
        setRequestingState: Boolean,
    ) {
        if (!isRunningElevatedScript.compareAndSet(expectedValue = false, newValue = true)) return
        if (setRequestingState) {
            state.update { current ->
                if (current is HardwareAccessState.Denied.LinuxUdevRulesMissing) {
                    HardwareAccessState.Requesting.LinuxUdevRules
                } else {
                    current
                }
            }
        }
        scope.launch {
            try {
                logger.i { "Attempting $actionName" }
                val succeeded = runElevatedUdevScript(script, logger)
                if (!succeeded) {
                    logger.w { "All $actionName attempts failed" }
                }
            } finally {
                isRunningElevatedScript.store(false)
                checkAccessInternal(force = true)
            }
        }
    }
}
