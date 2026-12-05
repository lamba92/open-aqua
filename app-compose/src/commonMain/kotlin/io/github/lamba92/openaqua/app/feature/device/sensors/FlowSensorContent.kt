package io.github.lamba92.openaqua.app.feature.device.sensors

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lamba92.openaqua.app.theme.CoolantTeal
import io.github.lamba92.openaqua.app.theme.OpenAquaTheme
import io.github.lamba92.openaqua.app.ui.components.ChannelDetailHeader
import io.github.lamba92.openaqua.app.ui.components.ChannelSelectionCard
import io.github.lamba92.openaqua.app.ui.components.ChannelSelectionTileDefaults
import io.github.lamba92.openaqua.app.ui.components.MetricCard
import io.github.lamba92.openaqua.app.ui.components.OpenAquaButton
import io.github.lamba92.openaqua.app.ui.components.OpenAquaOutlinedButton
import io.github.lamba92.openaqua.app.util.format
import open_aqua.app_compose.generated.resources.Res
import open_aqua.app_compose.generated.resources.curve_action_discard
import open_aqua.app_compose.generated.resources.flow_calibration_desc
import open_aqua.app_compose.generated.resources.flow_calibration_flash
import open_aqua.app_compose.generated.resources.flow_calibration_range
import open_aqua.app_compose.generated.resources.flow_calibration_title
import open_aqua.app_compose.generated.resources.flow_calibration_unsupported
import open_aqua.app_compose.generated.resources.flow_input_direct
import open_aqua.app_compose.generated.resources.flow_input_impulse
import open_aqua.app_compose.generated.resources.flow_pulses_suffix
import open_aqua.app_compose.generated.resources.flow_pulses_unset
import open_aqua.app_compose.generated.resources.flow_pulses_value
import open_aqua.app_compose.generated.resources.flow_rate_no_flow
import open_aqua.app_compose.generated.resources.flow_rate_short_none
import open_aqua.app_compose.generated.resources.flow_rate_value
import open_aqua.app_compose.generated.resources.flow_sensor_name
import open_aqua.app_compose.generated.resources.flow_sensor_pin
import open_aqua.app_compose.generated.resources.ic_speed
import open_aqua.app_compose.generated.resources.ic_tune
import open_aqua.app_compose.generated.resources.metric_flow_calibration
import open_aqua.app_compose.generated.resources.metric_flow_input_type
import open_aqua.app_compose.generated.resources.metric_live_flow
import open_aqua.app_compose.generated.resources.sensor_hardware_channel
import open_aqua.app_compose.generated.resources.sensor_settings_title
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Flow rate (L/h) at which the selection tile's fill bar is drawn full. */
private const val FLOW_TILE_FULL_SCALE_LPH = 300.0

@Composable
fun FlowSensorSelectionTile(
    flowSensor: FlowSensorItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hasPendingChanges: Boolean = false,
) {
    val colors = OpenAquaTheme.colors
    val metrics = ChannelSelectionTileDefaults.metrics()
    val rate = flowSensor.rateLitersPerHour
    val name = stringResource(Res.string.flow_sensor_name)

    ChannelSelectionCard(
        name = name,
        badgeText = stringResource(Res.string.flow_sensor_pin),
        valueText =
            rate?.let { stringResource(Res.string.flow_rate_value, "%.1f".format(it)) }
                ?: stringResource(Res.string.flow_rate_short_none),
        selected = selected,
        hasPendingChanges = hasPendingChanges,
        onClick = onClick,
        fillFraction = rate?.let { (it / FLOW_TILE_FULL_SCALE_LPH).coerceIn(0.0, 1.0).toFloat() } ?: 0f,
        fillColor = CoolantTeal,
        modifier = modifier,
        metrics = metrics,
        icon = {
            Icon(
                painter = painterResource(Res.drawable.ic_speed),
                contentDescription = name,
                tint =
                    when {
                        selected -> colors.primaryBright
                        rate != null -> CoolantTeal
                        else -> colors.textMuted
                    },
                modifier = Modifier.size(metrics.iconSize),
            )
        },
    )
}

@Composable
fun FlowSensorDetail(
    flowSensor: FlowSensorItem,
    pulsesValue: Int?,
    isModified: Boolean,
    isFlashing: Boolean,
    onEvent: (SensorsUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics
    val name = stringResource(Res.string.flow_sensor_name)

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(metrics.radiusLarge))
                .background(colors.surfaceLow)
                .border(metrics.strokeThin, colors.borderOutline, RoundedCornerShape(metrics.radiusLarge))
                .padding(metrics.spacingXxl),
        verticalArrangement = Arrangement.spacedBy(metrics.spacingXl),
    ) {
        ChannelDetailHeader(
            icon = painterResource(Res.drawable.ic_speed),
            title = stringResource(Res.string.sensor_settings_title, name),
            subtitle = stringResource(Res.string.sensor_hardware_channel, stringResource(Res.string.flow_sensor_pin)),
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(metrics.spacingMd),
            verticalArrangement = Arrangement.spacedBy(metrics.spacingMd),
        ) {
            MetricCard(
                label = stringResource(Res.string.metric_live_flow),
                value =
                    flowSensor.rateLitersPerHour?.let { stringResource(Res.string.flow_rate_value, "%.1f".format(it)) }
                        ?: stringResource(Res.string.flow_rate_no_flow),
            )
            MetricCard(
                label = stringResource(Res.string.metric_flow_input_type),
                value =
                    if (flowSensor.isCalibratable) {
                        stringResource(Res.string.flow_input_impulse)
                    } else {
                        stringResource(Res.string.flow_input_direct)
                    },
            )
            if (flowSensor.isCalibratable) {
                MetricCard(
                    label = stringResource(Res.string.metric_flow_calibration),
                    value =
                        flowSensor.pulsesPerLiter?.let { stringResource(Res.string.flow_pulses_value, it.toString()) }
                            ?: stringResource(Res.string.flow_pulses_unset),
                )
            }
        }

        if (flowSensor.isCalibratable) {
            FlowPulsesCalibrationCard(
                storedPulses = flowSensor.pulsesPerLiter,
                pulsesValue = pulsesValue,
                isModified = isModified,
                isFlashing = isFlashing,
                onPulsesChange = { onEvent(SensorsUiEvent.UpdateFlowPulsesDraft(it)) },
                onDiscard = { onEvent(SensorsUiEvent.DiscardFlowPulsesDraft) },
                onFlash = { onEvent(SensorsUiEvent.FlashFlowPulses) },
            )
        } else {
            Text(
                text = stringResource(Res.string.flow_calibration_unsupported),
                color = colors.textMuted,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
fun FlowPulsesCalibrationCard(
    storedPulses: Int?,
    pulsesValue: Int?,
    isModified: Boolean,
    isFlashing: Boolean,
    onPulsesChange: (Int) -> Unit,
    onDiscard: () -> Unit,
    onFlash: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics

    var textInput by remember(pulsesValue) { mutableStateOf(pulsesValue?.toString().orEmpty()) }
    val isOutOfRange = pulsesValue != null && pulsesValue !in FlowSensorItem.PULSES_RANGE

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(metrics.radiusMedium))
                .background(colors.surfaceContainer)
                .border(metrics.strokeThin, colors.borderOutline, RoundedCornerShape(metrics.radiusMedium))
                .padding(metrics.spacingLg),
        verticalArrangement = Arrangement.spacedBy(metrics.spacingMd),
    ) {
        CardHeaderTitle(
            icon = painterResource(Res.drawable.ic_tune),
            title = stringResource(Res.string.flow_calibration_title),
        )

        Text(
            text = stringResource(Res.string.flow_calibration_desc),
            color = colors.textMuted,
            fontSize = 12.sp,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(metrics.spacingSm),
            ) {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { input ->
                        val sanitized = input.filter { it.isDigit() }.take(6)
                        textInput = sanitized
                        sanitized.toIntOrNull()?.let(onPulsesChange)
                    },
                    modifier = Modifier.width(170.dp),
                    singleLine = true,
                    isError = isOutOfRange,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    suffix = {
                        Text(
                            text = stringResource(Res.string.flow_pulses_suffix),
                            color = colors.textMuted,
                            fontSize = 12.sp,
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

                listOf(-10, -1, 1, 10).forEach { step ->
                    Box(
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(metrics.radiusSmall))
                                .background(colors.surfaceHigh)
                                .border(metrics.strokeThin, colors.borderOutline, RoundedCornerShape(metrics.radiusSmall))
                                .clickable(enabled = !isFlashing) {
                                    val base = pulsesValue ?: storedPulses ?: FlowSensorItem.PULSES_RANGE.first
                                    val next =
                                        (base + step).coerceIn(FlowSensorItem.PULSES_RANGE.first, FlowSensorItem.PULSES_RANGE.last)
                                    onPulsesChange(next)
                                    textInput = next.toString()
                                }.padding(horizontal = 8.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = if (step > 0) "+$step" else step.toString(),
                            color = colors.textPrimary,
                            fontSize = 11.sp,
                            fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(metrics.spacingSm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isModified) {
                    OpenAquaOutlinedButton(
                        text = stringResource(Res.string.curve_action_discard),
                        enabled = !isFlashing,
                        onClick = {
                            onDiscard()
                            textInput = storedPulses?.toString().orEmpty()
                        },
                    )
                }
                OpenAquaButton(
                    text = stringResource(Res.string.flow_calibration_flash),
                    isLoading = isFlashing,
                    enabled = isModified && !isOutOfRange && !isFlashing,
                    onClick = onFlash,
                )
            }
        }

        Text(
            text = stringResource(Res.string.flow_calibration_range),
            color = if (isOutOfRange) colors.statusCritical else colors.textMuted,
            fontSize = 11.sp,
            fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
        )
    }
}
