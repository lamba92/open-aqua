package io.github.lamba92.openaqua.app.feature.settings

import io.github.lamba92.openaqua.app.model.AppLanguage
import io.github.lamba92.openaqua.app.model.AppStoredData
import io.github.lamba92.openaqua.app.startup.StartupState
import io.github.lamba92.openaqua.app.theme.AppFontFamily
import io.github.lamba92.openaqua.app.theme.AppMetricsScale
import io.github.lamba92.openaqua.theme.AppColorScheme

enum class SettingsTab {
    GENERAL,
    UPDATES,
    LOGS,
}

sealed interface CurrentOSSettings {
    data object None : CurrentOSSettings

    data class Linux(
        val hasUdevRule: Boolean,
        val isRemovingPermissions: Boolean = false,
    ) : CurrentOSSettings
}

sealed interface SettingsState {
    data object Loading : SettingsState

    data class Ready(
        val showResetConfirmationDialog: Boolean = false,
        val showRemoveUdevRuleConfirmationDialog: Boolean = false,
        val dataFolderPath: String,
        val storedData: AppStoredData,
        val osSettings: CurrentOSSettings,
        val startupState: StartupState,
    ) : SettingsState
}

sealed interface SettingsEvent {
    data object OpenDataFolder : SettingsEvent

    data object RequestRestoreDefaults : SettingsEvent

    data object DismissRestoreDefaults : SettingsEvent

    data object ConfirmRestoreDefaults : SettingsEvent

    data object RequestRemoveUdevRule : SettingsEvent

    data object DismissRemoveUdevRule : SettingsEvent

    data object ConfirmRemoveUdevRule : SettingsEvent

    value class SelectColorScheme(
        val scheme: AppColorScheme,
    ) : SettingsEvent

    value class SelectMetricsScale(
        val scale: AppMetricsScale,
    ) : SettingsEvent

    value class SetFontSp(
        val sp: Int,
    ) : SettingsEvent

    value class SelectFontFamily(
        val family: AppFontFamily,
    ) : SettingsEvent

    value class SelectLanguage(
        val language: AppLanguage,
    ) : SettingsEvent

    value class ToggleHideDisconnectedFans(
        val hide: Boolean,
    ) : SettingsEvent

    value class ToggleHideDisconnectedSensorsInFans(
        val hide: Boolean,
    ) : SettingsEvent

    value class ToggleHideDisconnectedSensors(
        val hide: Boolean,
    ) : SettingsEvent

    value class ToggleHideUnconfiguredVirtualSensors(
        val hide: Boolean,
    ) : SettingsEvent

    value class ToggleRunAtStartup(
        val enabled: Boolean,
    ) : SettingsEvent

    value class ToggleRunAtStartupMinimized(
        val minimized: Boolean,
    ) : SettingsEvent
}

sealed interface SettingsEffect
