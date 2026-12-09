package io.github.lamba92.openaqua.app.feature.device.fans

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontWeight
import io.github.lamba92.openaqua.app.di.rememberViewModel
import io.github.lamba92.openaqua.app.feature.device.common.DeviceLoadingContent
import io.github.lamba92.openaqua.app.feature.device.common.FanItem
import io.github.lamba92.openaqua.app.feature.device.common.SensorItem
import io.github.lamba92.openaqua.app.feature.device.common.resolveName
import io.github.lamba92.openaqua.app.theme.CoolantTeal
import io.github.lamba92.openaqua.app.theme.OpenAquaTheme
import io.github.lamba92.openaqua.app.ui.components.ChannelDetailHeader
import io.github.lamba92.openaqua.app.ui.components.ChannelPageScaffold
import io.github.lamba92.openaqua.app.ui.components.ChannelSelectionCard
import io.github.lamba92.openaqua.app.ui.components.ChannelSelectionTileDefaults
import io.github.lamba92.openaqua.app.ui.components.ChannelSelectorSection
import io.github.lamba92.openaqua.app.ui.components.ConfirmationDialog
import io.github.lamba92.openaqua.app.ui.components.MetricCard
import io.github.lamba92.openaqua.app.ui.components.OpenAquaButton
import io.github.lamba92.openaqua.app.ui.components.OpenAquaOutlinedButton
import io.github.lamba92.openaqua.app.ui.components.RenameDialog
import io.github.lamba92.openaqua.app.ui.components.VisibilityEmptyState
import io.github.lamba92.openaqua.app.ui.components.VisibilityFilterChip
import io.github.lamba92.openaqua.app.util.format
import io.github.lamba92.openaqua.model.device.AutoCurveFanConfig
import io.github.lamba92.openaqua.model.device.CoolingChannelKind
import io.github.lamba92.openaqua.model.device.CoolingChannelTelemetry
import io.github.lamba92.openaqua.model.device.CopyFanConfig
import io.github.lamba92.openaqua.model.device.CurveFanConfig
import io.github.lamba92.openaqua.model.device.DeviceId
import io.github.lamba92.openaqua.model.device.FanChannelConfig
import io.github.lamba92.openaqua.model.device.FixedFanConfig
import io.github.lamba92.openaqua.model.device.TargetTempFanConfig
import open_aqua.app_compose.generated.resources.Res
import open_aqua.app_compose.generated.resources.action_rename
import open_aqua.app_compose.generated.resources.curve_action_apply
import open_aqua.app_compose.generated.resources.curve_action_discard
import open_aqua.app_compose.generated.resources.curve_action_flash_all
import open_aqua.app_compose.generated.resources.curve_action_flashing
import open_aqua.app_compose.generated.resources.d5_fan_pin
import open_aqua.app_compose.generated.resources.d5_pump_pin
import open_aqua.app_compose.generated.resources.fan_channel_name
import open_aqua.app_compose.generated.resources.fan_channel_pin
import open_aqua.app_compose.generated.resources.fan_channels_header
import open_aqua.app_compose.generated.resources.fan_current_value
import open_aqua.app_compose.generated.resources.fan_diff_summary_auto_curve
import open_aqua.app_compose.generated.resources.fan_diff_summary_copy_fan
import open_aqua.app_compose.generated.resources.fan_diff_summary_custom
import open_aqua.app_compose.generated.resources.fan_diff_summary_custom_curve
import open_aqua.app_compose.generated.resources.fan_diff_summary_fixed
import open_aqua.app_compose.generated.resources.fan_diff_summary_preset
import open_aqua.app_compose.generated.resources.fan_diff_summary_target_temp
import open_aqua.app_compose.generated.resources.fan_disconnected
import open_aqua.app_compose.generated.resources.fan_hardware_pin
import open_aqua.app_compose.generated.resources.fan_limits_badge_modified
import open_aqua.app_compose.generated.resources.fan_limits_diff_boost_tag
import open_aqua.app_compose.generated.resources.fan_limits_diff_fallback
import open_aqua.app_compose.generated.resources.fan_limits_diff_fallback_changed
import open_aqua.app_compose.generated.resources.fan_limits_diff_hold_tag
import open_aqua.app_compose.generated.resources.fan_limits_diff_max
import open_aqua.app_compose.generated.resources.fan_limits_diff_max_changed
import open_aqua.app_compose.generated.resources.fan_limits_diff_min
import open_aqua.app_compose.generated.resources.fan_limits_diff_min_changed
import open_aqua.app_compose.generated.resources.fan_limits_diff_power_header
import open_aqua.app_compose.generated.resources.fan_power_value
import open_aqua.app_compose.generated.resources.fan_pwm_value
import open_aqua.app_compose.generated.resources.fan_read_only_notice
import open_aqua.app_compose.generated.resources.fan_rpm_short_disconnected
import open_aqua.app_compose.generated.resources.fan_rpm_value
import open_aqua.app_compose.generated.resources.fan_settings_title
import open_aqua.app_compose.generated.resources.fan_voltage_value
import open_aqua.app_compose.generated.resources.fans_screen_subtitle
import open_aqua.app_compose.generated.resources.fans_screen_title
import open_aqua.app_compose.generated.resources.flash_dialog_cancel_btn
import open_aqua.app_compose.generated.resources.flash_dialog_confirm_btn
import open_aqua.app_compose.generated.resources.flash_dialog_desc
import open_aqua.app_compose.generated.resources.flash_dialog_error
import open_aqua.app_compose.generated.resources.flash_dialog_error_message
import open_aqua.app_compose.generated.resources.flash_dialog_title
import open_aqua.app_compose.generated.resources.ic_edit
import open_aqua.app_compose.generated.resources.ic_fan
import open_aqua.app_compose.generated.resources.ic_speed
import open_aqua.app_compose.generated.resources.ic_tune
import open_aqua.app_compose.generated.resources.metric_current
import open_aqua.app_compose.generated.resources.metric_output_level
import open_aqua.app_compose.generated.resources.metric_power
import open_aqua.app_compose.generated.resources.metric_pwm_duty
import open_aqua.app_compose.generated.resources.metric_speed
import open_aqua.app_compose.generated.resources.metric_voltage
import open_aqua.app_compose.generated.resources.rename_dialog_title
import open_aqua.app_compose.generated.resources.sensor_channel_name
import open_aqua.app_compose.generated.resources.visibility_no_fans_visible
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

@Composable
fun FansContent(
    state: FansUiState.Ready,
    onEvent: (FansUiEvent) -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
) {
    val isFanHidden =
        remember<(FanItem) -> Boolean>(state.hideDisconnectedFans) {
            { item -> state.hideDisconnectedFans && item.telemetry is CoolingChannelTelemetry.Disconnected }
        }

    val hiddenCount =
        remember(state.fans) {
            state.fans.count { it.telemetry is CoolingChannelTelemetry.Disconnected }
        }

    val displayedFans =
        remember(state.fans, state.hideDisconnectedFans) {
            if (state.hideDisconnectedFans) {
                state.fans.filterNot(isFanHidden)
            } else {
                state.fans
            }
        }

    val selectedFan =
        displayedFans.firstOrNull { it.channel == state.selectedFanChannel }
            ?: displayedFans.firstOrNull()
            ?: state.fans.firstOrNull()

    val hasPump = remember(state.fans) { state.fans.any { it.telemetry.kind == CoolingChannelKind.PUMP } }
    var renamingFan by remember { mutableStateOf<FanItem?>(null) }

    FansPageScaffold(
        modifier = modifier,
        scrollState = scrollState,
        selectorHeaderTrailing =
            if (hiddenCount > 0) {
                {
                    VisibilityFilterChip(
                        hiddenCount = hiddenCount,
                        showingAll = !state.hideDisconnectedFans,
                        onClick = { onEvent(FansUiEvent.ToggleHideDisconnectedFans) },
                    )
                }
            } else {
                null
            },
        selectorContent = {
            displayedFans.forEach { fan ->
                val name = fan.resolveName(hasPump)
                val pinLabel = defaultCoolingPin(fan, hasPump)
                val icon =
                    if (fan.telemetry.kind == CoolingChannelKind.PUMP) {
                        painterResource(Res.drawable.ic_speed)
                    } else {
                        painterResource(Res.drawable.ic_fan)
                    }
                val connectedTel = fan.telemetry as? CoolingChannelTelemetry.Connected
                val hasPending = state.isFanModified(fan)
                FanSelectionTile(
                    name = name,
                    pinLabel = pinLabel,
                    rpm = connectedTel?.rpm,
                    pwmPercent = connectedTel?.outputPercent ?: connectedTel?.pwmPercent,
                    icon = icon,
                    selected = fan.channel == selectedFan?.channel,
                    hasPendingChanges = hasPending,
                    onClick = { onEvent(FansUiEvent.SelectFan(fan.channel)) },
                    onDoubleClick = { renamingFan = fan },
                )
            }
        },
        detailContent = {
            if (displayedFans.isEmpty()) {
                VisibilityEmptyState(
                    message = stringResource(Res.string.visibility_no_fans_visible),
                    onShowAll = { onEvent(FansUiEvent.ToggleHideDisconnectedFans) },
                )
            } else if (selectedFan != null) {
                val name = selectedFan.resolveName(hasPump)
                val pinLabel = defaultCoolingPin(selectedFan, hasPump)
                val draft =
                    state.fanDrafts[selectedFan.channel] ?: selectedFan.toInitialDraft(
                        defaultSensorIndex = state.sensors.firstOrNull()?.channel ?: 0,
                    )
                val isModified = state.isFanModified(selectedFan)

                key(selectedFan.channel) {
                    FanChannelDetailCard(
                        name = name,
                        pinLabel = pinLabel,
                        fan = selectedFan,
                        draft = draft,
                        allFans = state.fans,
                        sensors = state.sensors,
                        isModified = isModified,
                        pendingFansCount = state.pendingFans.size,
                        hideDisconnectedSensors = state.hideDisconnectedSensors,
                        onCurveStudioEvent = onEvent,
                        onLimitsEvent = onEvent,
                        onDiscard = { onEvent(FansUiEvent.DiscardFanDraft) },
                        onRequestFlash = { onEvent(FansUiEvent.RequestFlash) },
                        onRenameClick = { renamingFan = selectedFan },
                    )
                }
            }
        },
    )

    val activeRenamingFan = renamingFan
    if (activeRenamingFan != null) {
        RenameDialog(
            title = stringResource(Res.string.rename_dialog_title, activeRenamingFan.resolveName(hasPump)),
            initialValue = activeRenamingFan.name,
            icon = painterResource(Res.drawable.ic_edit),
            onConfirm = { newName ->
                onEvent(FansUiEvent.RenameFan(activeRenamingFan.channel, newName))
                renamingFan = null
            },
            onDismiss = { renamingFan = null },
        )
    }

    if (state.flashDialogState !is FlashDialogState.NotShown) {
        val isFlashing = state.flashDialogState is FlashDialogState.Flashing
        val hasFailed = state.flashDialogState is FlashDialogState.Failed
        val colors = OpenAquaTheme.colors
        val metrics = OpenAquaTheme.metrics
        val description =
            when {
                hasFailed -> stringResource(Res.string.flash_dialog_error_message)
                state.pendingFans.any { (fan, _) -> fan.isPresetControlled } -> null
                else -> stringResource(Res.string.flash_dialog_desc)
            }

        ConfirmationDialog(
            title = stringResource(if (hasFailed) Res.string.flash_dialog_error else Res.string.flash_dialog_title),
            confirmText = stringResource(Res.string.flash_dialog_confirm_btn),
            dismissText = stringResource(Res.string.flash_dialog_cancel_btn),
            isLoading = isFlashing,
            loadingText = stringResource(Res.string.curve_action_flashing),
            onConfirm = { onEvent(FansUiEvent.ConfirmFlash) },
            onDismiss = { onEvent(FansUiEvent.DismissFlashDialog) },
            width = metrics.wideDialogWidth,
            maxHeight = metrics.wideDialogMaxHeight,
            confirmEnabled = !hasFailed,
            content = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(metrics.spacingSm),
                ) {
                    if (description != null) {
                        Text(
                            text = description,
                            color = colors.textSecondary,
                            fontSize = metrics.fontSizeLg,
                        )
                    }
                    state.pendingFans.forEach { (fan, targetConfig) ->
                        PendingFanDiffCard(
                            fan = fan,
                            targetConfig = targetConfig,
                            sensors = state.sensors,
                            hasPump = hasPump,
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun defaultCoolingPin(
    fan: FanItem,
    hasPump: Boolean,
): String =
    when (fan.telemetry.kind) {
        CoolingChannelKind.PUMP -> {
            stringResource(Res.string.d5_pump_pin)
        }

        CoolingChannelKind.FAN -> {
            if (fan.channel == 1 && hasPump) {
                stringResource(Res.string.d5_fan_pin)
            } else {
                stringResource(Res.string.fan_channel_pin, fan.channel + 1)
            }
        }
    }

@Composable
fun FansPageScaffold(
    detailContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    selectorHeaderTrailing: (@Composable RowScope.() -> Unit)? = null,
    selectorContent: @Composable () -> Unit,
) {
    ChannelPageScaffold(
        title = stringResource(Res.string.fans_screen_title),
        subtitle = stringResource(Res.string.fans_screen_subtitle),
        selectorContent = {
            ChannelSelectorSection(
                title = stringResource(Res.string.fan_channels_header),
                trailing = selectorHeaderTrailing,
                content = selectorContent,
            )
        },
        detailContent = detailContent,
        scrollState = scrollState,
        modifier = modifier,
    )
}

@Composable
fun FanSelectionTile(
    name: String,
    rpm: Int?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pinLabel: String? = null,
    icon: Painter = painterResource(Res.drawable.ic_fan),
    pwmPercent: Double?,
    hasPendingChanges: Boolean = false,
    onDoubleClick: (() -> Unit)? = null,
) {
    val colors = OpenAquaTheme.colors
    val metrics = ChannelSelectionTileDefaults.metrics()
    val isDisconnected = rpm == null
    val fillFraction =
        if (isDisconnected) {
            0f
        } else {
            (pwmPercent?.let { (it / 100.0).toFloat() } ?: (if (rpm > 0) 0.5f else 0f)).coerceIn(0f, 1f)
        }

    val valueText =
        rpm?.let {
            stringResource(Res.string.fan_rpm_value, it.coerceAtLeast(0))
        } ?: stringResource(Res.string.fan_rpm_short_disconnected)

    val secondaryValueText =
        if (!isDisconnected && pwmPercent != null) {
            stringResource(Res.string.fan_pwm_value, "%.0f".format(pwmPercent))
        } else {
            null
        }

    ChannelSelectionCard(
        name = name,
        badgeText = pinLabel,
        valueText = valueText,
        secondaryValueText = secondaryValueText,
        selected = selected,
        hasPendingChanges = hasPendingChanges,
        onClick = onClick,
        onDoubleClick = onDoubleClick,
        fillFraction = fillFraction,
        fillColor = colors.primary,
        modifier = modifier,
        metrics = metrics,
        icon = {
            Icon(
                painter = icon,
                contentDescription = name,
                tint =
                    if (selected) {
                        colors.primaryBright
                    } else if (!isDisconnected && rpm > 0) {
                        CoolantTeal
                    } else {
                        colors.textMuted
                    },
                modifier = Modifier.size(metrics.iconSize),
            )
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FanChannelDetailCard(
    name: String,
    pinLabel: String,
    fan: FanItem,
    draft: FanDraft,
    allFans: List<FanItem>,
    sensors: List<SensorItem>,
    isModified: Boolean,
    pendingFansCount: Int,
    onCurveStudioEvent: (CurveStudioEvent) -> Unit,
    onLimitsEvent: (FanLimitsEvent) -> Unit,
    onDiscard: () -> Unit,
    onRequestFlash: () -> Unit,
    modifier: Modifier = Modifier,
    hideDisconnectedSensors: Boolean = false,
    onRenameClick: (() -> Unit)? = null,
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics
    val pendingActions: @Composable () -> Unit = {
        if (isModified) {
            OpenAquaOutlinedButton(
                text = stringResource(Res.string.curve_action_discard),
                onClick = onDiscard,
            )
        }

        if (fan.isConfigurable && pendingFansCount > 0) {
            val flashLabel =
                if (pendingFansCount > 1) {
                    stringResource(Res.string.curve_action_flash_all, pendingFansCount)
                } else {
                    stringResource(Res.string.curve_action_apply)
                }

            OpenAquaButton(
                text = flashLabel,
                onClick = onRequestFlash,
            )
        }
    }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(metrics.radiusLarge))
                .background(colors.surfaceLow)
                .border(metrics.strokeThin, colors.borderOutline, RoundedCornerShape(metrics.radiusLarge))
                .padding(metrics.spacingXxl),
        verticalArrangement = Arrangement.spacedBy(metrics.spacingLg),
    ) {
        ChannelDetailHeader(
            icon =
                if (fan.telemetry.kind == CoolingChannelKind.PUMP) {
                    painterResource(Res.drawable.ic_speed)
                } else {
                    painterResource(Res.drawable.ic_tune)
                },
            title = stringResource(Res.string.fan_settings_title, name),
            subtitle = stringResource(Res.string.fan_hardware_pin, pinLabel),
            trailingContent = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(metrics.spacingSm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!fan.isPresetControlled) pendingActions()

                    if (onRenameClick != null) {
                        OpenAquaOutlinedButton(
                            text = stringResource(Res.string.action_rename),
                            icon = painterResource(Res.drawable.ic_edit),
                            onClick = onRenameClick,
                        )
                    }
                }
            },
        )

        if (fan.isPresetControlled && (isModified || pendingFansCount > 0)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(metrics.spacingSm),
                verticalArrangement = Arrangement.spacedBy(metrics.spacingSm),
            ) {
                pendingActions()
            }
        }

        // Live metrics telemetry
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(metrics.spacingMd),
            verticalArrangement = Arrangement.spacedBy(metrics.spacingMd),
        ) {
            when (val tel = fan.telemetry) {
                is CoolingChannelTelemetry.Connected -> {
                    FanMetricCard(
                        label = stringResource(Res.string.metric_speed),
                        value = stringResource(Res.string.fan_rpm_value, tel.rpm),
                    )
                    (tel.outputPercent ?: tel.pwmPercent)?.let { percent ->
                        FanMetricCard(
                            label =
                                stringResource(
                                    if (tel.outputPercent != null) Res.string.metric_output_level else Res.string.metric_pwm_duty,
                                ),
                            value = stringResource(Res.string.fan_pwm_value, "%.1f".format(percent)),
                        )
                    }
                    FanMetricCard(
                        label = stringResource(Res.string.metric_voltage),
                        value = stringResource(Res.string.fan_voltage_value, "%.2f".format(tel.voltageVolts)),
                    )
                    tel.currentAmps?.let { currentAmps ->
                        FanMetricCard(
                            label = stringResource(Res.string.metric_current),
                            value = stringResource(Res.string.fan_current_value, "%.3f".format(currentAmps)),
                        )
                    }
                    tel.powerWatts?.let { powerWatts ->
                        FanMetricCard(
                            label = stringResource(Res.string.metric_power),
                            value = stringResource(Res.string.fan_power_value, "%.2f".format(powerWatts)),
                        )
                    }
                }

                is CoolingChannelTelemetry.Disconnected -> {
                    FanMetricCard(
                        label = stringResource(Res.string.metric_speed),
                        value = stringResource(Res.string.fan_disconnected),
                    )
                }
            }
        }

        if (fan.isConfigurable) {
            CurveStudio(
                fan = fan,
                draft = draft,
                allFans = allFans,
                sensors = sensors,
                onEvent = onCurveStudioEvent,
                hideDisconnectedSensors = hideDisconnectedSensors,
            )
            if (!fan.isPresetControlled || draft !is FanDraft.Fixed) {
                FanLimitsCard(
                    fan = fan,
                    draft = draft,
                    onLimitsEvent = onLimitsEvent,
                )
            }
        } else {
            Text(
                text = stringResource(Res.string.fan_read_only_notice),
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun FanMetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    MetricCard(
        label = label,
        value = value,
        modifier = modifier,
    )
}

@Composable
fun FansTabContent(
    deviceId: DeviceId,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
) = FansTabContent(
    viewModel = rememberViewModel(arg = deviceId),
    modifier = modifier,
    scrollState = scrollState,
)

@Composable
fun FansTabContent(
    viewModel: FansViewModel,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
) {
    val state by viewModel.state.collectAsState()

    when (val s = state) {
        FansUiState.Loading -> {
            DeviceLoadingContent(modifier)
        }

        is FansUiState.Ready -> {
            FansContent(
                state = s,
                onEvent = viewModel::onEvent,
                modifier = modifier,
                scrollState = scrollState,
            )
        }
    }
}

@Composable
private fun PendingFanDiffCard(
    fan: FanItem,
    targetConfig: FanChannelConfig,
    sensors: List<SensorItem>,
    hasPump: Boolean = false,
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics

    val fanName = fan.resolveName(hasPump)

    val icon =
        if (fan.telemetry.kind == CoolingChannelKind.PUMP) {
            painterResource(Res.drawable.ic_speed)
        } else {
            painterResource(Res.drawable.ic_fan)
        }

    val summary =
        when (targetConfig) {
            is FixedFanConfig -> {
                stringResource(
                    if (fan.isPresetControlled) Res.string.fan_diff_summary_preset else Res.string.fan_diff_summary_fixed,
                    targetConfig.powerPercent.roundToInt(),
                )
            }

            is AutoCurveFanConfig -> {
                val sensorName =
                    sensors.firstOrNull { it.channel == targetConfig.sensorIndex }?.resolveName()
                        ?: stringResource(Res.string.sensor_channel_name, targetConfig.sensorIndex + 1)
                stringResource(
                    Res.string.fan_diff_summary_auto_curve,
                    sensorName,
                    targetConfig.tMin.roundToInt(),
                    targetConfig.tMax.roundToInt(),
                    targetConfig.pMin.roundToInt(),
                    targetConfig.pMax.roundToInt(),
                )
            }

            is CurveFanConfig -> {
                val sensorName =
                    sensors.firstOrNull { it.channel == targetConfig.sensorIndex }?.resolveName()
                        ?: stringResource(Res.string.sensor_channel_name, targetConfig.sensorIndex + 1)
                stringResource(
                    Res.string.fan_diff_summary_custom_curve,
                    sensorName,
                    targetConfig.points.size,
                )
            }

            is TargetTempFanConfig -> {
                val sensorName =
                    sensors.firstOrNull { it.channel == targetConfig.sensorIndex }?.resolveName()
                        ?: stringResource(Res.string.sensor_channel_name, targetConfig.sensorIndex + 1)
                stringResource(
                    Res.string.fan_diff_summary_target_temp,
                    sensorName,
                    "%.1f".format(targetConfig.targetTempCelsius),
                )
            }

            is CopyFanConfig -> {
                val sourceFanName =
                    stringResource(Res.string.fan_channel_name, targetConfig.sourceChannel + 1)
                stringResource(
                    Res.string.fan_diff_summary_copy_fan,
                    sourceFanName,
                )
            }

            else -> {
                stringResource(Res.string.fan_diff_summary_custom)
            }
        }

    val limits = targetConfig.limits
    val initialLimits = fan.config.limits
    val limitsModified = !fan.isPresetControlled && initialLimits != limits

    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(metrics.radiusSmall))
                .background(colors.surfaceLowest)
                .border(metrics.strokeThin, colors.borderOutline, RoundedCornerShape(metrics.radiusSmall))
                .padding(metrics.spacingMd),
        verticalArrangement = Arrangement.spacedBy(metrics.spacingXs),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(metrics.spacingSm),
        ) {
            Icon(
                painter = icon,
                contentDescription = null,
                tint = colors.primaryBright,
                modifier = Modifier.size(metrics.iconSm),
            )
            Text(
                text = fanName,
                color = colors.textPrimary,
                fontSize = metrics.fontSizeLg,
                fontWeight = FontWeight.Bold,
            )
            if (limitsModified) {
                Box(
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(metrics.radiusXs))
                            .background(colors.surfaceHigh)
                            .border(metrics.strokeThin, colors.primaryBright, RoundedCornerShape(metrics.radiusXs))
                            .padding(horizontal = metrics.spacingXs, vertical = metrics.spacingXs),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(Res.string.fan_limits_badge_modified),
                        color = colors.primaryBright,
                        fontSize = metrics.fontSizeXs,
                        fontWeight = FontWeight.Bold,
                        lineHeight = metrics.lineHeightXs,
                    )
                }
            }
        }

        Text(
            text = summary,
            color = colors.textMuted,
            fontSize = metrics.fontSizeSm,
            fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
            modifier = Modifier.padding(start = metrics.iconSm + metrics.spacingSm),
            softWrap = true,
        )

        if (limitsModified) {
            HorizontalDivider(
                color = colors.borderOutline,
                modifier = Modifier.padding(start = metrics.iconSm + metrics.spacingSm),
            )

            val minPowerText =
                if (initialLimits.minPowerPercent != limits.minPowerPercent) {
                    stringResource(
                        Res.string.fan_limits_diff_min_changed,
                        initialLimits.minPowerPercent.roundToInt(),
                        limits.minPowerPercent.roundToInt(),
                    )
                } else {
                    stringResource(
                        Res.string.fan_limits_diff_min,
                        limits.minPowerPercent.roundToInt(),
                    )
                }

            val maxPowerText =
                if (initialLimits.maxPowerPercent != limits.maxPowerPercent) {
                    stringResource(
                        Res.string.fan_limits_diff_max_changed,
                        initialLimits.maxPowerPercent.roundToInt(),
                        limits.maxPowerPercent.roundToInt(),
                    )
                } else {
                    stringResource(
                        Res.string.fan_limits_diff_max,
                        limits.maxPowerPercent.roundToInt(),
                    )
                }

            val limitsPowerSummary =
                "${stringResource(Res.string.fan_limits_diff_power_header)}$minPowerText • $maxPowerText"

            val fallbackText =
                if (initialLimits.fallbackPowerPercent != limits.fallbackPowerPercent) {
                    stringResource(
                        Res.string.fan_limits_diff_fallback_changed,
                        initialLimits.fallbackPowerPercent.roundToInt(),
                        limits.fallbackPowerPercent.roundToInt(),
                    )
                } else {
                    stringResource(
                        Res.string.fan_limits_diff_fallback,
                        limits.fallbackPowerPercent.roundToInt(),
                    )
                }

            val boostTag = stringResource(Res.string.fan_limits_diff_boost_tag)
            val holdTag = stringResource(Res.string.fan_limits_diff_hold_tag)

            val limitsSafetySummary =
                buildString {
                    append(fallbackText)
                    if (limits.startBoost) append(" • $boostTag")
                    if (limits.holdMinPower) append(" • $holdTag")
                }

            Column(
                modifier = Modifier.padding(start = metrics.iconSm + metrics.spacingSm),
                verticalArrangement = Arrangement.spacedBy(metrics.spacingXs),
            ) {
                Text(
                    text = limitsPowerSummary,
                    color = colors.primaryBright,
                    fontSize = metrics.fontSizeSm,
                    fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
                    softWrap = true,
                )
                Text(
                    text = limitsSafetySummary,
                    color = colors.primaryBright,
                    fontSize = metrics.fontSizeSm,
                    fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
                    softWrap = true,
                )
            }
        }
    }
}
