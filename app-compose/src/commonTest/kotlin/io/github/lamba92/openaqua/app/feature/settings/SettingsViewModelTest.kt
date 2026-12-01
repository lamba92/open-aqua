package io.github.lamba92.openaqua.app.feature.settings

import io.github.lamba92.openaqua.app.coroutine.DefaultCoroutineScopeProvider
import io.github.lamba92.openaqua.app.model.BaseAppDataDir
import io.github.lamba92.openaqua.app.permission.HardwareAccessService
import io.github.lamba92.openaqua.app.permission.HardwareAccessState
import io.github.lamba92.openaqua.app.repository.AppDataRepository
import io.github.lamba92.openaqua.app.startup.StartupService
import io.github.lamba92.openaqua.app.startup.StartupState
import io.github.lamba92.openaqua.kotlinx.io.deleteIfExists
import io.github.lamba92.openaqua.kotlinx.io.resolve
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.io.files.Path
import kotlinx.io.files.SystemTemporaryDirectory
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class SettingsViewModelTest {
    private class FakeHardwareAccessService : HardwareAccessService {
        override val state = MutableStateFlow<HardwareAccessState>(HardwareAccessState.Granted)

        override fun requestAccess() = Unit
    }

    private class FakeStartupService(
        initialEnabled: Boolean = false,
    ) : StartupService {
        data class Call(
            val enabled: Boolean,
            val minimized: Boolean,
        )

        val calls = mutableListOf<Call>()
        override val state =
            MutableStateFlow<StartupState>(
                StartupState.Ready(isEnabled = initialEnabled),
            )

        override fun setStartup(
            enabled: Boolean,
            minimized: Boolean,
        ): Job {
            calls += Call(enabled = enabled, minimized = minimized)
            state.value = StartupState.Ready(isEnabled = enabled)
            return Job().apply { complete() }
        }
    }

    private fun newTempDir(): BaseAppDataDir =
        BaseAppDataDir(
            SystemTemporaryDirectory.resolve("open-aqua-settings-test-${Random.nextInt(100_000, 999_999)}"),
        )

    private fun cleanupTempDir(dir: BaseAppDataDir) {
        Path("${dir.configFile.path}.tmp").deleteIfExists()
        dir.configFile.path.deleteIfExists()
        dir.path.deleteIfExists()
    }

    @Test
    fun toggleRunAtStartupAndMinimizedUpdatesStartupRegistration() =
        runBlocking {
            val scopeProvider = DefaultCoroutineScopeProvider()
            val tempDir = newTempDir()
            try {
                val appDataRepository = AppDataRepository(scopeProvider, tempDir)
                val startupService = FakeStartupService()
                val viewModel =
                    SettingsViewModel(
                        appDataRepository = appDataRepository,
                        hardwareAccessService = FakeHardwareAccessService(),
                        startupService = startupService,
                        baseAppDataDir = tempDir,
                        scopeProvider = scopeProvider,
                    )

                withTimeout(5.seconds) {
                    viewModel.state.first { it is SettingsState.Ready }
                }

                // Toggling runAtStartupMinimized while startup is disabled updates storedData only.
                viewModel.onEvent(SettingsEvent.ToggleRunAtStartupMinimized(true)).join()
                assertEquals(emptyList(), startupService.calls)
                val readyAfterPref =
                    withTimeout(5.seconds) {
                        viewModel.state
                            .first { it is SettingsState.Ready && it.storedData.runAtStartupMinimized }
                    } as SettingsState.Ready
                assertTrue(readyAfterPref.storedData.runAtStartupMinimized)

                // Enabling startup uses the stored runAtStartupMinimized setting.
                viewModel.onEvent(SettingsEvent.ToggleRunAtStartup(true)).join()
                assertEquals(listOf(FakeStartupService.Call(enabled = true, minimized = true)), startupService.calls)
                val readyAfterEnable =
                    withTimeout(5.seconds) {
                        viewModel.state.first {
                            it is SettingsState.Ready && (it.startupState as? StartupState.Ready)?.isEnabled == true
                        }
                    } as SettingsState.Ready
                assertTrue(assertIs<StartupState.Ready>(readyAfterEnable.startupState).isEnabled)

                // Updating runAtStartupMinimized while enabled re-registers startup with the new flag.
                viewModel.onEvent(SettingsEvent.ToggleRunAtStartupMinimized(false)).join()
                withTimeout(5.seconds) {
                    viewModel.state.first { it is SettingsState.Ready && !it.storedData.runAtStartupMinimized }
                }
                assertEquals(
                    listOf(
                        FakeStartupService.Call(enabled = true, minimized = true),
                        FakeStartupService.Call(enabled = true, minimized = false),
                    ),
                    startupService.calls,
                )

                // Disabling startup unregisters the task.
                viewModel.onEvent(SettingsEvent.ToggleRunAtStartup(false)).join()
                assertEquals(
                    FakeStartupService.Call(enabled = false, minimized = false),
                    startupService.calls.last(),
                )
                val readyAfterDisable =
                    withTimeout(5.seconds) {
                        viewModel.state.first {
                            it is SettingsState.Ready && (it.startupState as? StartupState.Ready)?.isEnabled == false
                        }
                    } as SettingsState.Ready
                assertFalse(assertIs<StartupState.Ready>(readyAfterDisable.startupState).isEnabled)
            } finally {
                scopeProvider.cancelAll()
                cleanupTempDir(tempDir)
            }
        }

    @Test
    fun confirmRestoreDefaultsDisablesStartupWhenEnabled() =
        runBlocking {
            val scopeProvider = DefaultCoroutineScopeProvider()
            val tempDir = newTempDir()
            try {
                val appDataRepository = AppDataRepository(scopeProvider, tempDir)
                val startupService = FakeStartupService(initialEnabled = true)
                val viewModel =
                    SettingsViewModel(
                        appDataRepository = appDataRepository,
                        hardwareAccessService = FakeHardwareAccessService(),
                        startupService = startupService,
                        baseAppDataDir = tempDir,
                        scopeProvider = scopeProvider,
                    )

                withTimeout(5.seconds) {
                    viewModel.state.first { it is SettingsState.Ready }
                }
                viewModel.onEvent(SettingsEvent.ToggleRunAtStartupMinimized(true)).join()
                withTimeout(5.seconds) {
                    viewModel.state.first { it is SettingsState.Ready && it.storedData.runAtStartupMinimized }
                }
                startupService.calls.clear()

                viewModel.onEvent(SettingsEvent.ConfirmRestoreDefaults).join()
                assertEquals(listOf(FakeStartupService.Call(enabled = false, minimized = false)), startupService.calls)
                val ready =
                    withTimeout(5.seconds) {
                        viewModel.state.first {
                            it is SettingsState.Ready &&
                                !it.storedData.runAtStartupMinimized &&
                                (it.startupState as? StartupState.Ready)?.isEnabled == false
                        }
                    } as SettingsState.Ready
                assertFalse(ready.storedData.runAtStartupMinimized)
                assertFalse(assertIs<StartupState.Ready>(ready.startupState).isEnabled)
            } finally {
                scopeProvider.cancelAll()
                cleanupTempDir(tempDir)
            }
        }
}
