package io.github.lamba92.openaqua.app.startup

import co.touchlab.kermit.Logger
import co.touchlab.kermit.StaticConfig
import io.github.lamba92.openaqua.app.coroutine.DefaultCoroutineScopeProvider
import io.github.lamba92.openaqua.app.model.BaseAppDataDir
import io.github.lamba92.openaqua.app.permission.WindowsCommandResult
import io.github.lamba92.openaqua.app.permission.getCurrentExecutablePath
import io.github.lamba92.openaqua.app.permission.getCurrentUserSidString
import io.github.lamba92.openaqua.app.permission.runHiddenCommand
import io.github.lamba92.openaqua.kotlinx.io.deleteIfExists
import io.github.lamba92.openaqua.kotlinx.io.resolve
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.io.files.SystemTemporaryDirectory
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class WindowsStartupServiceTest {
    @Test
    fun buildWindowsStartupTaskXmlIncludesMinimizedAndEscapesCharacters() {
        val xmlWithMinimized =
            buildWindowsStartupTaskXml(
                executablePath = """C:\Apps\Open & Aqua\open-aqua.exe""",
                workingDirectory = """C:\Apps\Open & Aqua""",
                userSid = "S-1-5-21-1000",
                minimized = true,
                runLevel = WINDOWS_RUN_LEVEL_HIGHEST,
            )

        assertTrue(xmlWithMinimized.startsWith("""<?xml version="1.0" encoding="UTF-16"?>"""))
        assertTrue(xmlWithMinimized.contains("<Command>C:\\Apps\\Open &amp; Aqua\\open-aqua.exe</Command>"))
        assertTrue(xmlWithMinimized.contains("<WorkingDirectory>C:\\Apps\\Open &amp; Aqua</WorkingDirectory>"))
        assertTrue(xmlWithMinimized.contains("<Arguments>$STARTUP_MINIMIZED_ARG</Arguments>"))
        assertTrue(xmlWithMinimized.contains("<UserId>S-1-5-21-1000</UserId>"))
        assertTrue(xmlWithMinimized.contains("<RunLevel>$WINDOWS_RUN_LEVEL_HIGHEST</RunLevel>"))
        assertTrue(xmlWithMinimized.contains("<LogonType>InteractiveToken</LogonType>"))

        val xmlWithoutMinimized =
            buildWindowsStartupTaskXml(
                executablePath = """C:\Apps\open-aqua.exe""",
                workingDirectory = null,
                userSid = null,
                minimized = false,
                runLevel = "LeastPrivilege",
            )
        assertFalse(xmlWithoutMinimized.contains("<Arguments>"))
        assertFalse(xmlWithoutMinimized.contains("<WorkingDirectory>"))
        assertFalse(xmlWithoutMinimized.contains("<UserId>"))
        assertTrue(xmlWithoutMinimized.contains("<RunLevel>LeastPrivilege</RunLevel>"))
    }

    @Test
    fun encodeUtf16LeWithBomProducesValidHeaderAndLittleEndianUnits() {
        val bytes = encodeUtf16LeWithBom("A€")
        assertContentEquals(
            byteArrayOf(
                0xFF.toByte(),
                0xFE.toByte(),
                0x41.toByte(),
                0x00.toByte(),
                0xAC.toByte(),
                0x20.toByte(),
            ),
            bytes,
        )
    }

    @Test
    fun getCurrentUserSidAndExecutablePathResolveOnWindows() {
        val sid = getCurrentUserSidString()
        assertTrue(sid != null && sid.startsWith("S-1-"), "Expected SID starting with S-1-, got: $sid")
        val exe = getCurrentExecutablePath()
        assertTrue(!exe.isNullOrBlank(), "Expected non-blank executable path, got: $exe")
    }

    @Test
    fun parseWindowsStartupTaskMinimizedDetectsArgumentsElement() {
        val withMinimized =
            buildWindowsStartupTaskXml(
                executablePath = """C:\Apps\open-aqua.exe""",
                workingDirectory = null,
                userSid = null,
                minimized = true,
            )
        assertTrue(parseWindowsStartupTaskMinimized(withMinimized))

        val withoutMinimized =
            buildWindowsStartupTaskXml(
                executablePath = """C:\Apps\open-aqua.exe""",
                workingDirectory = null,
                userSid = null,
                minimized = false,
            )
        assertFalse(parseWindowsStartupTaskMinimized(withoutMinimized))

        val withMultipleArgs =
            """
            <Task>
              <Actions>
                <Exec>
                  <Command>C:\Apps\open-aqua.exe</Command>
                  <Arguments>--verbose $STARTUP_MINIMIZED_ARG</Arguments>
                </Exec>
              </Actions>
            </Task>
            """.trimIndent()
        assertTrue(parseWindowsStartupTaskMinimized(withMultipleArgs))

        val withUnrelatedArgs =
            """
            <Task>
              <Actions>
                <Exec>
                  <Command>C:\Apps\open-aqua.exe</Command>
                  <Arguments>--minimized-foo</Arguments>
                </Exec>
              </Actions>
            </Task>
            """.trimIndent()
        assertFalse(parseWindowsStartupTaskMinimized(withUnrelatedArgs))
    }

    @Test
    fun windowsStartupServiceRegistersUpdatesAndDeletesScheduledTask() =
        runBlocking {
            val scopeProvider = DefaultCoroutineScopeProvider()
            val tempDir = BaseAppDataDir(SystemTemporaryDirectory.resolve("open-aqua-wintask-${Random.nextInt(100_000, 999_999)}"))
            val taskName = "OpenAquaTestTask_${Random.nextInt(100_000, 999_999)}"
            try {
                val service =
                    WindowsStartupService(
                        scopeProvider = scopeProvider,
                        baseAppDataDir = tempDir,
                        logger = Logger(StaticConfig()),
                        taskName = taskName,
                        runLevel = "LeastPrivilege",
                    )

                val initial =
                    withTimeout(10.seconds) {
                        service.state.first { it is StartupState.Ready }
                    }
                assertIs<StartupState.Ready>(initial)
                assertFalse(initial.isEnabled)
                assertFalse(initial.isMinimized)
                assertNull(initial.error)

                service.setStartup(enabled = true, minimized = false).join()
                val enabledState = assertIs<StartupState.Ready>(service.state.value)
                assertTrue(enabledState.isEnabled)
                assertFalse(enabledState.isMinimized)
                assertFalse(enabledState.isBusy)
                assertNull(enabledState.error)

                val queryResult = runHiddenCommand("schtasks.exe", listOf("/Query", "/TN", taskName))
                assertEquals(WindowsCommandResult.Exited(0u), queryResult)

                // Re-registering with minimized = true updates cleanly and parses isMinimized from schtasks XML.
                service.setStartup(enabled = true, minimized = true).join()
                val updatedState = assertIs<StartupState.Ready>(service.state.value)
                assertTrue(updatedState.isEnabled)
                assertTrue(updatedState.isMinimized)
                assertFalse(updatedState.isBusy)
                assertNull(updatedState.error)

                service.setStartup(enabled = false, minimized = true).join()
                val disabledState = assertIs<StartupState.Ready>(service.state.value)
                assertFalse(disabledState.isEnabled)
                assertFalse(disabledState.isMinimized)
                assertFalse(disabledState.isBusy)
                assertNull(disabledState.error)
            } finally {
                runHiddenCommand("schtasks.exe", listOf("/Delete", "/TN", taskName, "/F"))
                scopeProvider.cancelAll()
                tempDir.path.resolve("startup-task.xml").deleteIfExists()
                tempDir.path.deleteIfExists()
            }
        }
}
