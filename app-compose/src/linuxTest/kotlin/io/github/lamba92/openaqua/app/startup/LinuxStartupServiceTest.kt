package io.github.lamba92.openaqua.app.startup

import co.touchlab.kermit.Logger
import co.touchlab.kermit.StaticConfig
import io.github.lamba92.openaqua.app.coroutine.DefaultCoroutineScopeProvider
import io.github.lamba92.openaqua.kotlinx.io.deleteIfExists
import io.github.lamba92.openaqua.kotlinx.io.exists
import io.github.lamba92.openaqua.kotlinx.io.readText
import io.github.lamba92.openaqua.kotlinx.io.resolve
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.io.files.Path
import kotlinx.io.files.SystemTemporaryDirectory
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class LinuxStartupServiceTest {
    @Test
    fun buildLinuxAutostartDesktopEntryQuotesExecutableAndHandlesMinimizedArg() {
        val withMinimized =
            buildLinuxAutostartDesktopEntry(
                executablePath = "/opt/Open Aqua/bin/open-aqua",
                minimized = true,
            )
        assertTrue(withMinimized.contains("""Exec="/opt/Open Aqua/bin/open-aqua" $STARTUP_MINIMIZED_ARG"""))
        assertTrue(withMinimized.contains("X-GNOME-Autostart-enabled=true"))

        val withoutMinimized =
            buildLinuxAutostartDesktopEntry(
                executablePath = "/usr/bin/open-aqua",
                minimized = false,
            )
        assertTrue(withoutMinimized.contains("""Exec="/usr/bin/open-aqua""""))
        assertFalse(withoutMinimized.contains(STARTUP_MINIMIZED_ARG))
    }

    @Test
    fun parseLinuxAutostartMinimizedInspectsExecTokensAndSkipsComments() {
        val withMinimized =
            buildLinuxAutostartDesktopEntry(
                executablePath = "/opt/Open Aqua/bin/open-aqua",
                minimized = true,
            )
        assertTrue(parseLinuxAutostartMinimized(withMinimized))

        val withoutMinimized =
            buildLinuxAutostartDesktopEntry(
                executablePath = "/usr/bin/open-aqua",
                minimized = false,
            )
        assertFalse(parseLinuxAutostartMinimized(withoutMinimized))

        val commentedExec =
            """
            [Desktop Entry]
            Type=Application
            # Exec="/usr/bin/open-aqua" $STARTUP_MINIMIZED_ARG
            Exec="/usr/bin/open-aqua"
            """.trimIndent()
        assertFalse(parseLinuxAutostartMinimized(commentedExec))
    }

    @Test
    fun linuxStartupServiceCreatesUpdatesAndDeletesAutostartDesktopFile() =
        runBlocking {
            val scopeProvider = DefaultCoroutineScopeProvider()
            val tempRoot = SystemTemporaryDirectory.resolve("open-aqua-linux-autostart-${Random.nextInt(100_000, 999_999)}")
            val autostartDir = tempRoot.resolve("autostart")
            val desktopFile: Path = autostartDir.resolve("open-aqua.desktop")
            try {
                val service =
                    LinuxStartupService(
                        scopeProvider = scopeProvider,
                        logger = Logger(StaticConfig()),
                        desktopFileProvider = { desktopFile },
                        executablePathProvider = { "/tmp/OpenAqua.AppImage" },
                    )

                val initial =
                    withTimeout(5.seconds) {
                        service.state.first { it is StartupState.Ready }
                    }
                assertIs<StartupState.Ready>(initial)
                assertFalse(initial.isEnabled)
                assertFalse(initial.isMinimized)
                assertNull(initial.error)

                service.setStartup(enabled = true, minimized = false).join()
                val enabledNoMin = assertIs<StartupState.Ready>(service.state.value)
                assertTrue(enabledNoMin.isEnabled)
                assertFalse(enabledNoMin.isMinimized)
                assertFalse(enabledNoMin.isBusy)
                assertNull(enabledNoMin.error)
                assertTrue(desktopFile.exists())
                assertFalse(desktopFile.readText().contains(STARTUP_MINIMIZED_ARG))

                service.setStartup(enabled = true, minimized = true).join()
                val enabledMin = assertIs<StartupState.Ready>(service.state.value)
                assertTrue(enabledMin.isEnabled)
                assertTrue(enabledMin.isMinimized)
                assertFalse(enabledMin.isBusy)
                assertNull(enabledMin.error)
                assertTrue(desktopFile.readText().contains("""Exec="/tmp/OpenAqua.AppImage" $STARTUP_MINIMIZED_ARG"""))

                service.setStartup(enabled = false, minimized = true).join()
                val disabled = assertIs<StartupState.Ready>(service.state.value)
                assertFalse(disabled.isEnabled)
                assertFalse(disabled.isMinimized)
                assertFalse(disabled.isBusy)
                assertNull(disabled.error)
                assertFalse(desktopFile.exists())
            } finally {
                scopeProvider.cancelAll()
                desktopFile.deleteIfExists()
                autostartDir.deleteIfExists()
                tempRoot.deleteIfExists()
            }
        }
}
