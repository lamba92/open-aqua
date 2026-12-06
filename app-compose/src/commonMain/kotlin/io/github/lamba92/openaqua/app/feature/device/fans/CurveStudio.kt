package io.github.lamba92.openaqua.app.feature.device.fans

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lamba92.openaqua.app.feature.device.common.FanItem
import io.github.lamba92.openaqua.app.feature.device.common.SensorItem
import io.github.lamba92.openaqua.app.feature.device.common.canBeHidden
import io.github.lamba92.openaqua.app.feature.device.common.effectiveTempCelsius
import io.github.lamba92.openaqua.app.feature.device.common.resolveName
import io.github.lamba92.openaqua.app.theme.OpenAquaTheme
import io.github.lamba92.openaqua.app.ui.components.AutoCurveParameterControls
import io.github.lamba92.openaqua.app.ui.components.CurveModePill
import io.github.lamba92.openaqua.app.ui.components.CurveSensorOption
import io.github.lamba92.openaqua.app.ui.components.CurveSensorSelectorRow
import io.github.lamba92.openaqua.app.ui.components.CurveStudioContainer
import io.github.lamba92.openaqua.app.ui.components.CurveVisualizerGraph
import io.github.lamba92.openaqua.app.ui.components.FixedModeControls
import io.github.lamba92.openaqua.app.ui.components.evaluateCurvePointsAt
import io.github.lamba92.openaqua.app.util.format
import io.github.lamba92.openaqua.model.device.AutoCurveFanConfig
import io.github.lamba92.openaqua.model.device.CoolingChannelKind
import io.github.lamba92.openaqua.model.device.CopyFanConfig
import io.github.lamba92.openaqua.model.device.CurveFanConfig
import io.github.lamba92.openaqua.model.device.FanChannelConfig
import io.github.lamba92.openaqua.model.device.FixedFanConfig
import io.github.lamba92.openaqua.model.device.TargetTempFanConfig
import open_aqua.app_compose.generated.resources.Res
import open_aqua.app_compose.generated.resources.curve_copy_no_channels
import open_aqua.app_compose.generated.resources.curve_copy_source
import open_aqua.app_compose.generated.resources.curve_legend_destination
import open_aqua.app_compose.generated.resources.curve_legend_target
import open_aqua.app_compose.generated.resources.curve_target_temp
import open_aqua.app_compose.generated.resources.curve_target_temp_desc
import open_aqua.app_compose.generated.resources.curve_target_temp_explanation
import open_aqua.app_compose.generated.resources.curve_target_temp_range_error
import open_aqua.app_compose.generated.resources.fan_mode_auto_curve
import open_aqua.app_compose.generated.resources.fan_mode_copy_fan
import open_aqua.app_compose.generated.resources.fan_mode_fixed
import open_aqua.app_compose.generated.resources.fan_mode_target_temp
import open_aqua.app_compose.generated.resources.ic_arrow_drop_down
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun CurveStudio(
    fan: FanItem,
    draft: FanDraft,
    allFans: List<FanItem>,
    sensors: List<SensorItem>,
    onEvent: (CurveStudioEvent) -> Unit,
    modifier: Modifier = Modifier,
    hideDisconnectedSensors: Boolean = false,
) {
    val hasPump = remember(allFans) { allFans.any { it.telemetry.kind == CoolingChannelKind.PUMP } }
    val otherFans = remember(allFans, fan.channel) { allFans.filter { it.channel != fan.channel } }
    val draftConfig = remember(draft, allFans) { draft.toFanChannelConfig(allFans) }

    val activeSensor =
        remember(sensors, draft, draftConfig, allFans) {
            when (draft) {
                is FanDraft.AutoCurve -> {
                    sensors.firstOrNull { it.channel == draft.sensorIndex }
                }

                is FanDraft.TargetTemp -> {
                    sensors.firstOrNull { it.channel == draft.sensorIndex }
                }

                is FanDraft.Copy -> {
                    val sourceConfig = resolveEffectiveFanConfig(draftConfig, allFans)
                    val sensorIdx =
                        when (sourceConfig) {
                            is AutoCurveFanConfig -> sourceConfig.sensorIndex
                            is CurveFanConfig -> sourceConfig.sensorIndex
                            is TargetTempFanConfig -> sourceConfig.sensorIndex
                            else -> null
                        }
                    sensors.firstOrNull { it.channel == sensorIdx }
                }

                is FanDraft.Fixed -> {
                    val sensorIdx =
                        when (val currentCfg = resolveEffectiveFanConfig(fan.config, allFans)) {
                            is AutoCurveFanConfig -> currentCfg.sensorIndex
                            is CurveFanConfig -> currentCfg.sensorIndex
                            is TargetTempFanConfig -> currentCfg.sensorIndex
                            else -> null
                        }
                    sensors.firstOrNull { it.channel == sensorIdx }
                        ?: sensors.firstOrNull { it.effectiveTempCelsius != null }
                        ?: sensors.firstOrNull()
                }
            }
        }

    val liveTemp = activeSensor?.effectiveTempCelsius

    CurveStudioContainer(
        modifier = modifier,
        modePills = {
            CurveMode.entries
                .filter { mode ->
                    if (mode == CurveMode.COPY_FAN) otherFans.isNotEmpty() else true
                }.forEach { mode ->
                    val isSelected = mode == draft.mode
                    val label =
                        when (mode) {
                            CurveMode.FIXED -> stringResource(Res.string.fan_mode_fixed)
                            CurveMode.AUTO_CURVE -> stringResource(Res.string.fan_mode_auto_curve)
                            CurveMode.TARGET_TEMP -> stringResource(Res.string.fan_mode_target_temp)
                            CurveMode.COPY_FAN -> stringResource(Res.string.fan_mode_copy_fan)
                        }
                    CurveModePill(
                        label = label,
                        isSelected = isSelected,
                        onClick = { onEvent(CurveStudioEvent.ChangeMode(mode)) },
                    )
                }
        },
    ) {
        val resolvedCurrentConfig =
            remember(fan.config, allFans) {
                resolveEffectiveFanConfig(fan.config, allFans)
            }

        val resolvedDraftConfig =
            remember(draftConfig, allFans) {
                resolveEffectiveFanConfig(draftConfig, allFans)
            }

        val visualizerGraph = @Composable {
            DeviceCurveVisualizerGraph(
                currentConfig = resolvedCurrentConfig,
                draftConfig = resolvedDraftConfig ?: draftConfig,
                liveTemp = liveTemp,
                modifier = Modifier.fillMaxWidth().height(260.dp),
            )
        }

        // Mode Controls
        when (draft) {
            is FanDraft.Fixed -> {
                FixedModeControls(
                    powerPercent = draft.powerPercent,
                    onPowerChange = { onEvent(CurveStudioEvent.ChangeFixedPwm(it)) },
                    showDescription = !fan.isPresetControlled,
                )
                if (!fan.isPresetControlled) visualizerGraph()
            }

            is FanDraft.AutoCurve -> {
                AutoCurveModeControls(
                    sensors = sensors,
                    selectedSensorIndex = draft.sensorIndex,
                    onSelectSensor = { onEvent(CurveStudioEvent.ChangeSensorIndex(it)) },
                    tMin = draft.tMin,
                    tMax = draft.tMax,
                    pMin = draft.pMin,
                    pMax = draft.pMax,
                    shape = draft.shape,
                    onTMinChange = { onEvent(CurveStudioEvent.ChangeTMin(it)) },
                    onTMaxChange = { onEvent(CurveStudioEvent.ChangeTMax(it)) },
                    onPMinChange = { onEvent(CurveStudioEvent.ChangePMin(it)) },
                    onPMaxChange = { onEvent(CurveStudioEvent.ChangePMax(it)) },
                    onShapeChange = { onEvent(CurveStudioEvent.ChangeShape(it)) },
                    graphContent = visualizerGraph,
                    hideDisconnectedSensors = hideDisconnectedSensors,
                    onToggleHideSensors = { onEvent(CurveStudioEvent.ToggleHideDisconnectedSensors) },
                )
            }

            is FanDraft.TargetTemp -> {
                TargetTempModeControls(
                    sensors = sensors,
                    selectedSensorIndex = draft.sensorIndex,
                    onSelectSensor = { onEvent(CurveStudioEvent.ChangeSensorIndex(it)) },
                    targetTemp = draft.targetTempCelsius,
                    onTargetTempChange = { onEvent(CurveStudioEvent.ChangeTargetTemp(it)) },
                    hideDisconnectedSensors = hideDisconnectedSensors,
                    onToggleHideSensors = { onEvent(CurveStudioEvent.ToggleHideDisconnectedSensors) },
                )
            }

            is FanDraft.Copy -> {
                CopyFanModeControls(
                    otherFans = otherFans,
                    selectedSourceChannel = draft.sourceChannel,
                    onSelectSourceChannel = { onEvent(CurveStudioEvent.ChangeCopySource(it)) },
                    hasPump = hasPump,
                )
                visualizerGraph()
            }
        }
    }
}

@Composable
private fun AutoCurveModeControls(
    sensors: List<SensorItem>,
    selectedSensorIndex: Int,
    onSelectSensor: (Int) -> Unit,
    onToggleHideSensors: () -> Unit,
    tMin: Double,
    tMax: Double,
    pMin: Double,
    pMax: Double,
    shape: Double,
    onTMinChange: (Double) -> Unit,
    onTMaxChange: (Double) -> Unit,
    onPMinChange: (Double) -> Unit,
    onPMaxChange: (Double) -> Unit,
    onShapeChange: (Double) -> Unit,
    graphContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    hideDisconnectedSensors: Boolean = false,
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(metrics.spacingMd),
    ) {
        CurveSensorSelectorRow(
            subtitle = "Source temperature channel driving the auto curve",
            options = sensors.toCurveSensorOptions(),
            selectedKey = selectedSensorIndex,
            onSelect = onSelectSensor,
            hideDisconnectedSensors = hideDisconnectedSensors,
            onToggleHideSensors = onToggleHideSensors,
        )

        graphContent()

        HorizontalDivider(color = colors.borderOutline.copy(alpha = 0.3f))

        AutoCurveParameterControls(
            tMin = tMin,
            tMax = tMax,
            pMin = pMin,
            pMax = pMax,
            shape = shape,
            onTMinChange = onTMinChange,
            onTMaxChange = onTMaxChange,
            onPMinChange = onPMinChange,
            onPMaxChange = onPMaxChange,
            onShapeChange = onShapeChange,
        )
    }
}

@Composable
private fun TargetTempModeControls(
    sensors: List<SensorItem>,
    selectedSensorIndex: Int,
    onSelectSensor: (Int) -> Unit,
    onToggleHideSensors: () -> Unit,
    targetTemp: Double,
    onTargetTempChange: (Double) -> Unit,
    modifier: Modifier = Modifier,
    hideDisconnectedSensors: Boolean = false,
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics

    val minTemp = 20.0
    val maxTemp = 50.0

    var textInput by remember(targetTemp) { mutableStateOf(if (targetTemp % 1.0 == 0.0) targetTemp.toInt().toString() else targetTemp.toString()) }
    val parsedValue = textInput.toDoubleOrNull()
    val isOutOfRange = parsedValue != null && (parsedValue !in minTemp..maxTemp)
    val isInvalidFormat = textInput.isNotBlank() && parsedValue == null
    val hasError = isOutOfRange || isInvalidFormat

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(metrics.spacingMd),
    ) {
        // Explanation Card
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(metrics.radiusSmall))
                    .background(colors.surfaceLowest)
                    .border(metrics.strokeThin, colors.borderOutline, RoundedCornerShape(metrics.radiusSmall))
                    .padding(14.dp),
        ) {
            Text(
                text = stringResource(Res.string.curve_target_temp_explanation),
                color = colors.textSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }

        CurveSensorSelectorRow(
            subtitle = stringResource(Res.string.curve_target_temp_desc),
            options = sensors.toCurveSensorOptions(),
            selectedKey = selectedSensorIndex,
            onSelect = onSelectSensor,
            hideDisconnectedSensors = hideDisconnectedSensors,
            onToggleHideSensors = onToggleHideSensors,
        )

        HorizontalDivider(color = colors.borderOutline.copy(alpha = 0.3f))

        // Target Temperature Input Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(Res.string.curve_target_temp),
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${minTemp.toInt()}°C - ${maxTemp.toInt()}°C",
                    color = colors.textMuted,
                    fontSize = 11.sp,
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { input ->
                        val sanitized = input.replace(',', '.').filter { it.isDigit() || it == '.' }
                        if (sanitized.count { it == '.' } <= 1) {
                            textInput = sanitized
                            val parsed = sanitized.toDoubleOrNull()
                            if (parsed != null && parsed in minTemp..maxTemp) {
                                onTargetTempChange(parsed)
                            }
                        }
                    },
                    modifier = Modifier.width(130.dp),
                    singleLine = true,
                    isError = hasError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    suffix = {
                        Text(
                            text = "°C",
                            color = colors.textMuted,
                            fontSize = 13.sp,
                            fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
                        )
                    },
                    shape = RoundedCornerShape(metrics.radiusSmall),
                    colors =
                        OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primaryBright,
                            unfocusedBorderColor = colors.borderOutline,
                            errorBorderColor = colors.statusCritical,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            errorTextColor = colors.statusCritical,
                            cursorColor = colors.primaryBright,
                            focusedContainerColor = colors.surfaceLowest,
                            unfocusedContainerColor = colors.surfaceLowest,
                        ),
                )

                Text(
                    text =
                        stringResource(
                            Res.string.curve_target_temp_range_error,
                            minTemp.toInt().toString(),
                            maxTemp.toInt().toString(),
                        ),
                    color = if (hasError) colors.statusCritical else Color.Transparent,
                    fontSize = 11.sp,
                    modifier =
                        if (hasError) {
                            Modifier
                        } else {
                            Modifier.clearAndSetSemantics { }
                        },
                )
            }
        }
    }
}

@Composable
private fun List<SensorItem>.toCurveSensorOptions(): List<CurveSensorOption<Int>> =
    map { sensor ->
        val isConnected = sensor.effectiveTempCelsius != null
        CurveSensorOption(
            key = sensor.channel,
            label = sensorDisplayName(sensor),
            isConnected = isConnected,
            canBeHidden = sensor.canBeHidden,
            isSelectable = isConnected,
        )
    }

@Composable
private fun CopyFanModeControls(
    otherFans: List<FanItem>,
    selectedSourceChannel: Int,
    onSelectSourceChannel: (Int) -> Unit,
    modifier: Modifier = Modifier,
    hasPump: Boolean = false,
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics
    var expanded by remember { mutableStateOf(false) }

    val currentSource = otherFans.firstOrNull { it.channel == selectedSourceChannel }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(metrics.spacingSm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(Res.string.curve_copy_source),
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Clone the complete speed curve and settings from another channel",
                    color = colors.textMuted,
                    fontSize = 11.sp,
                )
            }

            if (otherFans.isEmpty()) {
                Text(
                    text = stringResource(Res.string.curve_copy_no_channels),
                    color = colors.textMuted,
                    fontSize = 12.sp,
                )
            } else {
                Box {
                    Row(
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(metrics.radiusSmall))
                                .background(colors.surfaceLowest)
                                .border(metrics.strokeThin, colors.borderOutline, RoundedCornerShape(metrics.radiusSmall))
                                .clickable { expanded = true }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = currentSource?.resolveName(hasPump) ?: "--",
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
                        )
                        Icon(
                            painter = painterResource(Res.drawable.ic_arrow_drop_down),
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier =
                            Modifier
                                .background(colors.surfaceHigh)
                                .border(metrics.strokeThin, colors.borderOutline),
                    ) {
                        otherFans.forEach { fan ->
                            val isSelected = fan.channel == selectedSourceChannel
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = fan.resolveName(hasPump),
                                        color = if (isSelected) colors.primaryBright else colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    onSelectSourceChannel(fan.channel)
                                    expanded = false
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceCurveVisualizerGraph(
    currentConfig: FanChannelConfig?,
    draftConfig: FanChannelConfig,
    liveTemp: Double?,
    modifier: Modifier = Modifier,
) {
    val currentPoints = remember(currentConfig) { currentConfig.evaluatePwmPoints() }
    val draftPoints = remember(draftConfig) { draftConfig.evaluatePwmPoints() }
    val isCurveModified = remember(currentPoints, draftPoints) { currentPoints != draftPoints }

    val draftNodes =
        remember(draftConfig) {
            when (draftConfig) {
                is AutoCurveFanConfig -> draftConfig.toCurveFanConfig().points
                is CurveFanConfig -> draftConfig.points
                else -> emptyList()
            }
        }

    val destinationLegendText =
        if (draftConfig is TargetTempFanConfig) {
            stringResource(Res.string.curve_legend_target, "%.1f".format(draftConfig.targetTempCelsius))
        } else {
            stringResource(Res.string.curve_legend_destination)
        }

    CurveVisualizerGraph(
        currentPoints = currentPoints,
        draftPoints = draftPoints,
        evaluateCurrentAt = { evaluatePwmAt(currentConfig, it) },
        evaluateDraftAt = { evaluatePwmAt(draftConfig, it) },
        showCurrentCurve = isCurveModified,
        liveTemp = liveTemp,
        modifier = modifier,
        draftNodes = draftNodes,
        destinationLegendText = destinationLegendText,
        targetTempMarkerCelsius = (draftConfig as? TargetTempFanConfig)?.targetTempCelsius,
        tempRange = 10..80,
    )
}

// Helpers for curve points evaluation across 10..80°C
private fun FanChannelConfig?.evaluatePwmPoints(): Map<Double, Double> {
    val result = mutableMapOf<Double, Double>()
    for (t in 10..80) {
        val temp = t.toDouble()
        result[temp] = evaluatePwmAt(this, temp)
    }
    return result
}

private fun evaluatePwmAt(
    config: FanChannelConfig?,
    temp: Double,
): Double =
    when (config) {
        is FixedFanConfig -> {
            config.powerPercent
        }

        is AutoCurveFanConfig -> {
            val points = config.toCurveFanConfig().points
            evaluateCurvePointsAt(points, temp)
        }

        is CurveFanConfig -> {
            evaluateCurvePointsAt(config.points, temp)
        }

        is TargetTempFanConfig -> {
            val diff = temp - config.targetTempCelsius
            (50.0 + diff * 15.0).coerceIn(0.0, 100.0)
        }

        else -> {
            0.0
        }
    }.coerceIn(0.0, 100.0)

private fun resolveEffectiveFanConfig(
    config: FanChannelConfig?,
    allFans: List<FanItem>,
): FanChannelConfig? {
    var current = config
    val visited = mutableSetOf<Int>()
    while (current is CopyFanConfig) {
        if (!visited.add(current.channel)) break
        val sourceFan = allFans.firstOrNull { it.channel == current.sourceChannel } ?: break
        current = sourceFan.config
    }
    return current
}

@Composable
private fun sensorDisplayName(sensor: SensorItem): String {
    val base = sensor.resolveName()
    val temp = sensor.effectiveTempCelsius
    return if (temp != null) {
        "$base (%.1f°C)".format(temp)
    } else {
        base
    }
}
