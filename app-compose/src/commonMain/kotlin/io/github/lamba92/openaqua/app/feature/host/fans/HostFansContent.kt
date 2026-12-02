package io.github.lamba92.openaqua.app.feature.host.fans

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lamba92.openaqua.app.di.rememberViewModel
import io.github.lamba92.openaqua.app.feature.device.common.ChannelName
import io.github.lamba92.openaqua.app.feature.device.fans.FanSelectionTile
import io.github.lamba92.openaqua.app.model.HostFanConfig
import io.github.lamba92.openaqua.app.model.VirtualSensorFeedSource
import io.github.lamba92.openaqua.app.theme.OpenAquaTheme
import io.github.lamba92.openaqua.app.ui.components.AutoCurveParameterControls
import io.github.lamba92.openaqua.app.ui.components.ChannelDetailHeader
import io.github.lamba92.openaqua.app.ui.components.ChannelPageScaffold
import io.github.lamba92.openaqua.app.ui.components.CurveModePill
import io.github.lamba92.openaqua.app.ui.components.CurveSensorOption
import io.github.lamba92.openaqua.app.ui.components.CurveSensorSelectorRow
import io.github.lamba92.openaqua.app.ui.components.CurveStudioContainer
import io.github.lamba92.openaqua.app.ui.components.CurveVisualizerGraph
import io.github.lamba92.openaqua.app.ui.components.FixedModeControls
import io.github.lamba92.openaqua.app.ui.components.MetricCard
import io.github.lamba92.openaqua.app.ui.components.OpenAquaButton
import io.github.lamba92.openaqua.app.ui.components.OpenAquaOutlinedButton
import io.github.lamba92.openaqua.app.ui.components.RenameDialog
import io.github.lamba92.openaqua.app.ui.components.VisibilityEmptyState
import io.github.lamba92.openaqua.app.ui.components.VisibilityFilterChip
import io.github.lamba92.openaqua.app.ui.components.evaluateCurvePointsAt
import io.github.lamba92.openaqua.app.util.format
import io.github.lamba92.openaqua.model.device.CurveMath
import io.github.lamba92.openaqua.model.host.HostFanTelemetry
import io.github.lamba92.openaqua.model.host.HostSensorId
import open_aqua.app_compose.generated.resources.Res
import open_aqua.app_compose.generated.resources.action_rename
import open_aqua.app_compose.generated.resources.curve_action_discard
import open_aqua.app_compose.generated.resources.fan_disconnected
import open_aqua.app_compose.generated.resources.fan_hardware_pin
import open_aqua.app_compose.generated.resources.fan_mode_auto_curve
import open_aqua.app_compose.generated.resources.fan_mode_fixed
import open_aqua.app_compose.generated.resources.fan_rpm_short_disconnected
import open_aqua.app_compose.generated.resources.fan_rpm_value
import open_aqua.app_compose.generated.resources.fan_settings_title
import open_aqua.app_compose.generated.resources.host_fan_action_apply
import open_aqua.app_compose.generated.resources.host_fan_action_apply_all
import open_aqua.app_compose.generated.resources.host_fan_mode_follow_bios
import open_aqua.app_compose.generated.resources.host_fan_mode_follow_bios_desc
import open_aqua.app_compose.generated.resources.host_fan_read_only_notice
import open_aqua.app_compose.generated.resources.host_fan_status_bios
import open_aqua.app_compose.generated.resources.host_fan_status_read_only
import open_aqua.app_compose.generated.resources.host_fan_status_software
import open_aqua.app_compose.generated.resources.host_fans_channels_header
import open_aqua.app_compose.generated.resources.host_fans_screen_subtitle
import open_aqua.app_compose.generated.resources.host_fans_screen_title
import open_aqua.app_compose.generated.resources.ic_edit
import open_aqua.app_compose.generated.resources.ic_tune
import open_aqua.app_compose.generated.resources.metric_pwm_duty
import open_aqua.app_compose.generated.resources.metric_speed
import open_aqua.app_compose.generated.resources.rename_dialog_title
import open_aqua.app_compose.generated.resources.visibility_no_fans_visible
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

@Composable
fun HostFansTabContent(
    scrollState: ScrollState = rememberScrollState(),
    modifier: Modifier = Modifier,
    viewModel: HostFansViewModel = rememberViewModel(),
) {
    val state by viewModel.state.collectAsState()
    when (val s = state) {
        HostFansUiState.Loading -> {
            Box(
                modifier = modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = OpenAquaTheme.colors.primaryBright,
                    modifier = Modifier.size(48.dp),
                )
            }
        }

        is HostFansUiState.Ready -> {
            HostFansContent(
                state = s,
                onEvent = viewModel::onEvent,
                scrollState = scrollState,
                modifier = modifier,
            )
        }
    }
}

@Composable
fun HostFansContent(
    state: HostFansUiState.Ready,
    onEvent: (HostFansUiEvent) -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
) {
    val isFanHidden =
        remember<(HostFanItem) -> Boolean>(state.hideDisconnectedFans) {
            { item -> state.hideDisconnectedFans && item.telemetry is HostFanTelemetry.Disconnected }
        }

    val hiddenCount =
        remember(state.fans) {
            state.fans.count { it.telemetry is HostFanTelemetry.Disconnected }
        }

    val displayedFans =
        remember(state.fans, state.hideDisconnectedFans) {
            when {
                state.hideDisconnectedFans -> state.fans.filterNot(isFanHidden)
                else -> state.fans
            }
        }

    val fansByDevice =
        remember(displayedFans) {
            displayedFans.groupBy { it.deviceName }
        }

    val selectedFan =
        displayedFans.firstOrNull { it.id == state.selectedFanId }
            ?: displayedFans.firstOrNull()
            ?: state.fans.firstOrNull()

    var renamingFan by remember { mutableStateOf<HostFanItem?>(null) }
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics

    ChannelPageScaffold(
        title = stringResource(Res.string.host_fans_screen_title),
        subtitle = stringResource(Res.string.host_fans_screen_subtitle),
        modifier = modifier,
        scrollState = scrollState,
        selectorContent = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = metrics.spacingXxl),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.host_fans_channels_header),
                    color = colors.primary,
                    fontSize = metrics.channelSelectionTile.badgeTextSize,
                    lineHeight = metrics.channelSelectionTile.badgeLineHeight,
                    fontWeight = FontWeight.Bold,
                    fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
                )
                if (hiddenCount > 0) {
                    VisibilityFilterChip(
                        hiddenCount = hiddenCount,
                        showingAll = !state.hideDisconnectedFans,
                        onClick = { onEvent(HostFansUiEvent.ToggleHideDisconnectedFans) },
                    )
                }
            }

            fansByDevice.forEach { (deviceName, deviceFans) ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(metrics.spacingSm),
                ) {
                    if (deviceName.isNotBlank()) {
                        Text(
                            text = deviceName,
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = metrics.spacingXxl),
                        )
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = metrics.spacingXxl),
                        horizontalArrangement = Arrangement.spacedBy(metrics.spacingMd),
                        verticalArrangement = Arrangement.spacedBy(metrics.spacingMd),
                    ) {
                        deviceFans.forEach { fan ->
                            val name = fan.resolveName()
                            val pinLabel =
                                if (fan.customName is ChannelName.Custom) {
                                    fan.defaultName
                                } else {
                                    null
                                }
                            val (rpm, pwmPercent) =
                                when (val tel = fan.telemetry) {
                                    is HostFanTelemetry.Controllable -> tel.rpm to tel.pwmPercent
                                    is HostFanTelemetry.ReadOnly -> tel.rpm to null
                                    is HostFanTelemetry.Disconnected -> null to null
                                }
                            val hasPending = state.isFanModified(fan)
                            FanSelectionTile(
                                name = name,
                                pinLabel = pinLabel,
                                rpm = rpm,
                                pwmPercent = pwmPercent,
                                selected = fan.id == selectedFan?.id,
                                hasPendingChanges = hasPending,
                                onClick = { onEvent(HostFansUiEvent.SelectFan(fan.id)) },
                                onDoubleClick = { renamingFan = fan },
                            )
                        }
                    }
                }
            }
        },
        detailContent = {
            if (displayedFans.isEmpty()) {
                VisibilityEmptyState(
                    message = stringResource(Res.string.visibility_no_fans_visible),
                    onShowAll = { onEvent(HostFansUiEvent.ToggleHideDisconnectedFans) },
                )
            } else if (selectedFan != null) {
                val effectiveConfig = state.fanDrafts[selectedFan.id] ?: selectedFan.config
                val isModified = state.isFanModified(selectedFan)

                HostFanDetailCard(
                    fan = selectedFan,
                    activeConfig = effectiveConfig,
                    availableSensors = state.availableSensors,
                    isModified = isModified,
                    pendingFansCount = state.pendingFans.size,
                    onUpdateConfig = { onEvent(HostFansUiEvent.UpdateDraftConfig(selectedFan.id, it)) },
                    onDiscard = { onEvent(HostFansUiEvent.DiscardFanDraft(selectedFan.id)) },
                    onApply = { onEvent(HostFansUiEvent.ApplyChanges) },
                    onRenameClick = { renamingFan = selectedFan },
                    hideDisconnectedSensors = state.hideDisconnectedSensors,
                    onToggleHideSensors = { onEvent(HostFansUiEvent.ToggleHideDisconnectedSensors) },
                )
            }
        },
    )

    val activeRenamingFan = renamingFan
    if (activeRenamingFan != null) {
        RenameDialog(
            title = stringResource(Res.string.rename_dialog_title, activeRenamingFan.resolveName()),
            initialValue = activeRenamingFan.customName,
            icon = painterResource(Res.drawable.ic_edit),
            onConfirm = { newName ->
                val nameString = if (newName is io.github.lamba92.openaqua.app.feature.device.common.ChannelName.Custom) newName.value else null
                onEvent(HostFansUiEvent.RenameFan(activeRenamingFan.id, nameString))
                renamingFan = null
            },
            onDismiss = { renamingFan = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HostFanDetailCard(
    fan: HostFanItem,
    activeConfig: HostFanConfig,
    availableSensors: List<AvailableSensorItem>,
    isModified: Boolean,
    pendingFansCount: Int,
    onUpdateConfig: (HostFanConfig) -> Unit,
    onDiscard: () -> Unit,
    onApply: () -> Unit,
    onRenameClick: () -> Unit,
    modifier: Modifier = Modifier,
    hideDisconnectedSensors: Boolean = false,
    onToggleHideSensors: () -> Unit = {},
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics
    val displayName = fan.resolveName()
    val pinLabel = fan.deviceName.ifBlank { fan.id.value }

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
            icon = painterResource(Res.drawable.ic_tune),
            title = stringResource(Res.string.fan_settings_title, displayName),
            subtitle = stringResource(Res.string.fan_hardware_pin, pinLabel),
            trailingContent = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(metrics.spacingSm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (fan.isControllable) {
                        if (isModified) {
                            OpenAquaOutlinedButton(
                                text = stringResource(Res.string.curve_action_discard),
                                onClick = onDiscard,
                            )
                        }

                        if (pendingFansCount > 0) {
                            val applyLabel =
                                if (pendingFansCount > 1) {
                                    stringResource(Res.string.host_fan_action_apply_all, pendingFansCount)
                                } else {
                                    stringResource(Res.string.host_fan_action_apply)
                                }
                            OpenAquaButton(
                                text = applyLabel,
                                onClick = onApply,
                            )
                        }
                    }

                    OpenAquaOutlinedButton(
                        text = stringResource(Res.string.action_rename),
                        icon = painterResource(Res.drawable.ic_edit),
                        onClick = onRenameClick,
                    )
                }
            },
        )

        // Live Metrics Row
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(metrics.spacingMd),
            verticalArrangement = Arrangement.spacedBy(metrics.spacingMd),
        ) {
            val (rpmText, pwmText, modeBadge) =
                when (val tel = fan.telemetry) {
                    is HostFanTelemetry.Controllable -> {
                        val rpm = stringResource(Res.string.fan_rpm_value, tel.rpm)
                        val pwm = "${tel.pwmPercent.roundToInt()}%"
                        val mode =
                            if (tel.isFollowingBiosCurve) {
                                stringResource(Res.string.host_fan_status_bios)
                            } else {
                                stringResource(Res.string.host_fan_status_software)
                            }
                        Triple(rpm, pwm, mode)
                    }

                    is HostFanTelemetry.ReadOnly -> {
                        val rpm = stringResource(Res.string.fan_rpm_value, tel.rpm)
                        Triple(rpm, null, stringResource(Res.string.host_fan_status_read_only))
                    }

                    is HostFanTelemetry.Disconnected -> {
                        val status =
                            if (!fan.isControllable) {
                                stringResource(Res.string.host_fan_status_read_only)
                            } else {
                                stringResource(Res.string.fan_disconnected)
                            }
                        Triple(stringResource(Res.string.fan_rpm_short_disconnected), null, status)
                    }
                }

            MetricCard(
                label = stringResource(Res.string.metric_speed),
                value = rpmText,
            )

            if (pwmText != null) {
                MetricCard(
                    label = stringResource(Res.string.metric_pwm_duty),
                    value = pwmText,
                )
            }

            MetricCard(
                label = "Hardware Mode",
                value = modeBadge,
            )
        }

        HorizontalDivider(color = colors.borderOutline.copy(alpha = 0.5f))

        // Read-only notice or Curve Studio
        if (!fan.isControllable) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(metrics.radiusSmall))
                        .background(colors.surfaceLowest)
                        .border(metrics.strokeThin, colors.borderOutline, RoundedCornerShape(metrics.radiusSmall))
                        .padding(metrics.spacingLg),
            ) {
                Text(
                    text = stringResource(Res.string.host_fan_read_only_notice),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                )
            }
        } else {
            HostCurveStudio(
                fan = fan,
                currentConfig = fan.config,
                activeConfig = activeConfig,
                availableSensors = availableSensors,
                onUpdateConfig = onUpdateConfig,
                hideDisconnectedSensors = hideDisconnectedSensors,
                onToggleHideSensors = onToggleHideSensors,
            )
        }
    }
}

@Composable
private fun HostCurveStudio(
    fan: HostFanItem,
    currentConfig: HostFanConfig,
    activeConfig: HostFanConfig,
    availableSensors: List<AvailableSensorItem>,
    onUpdateConfig: (HostFanConfig) -> Unit,
    modifier: Modifier = Modifier,
    hideDisconnectedSensors: Boolean = false,
    onToggleHideSensors: () -> Unit = {},
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics

    var preferredSensorSource by remember(fan.id) {
        val initialSource =
            (currentConfig as? HostFanConfig.AutoCurve)?.sensorSource
                ?: availableSensors.firstOrNull { it.currentTempCelsius != null }?.source
                ?: availableSensors.firstOrNull()?.source
        mutableStateOf(initialSource)
    }

    CurveStudioContainer(
        modifier = modifier,
        modePills = {
            CurveModePill(
                label = stringResource(Res.string.host_fan_mode_follow_bios),
                isSelected = activeConfig is HostFanConfig.FollowBios,
                onClick = { onUpdateConfig(HostFanConfig.FollowBios) },
            )
            CurveModePill(
                label = stringResource(Res.string.fan_mode_fixed),
                isSelected = activeConfig is HostFanConfig.Fixed,
                onClick = {
                    val fixed = (activeConfig as? HostFanConfig.Fixed) ?: HostFanConfig.Fixed(50.0)
                    onUpdateConfig(fixed)
                },
            )
            CurveModePill(
                label = stringResource(Res.string.fan_mode_auto_curve),
                isSelected = activeConfig is HostFanConfig.AutoCurve,
                onClick = {
                    val currentAuto = activeConfig as? HostFanConfig.AutoCurve
                    val defaultSource =
                        preferredSensorSource
                            ?: availableSensors.firstOrNull { it.currentTempCelsius != null }?.source
                            ?: availableSensors.firstOrNull()?.source
                            ?: VirtualSensorFeedSource.Host(HostSensorId("default"))
                    onUpdateConfig(currentAuto ?: HostFanConfig.AutoCurve(sensorSource = defaultSource))
                },
            )
        },
    ) {
        when (activeConfig) {
            HostFanConfig.FollowBios -> {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(metrics.radiusSmall))
                            .background(colors.surfaceLowest)
                            .border(metrics.strokeThin, colors.borderOutline, RoundedCornerShape(metrics.radiusSmall))
                            .padding(metrics.spacingLg),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(Res.string.host_fan_mode_follow_bios),
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                        )
                        Text(
                            text = stringResource(Res.string.host_fan_mode_follow_bios_desc),
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                        )
                    }
                }
            }

            is HostFanConfig.Fixed -> {
                val fixedLiveSensor =
                    (currentConfig as? HostFanConfig.AutoCurve)?.let { auto ->
                        availableSensors.firstOrNull { it.source == auto.sensorSource }
                    } ?: availableSensors.firstOrNull { it.source == preferredSensorSource }
                        ?: availableSensors.firstOrNull { it.currentTempCelsius != null }
                        ?: availableSensors.firstOrNull()

                FixedModeControls(
                    powerPercent = activeConfig.pwmPercent,
                    onPowerChange = { onUpdateConfig(HostFanConfig.Fixed(it)) },
                )

                HostCurveVisualizerGraph(
                    currentConfig = currentConfig,
                    draftConfig = activeConfig,
                    liveTemp = fixedLiveSensor?.currentTempCelsius,
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                )
            }

            is HostFanConfig.AutoCurve -> {
                val selectedSensor = availableSensors.firstOrNull { it.source == activeConfig.sensorSource }
                Column(verticalArrangement = Arrangement.spacedBy(metrics.spacingMd)) {
                    CurveSensorSelectorRow(
                        subtitle = "Source temperature sensor driving the software fan curve",
                        options = availableSensors.toHostCurveSensorOptions(),
                        selectedKey = activeConfig.sensorSource,
                        onSelect = {
                            preferredSensorSource = it
                            onUpdateConfig(activeConfig.copy(sensorSource = it))
                        },
                        hideDisconnectedSensors = hideDisconnectedSensors,
                        onToggleHideSensors = onToggleHideSensors,
                    )

                    HostCurveVisualizerGraph(
                        currentConfig = currentConfig,
                        draftConfig = activeConfig,
                        liveTemp = selectedSensor?.currentTempCelsius,
                        modifier = Modifier.fillMaxWidth().height(260.dp),
                    )

                    HorizontalDivider(color = colors.borderOutline.copy(alpha = 0.3f))

                    AutoCurveParameterControls(
                        tMin = activeConfig.tMin,
                        tMax = activeConfig.tMax,
                        pMin = activeConfig.pMin,
                        pMax = activeConfig.pMax,
                        shape = activeConfig.shape,
                        onTMinChange = { newTMin ->
                            val (min, max) = CurveMath.adjustTMin(newTMin, activeConfig.tMax, maxAllowed = 95.0)
                            onUpdateConfig(activeConfig.copy(tMin = min, tMax = max))
                        },
                        onTMaxChange = { newTMax ->
                            val (min, max) = CurveMath.adjustTMax(newTMax, activeConfig.tMin, minAllowed = 10.0)
                            onUpdateConfig(activeConfig.copy(tMin = min, tMax = max))
                        },
                        onPMinChange = { onUpdateConfig(activeConfig.copy(pMin = it)) },
                        onPMaxChange = { onUpdateConfig(activeConfig.copy(pMax = it)) },
                        onShapeChange = { onUpdateConfig(activeConfig.copy(shape = it)) },
                        tMaxRange = 15f..95f,
                    )
                }
            }
        }
    }
}

private fun List<AvailableSensorItem>.toHostCurveSensorOptions() =
    map { sensor ->
        val temp = sensor.currentTempCelsius
        CurveSensorOption(
            key = sensor.source,
            label = if (temp != null) "${sensor.displayName} (%.1f°C)".format(temp) else sensor.displayName,
            isConnected = temp != null,
            canBeHidden = temp == null,
            isSelectable = true,
        )
    }

@Composable
private fun HostCurveVisualizerGraph(
    currentConfig: HostFanConfig,
    draftConfig: HostFanConfig,
    liveTemp: Double?,
    modifier: Modifier = Modifier,
) {
    val currentPoints = remember(currentConfig) { currentConfig.evaluatePoints() }
    val draftPoints = remember(draftConfig) { draftConfig.evaluatePoints() }
    val showCurrentCurve =
        remember(currentConfig, currentPoints, draftPoints) {
            currentConfig !is HostFanConfig.FollowBios && currentPoints != draftPoints
        }
    val draftNodes =
        remember(draftConfig) {
            when (draftConfig) {
                is HostFanConfig.AutoCurve -> {
                    CurveMath.generateCurve(
                        tMin = draftConfig.tMin,
                        tMax = draftConfig.tMax,
                        pMin = draftConfig.pMin,
                        pMax = draftConfig.pMax,
                        shape = draftConfig.shape,
                    )
                }

                else -> {
                    emptyList()
                }
            }
        }

    CurveVisualizerGraph(
        currentPoints = currentPoints,
        draftPoints = draftPoints,
        evaluateCurrentAt = { currentConfig.evaluateAt(it) },
        evaluateDraftAt = { draftConfig.evaluateAt(it) },
        showCurrentCurve = showCurrentCurve,
        liveTemp = liveTemp,
        modifier = modifier,
        draftNodes = draftNodes,
        tempRange = 10..95,
        xTicks = listOf(10, 20, 30, 40, 50, 60, 70, 80, 90),
    )
}

private fun HostFanConfig.evaluatePoints(): Map<Double, Double> {
    val result = mutableMapOf<Double, Double>()
    for (t in 10..95) {
        val temp = t.toDouble()
        result[temp] = evaluateAt(temp)
    }
    return result
}

private fun HostFanConfig.evaluateAt(temp: Double): Double =
    when (this) {
        HostFanConfig.FollowBios -> {
            50.0
        }

        is HostFanConfig.Fixed -> {
            pwmPercent
        }

        is HostFanConfig.AutoCurve -> {
            val points =
                CurveMath.generateCurve(
                    tMin = tMin,
                    tMax = tMax,
                    pMin = pMin,
                    pMax = pMax,
                    shape = shape,
                )
            evaluateCurvePointsAt(points, temp)
        }
    }.coerceIn(0.0, 100.0)
