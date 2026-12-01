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
        initialMinimized: Boolean = false,
    ) : StartupService {
        data class Call(
            val enabled: Boolean,
            val minimized: Boolean,
        )

        val calls = mutableListOf<Call>()
        override val state =
            MutableStateFlow<StartupState>(
                StartupState.Ready(isEnabled = initialEnabled, isMinimized = initialMinimized),
            )

        override fun setStartup(
            enabled: Boolean,
            minimized: Boolean,
        ): Job {
            calls += Call(enabled = enabled, minimized = minimized)
            state.value =
                StartupState.Ready(
                    isEnabled = enabled,
                    isMinimized = if (enabled) minimized else false,
                )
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

                // Toggling runAtStartupMinimized while startup is disabled is a no-op.
                viewModel.onEvent(SettingsEvent.ToggleRunAtStartupMinimized(true)).join()
                assertEquals(emptyList(), startupService.calls)
                val stillDisabled =
                    assertIs<StartupState.Ready>(
                        (viewModel.state.value as SettingsState.Ready).startupState,
                    )
                assertFalse(stillDisabled.isEnabled)
                assertFalse(stillDisabled.isMinimized)

                // Enabling startup uses the current OS minimized state (false by default).
                viewModel.onEvent(SettingsEvent.ToggleRunAtStartup(true)).join()
                assertEquals(listOf(FakeStartupService.Call(enabled = true, minimized = false)), startupService.calls)
                val readyAfterEnable =
                    withTimeout(5.seconds) {
                        viewModel.state.first {
                            it is SettingsState.Ready && (it.startupState as? StartupState.Ready)?.isEnabled == true
                        }
                    } as SettingsState.Ready
                val enabledState = assertIs<StartupState.Ready>(readyAfterEnable.startupState)
                assertTrue(enabledState.isEnabled)
                assertFalse(enabledState.isMinimized)

                // Enabling minimized while startup is active updates StartupService and StartupState.
                viewModel.onEvent(SettingsEvent.ToggleRunAtStartupMinimized(true)).join()
                val readyAfterMinTrue =
                    withTimeout(5.seconds) {
                        viewModel.state.first {
                            it is SettingsState.Ready && (it.startupState as? StartupState.Ready)?.isMinimized == true
                        }
                    } as SettingsState.Ready
                assertTrue(assertIs<StartupState.Ready>(readyAfterMinTrue.startupState).isMinimized)

                // Disabling minimized while startup is active re-registers without minimized flag.
                viewModel.onEvent(SettingsEvent.ToggleRunAtStartupMinimized(false)).join()
                val readyAfterMinFalse =
                    withTimeout(5.seconds) {
                        viewModel.state.first {
                            it is SettingsState.Ready && (it.startupState as? StartupState.Ready)?.isMinimized == false
                        }
                    } as SettingsState.Ready
                assertFalse(assertIs<StartupState.Ready>(readyAfterMinFalse.startupState).isMinimized)
                assertEquals(
                    listOf(
                        FakeStartupService.Call(enabled = true, minimized = false),
                        FakeStartupService.Call(enabled = true, minimized = true),
                        FakeStartupService.Call(enabled = true, minimized = false),
                    ),
                    startupService.calls,
                )

                // Disabling startup unregisters the task and resets isMinimized to false.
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
                val disabledState = assertIs<StartupState.Ready>(readyAfterDisable.startupState)
                assertFalse(disabledState.isEnabled)
                assertFalse(disabledState.isMinimized)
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
                val startupService = FakeStartupService(initialEnabled = true, initialMinimized = true)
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

                viewModel.onEvent(SettingsEvent.ConfirmRestoreDefaults).join()
                assertEquals(listOf(FakeStartupService.Call(enabled = false, minimized = false)), startupService.calls)
                val ready =
                    withTimeout(5.seconds) {
                        viewModel.state.first {
                            it is SettingsState.Ready &&
                                (it.startupState as? StartupState.Ready)?.isEnabled == false
                        }
                    } as SettingsState.Ready
                val startupReady = assertIs<StartupState.Ready>(ready.startupState)
                assertFalse(startupReady.isEnabled)
                assertFalse(startupReady.isMinimized)
            } finally {
                scopeProvider.cancelAll()
                cleanupTempDir(tempDir)
            }
        }
}
