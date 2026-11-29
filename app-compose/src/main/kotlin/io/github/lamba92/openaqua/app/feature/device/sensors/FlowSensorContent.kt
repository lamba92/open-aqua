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
import androidx.compose.ui.text.font.FontWeight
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
import open_aqua.app_compose.generated.resources.Res
import open_aqua.app_compose.generated.resources.curve_action_discard
import open_aqua.app_compose.generated.resources.flow_calibration_apply_reference
import open_aqua.app_compose.generated.resources.flow_calibration_desc
import open_aqua.app_compose.generated.resources.flow_calibration_flash
import open_aqua.app_compose.generated.resources.flow_calibration_out_of_range
import open_aqua.app_compose.generated.resources.flow_calibration_preview
import open_aqua.app_compose.generated.resources.flow_calibration_reference_desc
import open_aqua.app_compose.generated.resources.flow_calibration_reference_label
import open_aqua.app_compose.generated.resources.flow_calibration_title
import open_aqua.app_compose.generated.resources.flow_calibration_unavailable
import open_aqua.app_compose.generated.resources.flow_pulses_unit
import open_aqua.app_compose.generated.resources.flow_pulses_value
import open_aqua.app_compose.generated.resources.flow_rate_long_value
import open_aqua.app_compose.generated.resources.flow_rate_no_signal
import open_aqua.app_compose.generated.resources.flow_rate_short_no_signal
import open_aqua.app_compose.generated.resources.flow_rate_short_value
import open_aqua.app_compose.generated.resources.flow_sensor_name
import open_aqua.app_compose.generated.resources.flow_sensor_pin
import open_aqua.app_compose.generated.resources.flow_sensor_subtitle
import open_aqua.app_compose.generated.resources.flow_sensor_title
import open_aqua.app_compose.generated.resources.ic_speed
import open_aqua.app_compose.generated.resources.ic_tune
import open_aqua.app_compose.generated.resources.metric_flow_calibration
import open_aqua.app_compose.generated.resources.metric_flow_rate
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** Flow rate (L/h) at which the selection tile fill bar is full. */
private const val FLOW_TILE_FULL_SCALE_LH = 300.0

@Composable
fun FlowSensorSelectionTile(
    flowSensor: FlowSensorItem,
    selected: Boolean,
    hasPendingChanges: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OpenAquaTheme.colors
    val metrics = ChannelSelectionTileDefaults.metrics()
    val flowLh = flowSensor.flowRateLh
    val name = stringResource(Res.string.flow_sensor_name)

    ChannelSelectionCard(
        name = name,
        badgeText = stringResource(Res.string.flow_sensor_pin),
        valueText =
            flowLh?.let { stringResource(Res.string.flow_rate_short_value, "%.1f".format(it)) }
                ?: stringResource(Res.string.flow_rate_short_no_signal),
        selected = selected,
        hasPendingChanges = hasPendingChanges,
        onClick = onClick,
        fillFraction = flowLh?.let { (it / FLOW_TILE_FULL_SCALE_LH).toFloat().coerceIn(0f, 1f) } ?: 0f,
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
                        flowLh != null -> CoolantTeal
                        else -> colors.textMuted
                    },
                modifier = Modifier.size(metrics.iconSize),
            )
        },
    )
}

@Composable
fun FlowSensorDetail(
    state: SensorsUiState.Ready,
    flowSensor: FlowSensorItem,
    onEvent: (SensorsUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics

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
            title = stringResource(Res.string.flow_sensor_title),
            subtitle = stringResource(Res.string.flow_sensor_subtitle),
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(metrics.spacingMd),
            verticalArrangement = Arrangement.spacedBy(metrics.spacingMd),
        ) {
            MetricCard(
                label = stringResource(Res.string.metric_flow_rate),
                value =
                    flowSensor.flowRateLh?.let { stringResource(Res.string.flow_rate_long_value, "%.1f".format(it)) }
                        ?: stringResource(Res.string.flow_rate_no_signal),
            )
            if (flowSensor.isCalibratable) {
                MetricCard(
                    label = stringResource(Res.string.metric_flow_calibration),
                    value =
                        flowSensor.pulsesPerLiter?.let { stringResource(Res.string.flow_pulses_value, it) }
                            ?: stringResource(Res.string.flow_rate_no_signal),
                )
            }
        }

        if (flowSensor.isCalibratable) {
            FlowCalibrationCard(
                flowSensor = flowSensor,
                pulsesValue = state.effectiveFlowPulses,
                isModified = state.isFlowPulsesModified,
                isFlashing = state.isFlashingFlowPulses,
                onPulsesChange = { onEvent(SensorsUiEvent.UpdateFlowPulsesDraft(it)) },
                onDiscard = { onEvent(SensorsUiEvent.DiscardFlowPulsesDraft) },
                onFlash = { onEvent(SensorsUiEvent.FlashFlowPulses) },
            )
        }
    }
}

@Composable
private fun FlowCalibrationCard(
    flowSensor: FlowSensorItem,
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

    val currentPulses = flowSensor.pulsesPerLiter
    var textInput by remember(pulsesValue) { mutableStateOf(pulsesValue?.toString().orEmpty()) }
    var referenceInput by remember { mutableStateOf("") }

    val isOutOfRange = pulsesValue != null && pulsesValue !in FlowSensorItem.PULSES_RANGE
    val currentFlowLh = flowSensor.flowRateLh

    // The device computes flow = pulse frequency / pulses-per-liter, so the reading scales inversely.
    val projectedFlowLh =
        if (currentFlowLh != null && currentPulses != null && pulsesValue != null && pulsesValue > 0) {
            currentFlowLh * currentPulses / pulsesValue
        } else {
            null
        }
    val referenceLh = referenceInput.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
    val referencePulses =
        if (referenceLh != null && currentFlowLh != null && currentPulses != null) {
            (currentPulses * currentFlowLh / referenceLh).roundToInt()
        } else {
            null
        }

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
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(metrics.spacingSm),
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_tune),
                contentDescription = null,
                tint = colors.primaryBright,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(Res.string.flow_calibration_title),
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        Text(
            text = stringResource(Res.string.flow_calibration_desc),
            color = colors.textMuted,
            fontSize = 12.sp,
        )

        if (currentPulses == null) {
            Text(
                text = stringResource(Res.string.flow_calibration_unavailable),
                color = colors.statusWarning,
                fontSize = 12.sp,
            )
            return@Column
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(metrics.spacingSm),
            ) {
                CalibrationTextField(
                    value = textInput,
                    onValueChange = { input ->
                        val sanitized = input.filter { it.isDigit() }.take(5)
                        textInput = sanitized
                        sanitized.toIntOrNull()?.let(onPulsesChange)
                    },
                    suffix = stringResource(Res.string.flow_pulses_unit),
                    isError = isOutOfRange,
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.width(140.dp),
                )

                listOf(-10, -1, 1, 10).forEach { step ->
                    StepperChip(
                        label = if (step > 0) "+$step" else "$step",
                        onClick = {
                            val next = ((pulsesValue ?: currentPulses) + step).coerceIn(FlowSensorItem.PULSES_RANGE)
                            onPulsesChange(next)
                            textInput = next.toString()
                        },
                    )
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
                            textInput = currentPulses.toString()
                        },
                    )
                }
                OpenAquaButton(
                    text = stringResource(Res.string.flow_calibration_flash),
                    isLoading = isFlashing,
                    enabled = isModified && !isFlashing && !isOutOfRange,
                    onClick = onFlash,
                )
            }
        }

        if (isOutOfRange) {
            Text(
                text =
                    stringResource(
                        Res.string.flow_calibration_out_of_range,
                        FlowSensorItem.PULSES_RANGE.first,
                        FlowSensorItem.PULSES_RANGE.last,
                    ),
                color = colors.statusCritical,
                fontSize = 12.sp,
            )
        }

        // Reference-based correction helper
        Column(verticalArrangement = Arrangement.spacedBy(metrics.spacingSm)) {
            Text(
                text = stringResource(Res.string.flow_calibration_reference_desc),
                color = colors.textMuted,
                fontSize = 12.sp,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(metrics.spacingSm),
            ) {
                CalibrationTextField(
                    value = referenceInput,
                    onValueChange = { input ->
                        referenceInput = input.replace(',', '.').filter { it.isDigit() || it == '.' }
                    },
                    label = stringResource(Res.string.flow_calibration_reference_label),
                    suffix = "L/h",
                    keyboardType = KeyboardType.Decimal,
                    modifier = Modifier.width(180.dp),
                )
                OpenAquaOutlinedButton(
                    text = stringResource(Res.string.flow_calibration_apply_reference, referencePulses?.toString() ?: "—"),
                    enabled = referencePulses != null && referencePulses in FlowSensorItem.PULSES_RANGE && !isFlashing,
                    onClick = {
                        referencePulses?.let {
                            onPulsesChange(it)
                            textInput = it.toString()
                        }
                    },
                )
            }
        }

        // Live preview
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(metrics.radiusSmall))
                    .background(colors.surfaceLowest)
                    .border(metrics.strokeThin, colors.borderOutline, RoundedCornerShape(metrics.radiusSmall))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text =
                    stringResource(
                        Res.string.flow_calibration_preview,
                        currentFlowLh?.let { "%.1f".format(it) } ?: "--.-",
                        currentPulses,
                        projectedFlowLh?.let { "%.1f".format(it) } ?: "--.-",
                        pulsesValue ?: currentPulses,
                    ),
                color = if (isModified) colors.primaryBright else colors.textMuted,
                fontSize = 12.sp,
                fontWeight = if (isModified) FontWeight.SemiBold else FontWeight.Normal,
                fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
            )
        }
    }
}

@Composable
private fun CalibrationTextField(
    value: String,
    onValueChange: (String) -> Unit,
    suffix: String,
    keyboardType: KeyboardType,
    modifier: Modifier = Modifier,
    label: String? = null,
    isError: Boolean = false,
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        singleLine = true,
        isError = isError,
        label = label?.let { { Text(text = it, fontSize = 11.sp) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        suffix = {
            Text(
                text = suffix,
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
                focusedLabelColor = colors.primaryBright,
                unfocusedLabelColor = colors.textMuted,
            ),
    )
}

@Composable
private fun StepperChip(
    label: String,
    onClick: () -> Unit,
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics
    Box(
        modifier =
            Modifier
                .clip(RoundedCornerShape(metrics.radiusSmall))
                .background(colors.surfaceHigh)
                .border(metrics.strokeThin, colors.borderOutline, RoundedCornerShape(metrics.radiusSmall))
                .clickable(onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            color = colors.textPrimary,
            fontSize = 11.sp,
            fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
        )
    }
}
