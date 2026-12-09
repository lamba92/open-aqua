package io.github.lamba92.openaqua.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lamba92.openaqua.app.theme.OpenAquaTheme
import io.github.lamba92.openaqua.app.util.format
import io.github.lamba92.openaqua.model.device.CurveMath
import io.github.lamba92.openaqua.model.device.CurvePoint
import open_aqua.app_compose.generated.resources.Res
import open_aqua.app_compose.generated.resources.curve_fixed_power
import open_aqua.app_compose.generated.resources.curve_fixed_power_desc
import open_aqua.app_compose.generated.resources.curve_legend_current
import open_aqua.app_compose.generated.resources.curve_legend_destination
import open_aqua.app_compose.generated.resources.curve_legend_live_operating_point
import open_aqua.app_compose.generated.resources.curve_legend_op_current
import open_aqua.app_compose.generated.resources.curve_legend_op_destination
import open_aqua.app_compose.generated.resources.curve_pwm_max
import open_aqua.app_compose.generated.resources.curve_pwm_min
import open_aqua.app_compose.generated.resources.curve_sensor_not_selected
import open_aqua.app_compose.generated.resources.curve_sensor_source
import open_aqua.app_compose.generated.resources.curve_shape
import open_aqua.app_compose.generated.resources.curve_shape_digressive
import open_aqua.app_compose.generated.resources.curve_shape_linear
import open_aqua.app_compose.generated.resources.curve_shape_progressive
import open_aqua.app_compose.generated.resources.curve_studio_title
import open_aqua.app_compose.generated.resources.curve_temp_max
import open_aqua.app_compose.generated.resources.curve_temp_min
import open_aqua.app_compose.generated.resources.ic_arrow_drop_down
import open_aqua.app_compose.generated.resources.ic_tune
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

data class CurveSensorOption<T>(
    val key: T,
    val label: String,
    val isConnected: Boolean,
    val canBeHidden: Boolean = !isConnected,
    val isSelectable: Boolean = isConnected,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CurveStudioContainer(
    modePills: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    title: String = stringResource(Res.string.curve_studio_title),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(metrics.radiusLarge))
                .background(colors.surfaceContainer)
                .border(metrics.strokeThin, colors.borderOutline, RoundedCornerShape(metrics.radiusLarge))
                .padding(metrics.spacingXl),
        verticalArrangement = Arrangement.spacedBy(metrics.spacingLg),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(metrics.spacingSm),
            verticalArrangement = Arrangement.spacedBy(metrics.spacingSm),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(metrics.spacingSm),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_tune),
                    contentDescription = null,
                    tint = colors.primaryBright,
                    modifier = Modifier.size(metrics.iconMd),
                )
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = metrics.fontSizeLg,
                    fontWeight = FontWeight.Bold,
                )
            }

            modePills()
        }

        HorizontalDivider(color = colors.borderOutline)

        content()
    }
}

@Composable
fun CurveModePill(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics
    val shape = RoundedCornerShape(metrics.radiusSmall)
    val borderColor = if (isSelected) colors.primaryBright else colors.borderOutline
    val containerColor = if (isSelected) colors.surfaceHigh else colors.surfaceLowest
    val textColor = if (isSelected) colors.primaryBright else colors.textMuted

    Box(
        modifier =
            modifier
                .clip(shape)
                .background(containerColor)
                .border(metrics.strokeThin, borderColor, shape)
                .clickable { onClick() }
                .padding(horizontal = metrics.spacingMd, vertical = metrics.spacingXs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = metrics.fontSizeSm,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
        )
    }
}

@Composable
fun FixedModeControls(
    powerPercent: Double,
    onPowerChange: (Double) -> Unit,
    modifier: Modifier = Modifier,
    showDescription: Boolean = true,
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(metrics.spacingSm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = metrics.spacingSm),
                verticalArrangement = Arrangement.spacedBy(metrics.spacingXs),
            ) {
                Text(
                    text = stringResource(Res.string.curve_fixed_power),
                    color = colors.textPrimary,
                    fontSize = metrics.fontSizeSm,
                    fontWeight = FontWeight.SemiBold,
                )
                if (showDescription) {
                    Text(
                        text = stringResource(Res.string.curve_fixed_power_desc),
                        color = colors.textMuted,
                        fontSize = metrics.fontSizeXs,
                    )
                }
            }

            FixedPercentField(powerPercent.roundToInt(), onPowerChange)
        }

        Slider(
            value = powerPercent.toFloat(),
            onValueChange = { onPowerChange(it.toDouble().roundToInt().toDouble()) },
            valueRange = 0f..100f,
            steps = 99,
            colors =
                SliderDefaults.colors(
                    thumbColor = colors.primaryBright,
                    activeTrackColor = colors.primary,
                    inactiveTrackColor = colors.surfaceLowest,
                ),
        )
    }
}

@Composable
private fun FixedPercentField(
    percent: Int,
    onPowerChange: (Double) -> Unit,
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics
    var entry by remember { mutableStateOf<TextFieldValue?>(null) }
    val shape = RoundedCornerShape(metrics.radiusSmall)
    val style =
        TextStyle(
            color = colors.primaryBright,
            fontSize = metrics.fontSizeMd,
            fontWeight = FontWeight.Bold,
            fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
            textAlign = TextAlign.End,
        )
    val value = entry
    Row(
        modifier =
            Modifier
                .clip(shape)
                .background(colors.surfaceHigh)
                .border(metrics.strokeThin, colors.primaryBright, shape)
                .then(
                    if (value == null) {
                        Modifier.clickable(role = Role.Button) {
                            val initial = percent.toString()
                            entry = TextFieldValue(initial, selection = TextRange(0, initial.length))
                        }
                    } else {
                        Modifier
                    },
                ).padding(horizontal = metrics.spacingMd, vertical = metrics.spacingXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (value == null) {
            Text(text = "$percent%", style = style)
        } else {
            val focusRequester = remember { FocusRequester() }
            var wasFocused by remember { mutableStateOf(false) }
            val parsed = value.text.toIntOrNull()?.takeIf { it in 0..100 }

            fun commit() {
                if (parsed != null) {
                    entry = null
                    onPowerChange(parsed.toDouble())
                }
            }

            LaunchedEffect(focusRequester) { focusRequester.requestFocus() }
            BasicTextField(
                value = value,
                onValueChange = { input ->
                    if (input.text.length <= 3 && input.text.all { it in '0'..'9' }) entry = input
                },
                modifier =
                    Modifier
                        .width(metrics.iconXl)
                        .focusRequester(focusRequester)
                        .onFocusChanged {
                            if (it.isFocused) {
                                wasFocused = true
                            } else if (wasFocused) {
                                entry = null
                            }
                        }.onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (event.key) {
                                Key.Enter, Key.NumPadEnter -> {
                                    commit()
                                    true
                                }

                                Key.Escape -> {
                                    entry = null
                                    true
                                }

                                else -> {
                                    false
                                }
                            }
                        },
                singleLine = true,
                textStyle = style.copy(color = if (parsed == null && value.text.isNotEmpty()) colors.statusCritical else style.color),
                cursorBrush = SolidColor(colors.primaryBright),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { commit() }),
            )
            Text(text = "%", style = style)
        }
    }
}

@Composable
fun <T> CurveSensorSelectorRow(
    subtitle: String,
    options: List<CurveSensorOption<T>>,
    selectedKey: T,
    onSelect: (T) -> Unit,
    hideDisconnectedSensors: Boolean,
    onToggleHideSensors: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = stringResource(Res.string.curve_sensor_source),
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics

    val hiddenCount = remember(options) { options.count { it.canBeHidden } }
    val displayedOptions =
        remember(options, hideDisconnectedSensors, selectedKey) {
            if (!hideDisconnectedSensors) {
                options
            } else {
                options.filter { !it.canBeHidden || it.key == selectedKey }
            }
        }

    var expanded by remember { mutableStateOf(false) }

    val currentOption = options.firstOrNull { it.key == selectedKey }
    val displayLabel = currentOption?.label ?: stringResource(Res.string.curve_sensor_not_selected)

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                color = colors.textMuted,
                fontSize = 11.sp,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(metrics.spacingSm),
        ) {
            if (hiddenCount > 0) {
                VisibilityFilterChip(
                    hiddenCount = hiddenCount,
                    showingAll = !hideDisconnectedSensors,
                    onClick = onToggleHideSensors,
                )
            }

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
                        text = displayLabel,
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
                    displayedOptions.forEach { option ->
                        val isSelected = option.key == selectedKey
                        DropdownMenuItem(
                            enabled = option.isSelectable,
                            text = {
                                Text(
                                    text = option.label,
                                    color =
                                        when {
                                            !option.isConnected -> colors.textMuted
                                            isSelected -> colors.primaryBright
                                            else -> colors.textPrimary
                                        },
                                    fontSize = 12.sp,
                                    fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                onSelect(option.key)
                                expanded = false
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AutoCurveParameterControls(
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
    modifier: Modifier = Modifier,
    tMaxRange: ClosedFloatingPointRange<Float> = 15f..85f,
) {
    val metrics = OpenAquaTheme.metrics
    val tMaxSteps = (tMaxRange.endInclusive - tMaxRange.start).roundToInt() - 1

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(metrics.spacingMd),
    ) {
        // Sliders Grid: Tmin, Tmax, Pmin, Pmax
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(metrics.spacingLg),
        ) {
            Box(modifier = Modifier.weight(1f)) {
                CurveParamSlider(
                    label = stringResource(Res.string.curve_temp_min),
                    valueText = "${tMin.roundToInt()}°C",
                    value = tMin.toFloat(),
                    valueRange = 10f..70f,
                    steps = 59,
                    onValueChange = { onTMinChange(it.toDouble().roundToInt().toDouble()) },
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                CurveParamSlider(
                    label = stringResource(Res.string.curve_temp_max),
                    valueText = "${tMax.roundToInt()}°C",
                    value = tMax.toFloat(),
                    valueRange = tMaxRange,
                    steps = tMaxSteps.coerceAtLeast(0),
                    onValueChange = { onTMaxChange(it.toDouble().roundToInt().toDouble()) },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(metrics.spacingLg),
        ) {
            Box(modifier = Modifier.weight(1f)) {
                CurveParamSlider(
                    label = stringResource(Res.string.curve_pwm_min),
                    valueText = "${pMin.roundToInt()}%",
                    value = pMin.toFloat(),
                    valueRange = 0f..100f,
                    steps = 99,
                    onValueChange = { onPMinChange(it.toDouble().roundToInt().toDouble()) },
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                CurveParamSlider(
                    label = stringResource(Res.string.curve_pwm_max),
                    valueText = "${pMax.roundToInt()}%",
                    value = pMax.toFloat(),
                    valueRange = 0f..100f,
                    steps = 99,
                    onValueChange = { onPMaxChange(it.toDouble().roundToInt().toDouble()) },
                )
            }
        }

        // Shape Slider
        val shapeLabel =
            when {
                abs(shape) < 0.05 -> stringResource(Res.string.curve_shape_linear)
                shape > 0.0 -> stringResource(Res.string.curve_shape_progressive, "%.1f".format(shape))
                else -> stringResource(Res.string.curve_shape_digressive, "%.1f".format(shape))
            }

        CurveParamSlider(
            label = stringResource(Res.string.curve_shape),
            valueText = shapeLabel,
            value = shape.toFloat(),
            valueRange = -5f..5f,
            steps = 99,
            onValueChange = { onShapeChange((it * 10).roundToInt() / 10.0) },
        )
    }
}

@Composable
fun CurveParamSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(metrics.spacingXs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = colors.textMuted,
                fontSize = metrics.fontSizeSm,
                lineHeight = metrics.lineHeightSm,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(modifier = Modifier.width(metrics.spacingSm))
            Text(
                text = valueText,
                color = colors.primaryBright,
                fontSize = metrics.fontSizeMd,
                lineHeight = metrics.lineHeightMd,
                fontWeight = FontWeight.Bold,
                fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
            )
        }

        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            colors =
                SliderDefaults.colors(
                    thumbColor = colors.primaryBright,
                    activeTrackColor = colors.primary,
                    inactiveTrackColor = colors.surfaceLowest,
                ),
        )
    }
}

@Composable
fun CurveVisualizerGraph(
    currentPoints: Map<Double, Double>,
    draftPoints: Map<Double, Double>,
    evaluateCurrentAt: (Double) -> Double,
    evaluateDraftAt: (Double) -> Double,
    showCurrentCurve: Boolean,
    liveTemp: Double?,
    modifier: Modifier = Modifier,
    draftNodes: List<CurvePoint> = emptyList(),
    destinationLegendText: String = stringResource(Res.string.curve_legend_destination),
    targetTempMarkerCelsius: Double? = null,
    tempRange: IntRange = 10..80,
    xTicks: List<Int> = (tempRange.first..tempRange.last step 10).toList(),
) {
    val colors = OpenAquaTheme.colors
    val metrics = OpenAquaTheme.metrics
    val textMeasurer = rememberTextMeasurer()

    val tempMin = tempRange.first.toDouble()
    val tempMax = tempRange.last.toDouble()

    val infiniteTransition = rememberInfiniteTransition()
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.85f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(1200, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
    )
    val pulseRadius by infiniteTransition.animateFloat(
        initialValue = 4f,
        targetValue = 9f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(1200, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
    )

    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(metrics.radiusMedium))
                .background(colors.surfaceLowest)
                .border(metrics.strokeThin, colors.borderOutline.copy(alpha = 0.5f), RoundedCornerShape(metrics.radiusMedium))
                .padding(metrics.spacingMd),
        verticalArrangement = Arrangement.spacedBy(metrics.spacingSm),
    ) {
        // Graph Legend Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showCurrentCurve) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Canvas(
                            modifier =
                                Modifier
                                    .width(28.dp)
                                    .height(10.dp),
                        ) {
                            val y = size.height / 2f
                            drawLine(
                                color = colors.secondary,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx()), 0f),
                            )
                        }
                        Text(
                            text = stringResource(Res.string.curve_legend_current),
                            color = colors.secondary,
                            fontSize = 13.sp,
                            fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Canvas(
                        modifier =
                            Modifier
                                .width(28.dp)
                                .height(10.dp),
                    ) {
                        val y = size.height / 2f
                        drawLine(
                            color = colors.primaryBright,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 2.5.dp.toPx(),
                        )
                    }
                    Text(
                        text = destinationLegendText,
                        color = colors.primaryBright,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
                    )
                }
            }

            if (liveTemp != null) {
                val currentPwm = currentPoints[liveTemp] ?: evaluateCurrentAt(liveTemp)
                val destPwm = draftPoints[liveTemp] ?: evaluateDraftAt(liveTemp)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showCurrentCurve) {
                        Text(
                            text =
                                stringResource(
                                    Res.string.curve_legend_op_current,
                                    "%.1f".format(liveTemp),
                                    currentPwm.roundToInt().toString(),
                                ),
                            color = colors.secondary,
                            fontSize = 12.sp,
                            fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
                        )
                        Text(
                            text =
                                stringResource(
                                    Res.string.curve_legend_op_destination,
                                    "%.1f".format(liveTemp),
                                    destPwm.roundToInt().toString(),
                                ),
                            color = colors.primaryBright,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
                        )
                    } else {
                        Text(
                            text =
                                stringResource(
                                    Res.string.curve_legend_live_operating_point,
                                    "%.1f".format(liveTemp),
                                    destPwm.roundToInt().toString(),
                                ),
                            color = colors.primaryBright,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = OpenAquaTheme.typography.monospaceFontFamily,
                        )
                    }
                }
            }
        }

        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clearAndSetSemantics {},
        ) {
            val padLeft = 40.dp.toPx()
            val padBottom = 22.dp.toPx()
            val padRight = 14.dp.toPx()
            val padTop = 10.dp.toPx()

            val plotLeft = padLeft
            val plotTop = padTop
            val plotRight = size.width - padRight
            val plotBottom = size.height - padBottom
            val plotWidth = plotRight - plotLeft
            val plotHeight = plotBottom - plotTop

            val tempSpan = (tempMax - tempMin).coerceAtLeast(1.0)

            fun tempToX(t: Double): Float = plotLeft + (((t - tempMin) / tempSpan).toFloat().coerceIn(0f, 1f)) * plotWidth

            fun pwmToY(p: Double): Float = plotBottom - ((p / 100.0).toFloat().coerceIn(0f, 1f)) * plotHeight

            val yTicks = listOf(0, 25, 50, 75, 100)
            val labelStyle =
                TextStyle(
                    color = colors.textMuted,
                    fontSize = 11.sp,
                )

            yTicks.forEach { pwm ->
                val y = pwmToY(pwm.toDouble())
                drawLine(
                    color = colors.borderOutline.copy(alpha = 0.30f),
                    start = Offset(plotLeft, y),
                    end = Offset(plotRight, y),
                    strokeWidth = 1f,
                )
                val layout = textMeasurer.measure("$pwm%", labelStyle)
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(plotLeft - layout.size.width - 6.dp.toPx(), y - layout.size.height / 2f),
                )
            }

            xTicks.forEach { temp ->
                val x = tempToX(temp.toDouble())
                drawLine(
                    color = colors.borderOutline.copy(alpha = 0.20f),
                    start = Offset(x, plotTop),
                    end = Offset(x, plotBottom),
                    strokeWidth = 1f,
                )
                val layout = textMeasurer.measure("$temp°", labelStyle)
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(x - layout.size.width / 2f, plotBottom + 4.dp.toPx()),
                )
            }

            // 1. Draw Current Area (semi-transparent secondary) - only when shown
            if (showCurrentCurve) {
                val currentArea =
                    Path().apply {
                        moveTo(tempToX(tempMin), plotBottom)
                        for (t in tempRange) {
                            val temp = t.toDouble()
                            lineTo(tempToX(temp), pwmToY(currentPoints[temp] ?: 0.0))
                        }
                        lineTo(tempToX(tempMax), plotBottom)
                        close()
                    }
                drawPath(
                    path = currentArea,
                    color = colors.secondary.copy(alpha = 0.18f),
                )
            }

            // 2. Draw Destination Area (semi-transparent primary)
            val destArea =
                Path().apply {
                    moveTo(tempToX(tempMin), plotBottom)
                    for (t in tempRange) {
                        val temp = t.toDouble()
                        val pwm = draftPoints[temp] ?: 0.0
                        lineTo(tempToX(temp), pwmToY(pwm))
                    }
                    lineTo(tempToX(tempMax), plotBottom)
                    close()
                }
            drawPath(
                path = destArea,
                color = colors.primary.copy(alpha = 0.22f),
            )

            // 3. Draw Current Curve Stroke (dashed secondary line) - only when shown
            if (showCurrentCurve) {
                val currentStroke =
                    Path().apply {
                        moveTo(tempToX(tempMin), pwmToY(currentPoints[tempMin] ?: 0.0))
                        for (t in (tempRange.first + 1)..tempRange.last) {
                            val temp = t.toDouble()
                            lineTo(tempToX(temp), pwmToY(currentPoints[temp] ?: 0.0))
                        }
                    }
                drawPath(
                    path = currentStroke,
                    color = colors.secondary,
                    style =
                        Stroke(
                            width = 1.8.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 0f),
                        ),
                )
            }

            // 4. Draw Destination Curve Stroke (solid primaryBright line)
            val destStroke =
                Path().apply {
                    val firstPwm = draftPoints[tempMin] ?: 0.0
                    moveTo(tempToX(tempMin), pwmToY(firstPwm))
                    for (t in (tempRange.first + 1)..tempRange.last) {
                        val temp = t.toDouble()
                        val pwm = draftPoints[temp] ?: 0.0
                        lineTo(tempToX(temp), pwmToY(pwm))
                    }
                }
            drawPath(
                path = destStroke,
                color = colors.primaryBright,
                style = Stroke(width = 2.4.dp.toPx()),
            )

            // 5. Draw 16 Control Nodes on Destination Curve
            draftNodes.forEach { node ->
                if (node.temp in tempMin..tempMax) {
                    val nx = tempToX(node.temp)
                    val ny = pwmToY(node.pwm)
                    drawCircle(
                        color = colors.primaryBright,
                        radius = 3.5.dp.toPx(),
                        center = Offset(nx, ny),
                    )
                    drawCircle(
                        color = colors.surfaceLowest,
                        radius = 1.8.dp.toPx(),
                        center = Offset(nx, ny),
                    )
                }
            }

            // Target Temperature Setpoint Marker Line
            if (targetTempMarkerCelsius != null && targetTempMarkerCelsius in tempMin..tempMax) {
                val tx = tempToX(targetTempMarkerCelsius)
                drawLine(
                    color = colors.primaryBright,
                    start = Offset(tx, plotTop),
                    end = Offset(tx, plotBottom),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f),
                )
            }

            // 6. Draw Live Operating Point Marker (vertical dashed line + operating point dots)
            if (liveTemp != null && liveTemp in tempMin..tempMax) {
                val lx = tempToX(liveTemp)
                val currentPwm = currentPoints[liveTemp] ?: evaluateCurrentAt(liveTemp)
                val destPwm = draftPoints[liveTemp] ?: evaluateDraftAt(liveTemp)
                val currentY = pwmToY(currentPwm)
                val destY = pwmToY(destPwm)

                drawLine(
                    color = colors.borderOutline.copy(alpha = 0.5f),
                    start = Offset(lx, plotTop),
                    end = Offset(lx, plotBottom),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()), 0f),
                )

                if (showCurrentCurve) {
                    drawCircle(
                        color = colors.secondary,
                        radius = 4.dp.toPx(),
                        center = Offset(lx, currentY),
                    )
                    drawCircle(
                        color = colors.surfaceLowest,
                        radius = 2.dp.toPx(),
                        center = Offset(lx, currentY),
                    )
                }

                drawCircle(
                    color = colors.primaryBright.copy(alpha = pulseAlpha * 0.35f),
                    radius = (5 + pulseRadius).dp.toPx(),
                    center = Offset(lx, destY),
                )
                drawCircle(
                    color = colors.primaryBright,
                    radius = 4.5.dp.toPx(),
                    center = Offset(lx, destY),
                )
                drawCircle(
                    color = Color.White,
                    radius = 2.dp.toPx(),
                    center = Offset(lx, destY),
                )
            }
        }
    }
}

fun evaluateCurvePointsAt(
    points: List<CurvePoint>,
    temp: Double,
): Double = CurveMath.evaluateCurvePointsAt(points, temp)
