package io.github.lamba92.openaqua.app.feature.device.sensors

import androidx.compose.runtime.Composable
import io.github.lamba92.openaqua.app.feature.device.common.ChannelName
import io.github.lamba92.openaqua.app.feature.device.common.SensorItem
import io.github.lamba92.openaqua.app.feature.device.common.resolveSensorName
import io.github.lamba92.openaqua.app.model.SensorTargetType
import io.github.lamba92.openaqua.app.model.VirtualSensorFeedSource
import io.github.lamba92.openaqua.model.device.DeviceId
import io.github.lamba92.openaqua.model.device.SensorChannelKind
import io.github.lamba92.openaqua.model.host.HostSensorId

sealed interface VirtualSensorFeedDraft {
    data object None : VirtualSensorFeedDraft

    data class Host(
        val sensorId: HostSensorId? = null,
    ) : VirtualSensorFeedDraft

    data class Device(
        val deviceId: DeviceId? = null,
        val channel: Int? = null,
    ) : VirtualSensorFeedDraft
}

fun VirtualSensorFeedDraft.toFeedSource(): VirtualSensorFeedSource? =
    when (this) {
        VirtualSensorFeedDraft.None -> {
            null
        }

        is VirtualSensorFeedDraft.Host -> {
            sensorId?.let { VirtualSensorFeedSource.Host(it) }
        }

        is VirtualSensorFeedDraft.Device -> {
            when {
                deviceId != null && channel != null -> VirtualSensorFeedSource.Device(deviceId, channel)
                else -> null
            }
        }
    }

fun VirtualSensorFeedSource?.toDraft(): VirtualSensorFeedDraft =
    when (this) {
        null -> VirtualSensorFeedDraft.None
        is VirtualSensorFeedSource.Host -> VirtualSensorFeedDraft.Host(sensorId)
        is VirtualSensorFeedSource.Device -> VirtualSensorFeedDraft.Device(deviceId, channel)
    }

data class HostSensorOption(
    val id: HostSensorId,
    val name: String,
    val liveTemp: Double?,
)

data class DeviceSensorOption(
    val channel: Int,
    val kind: SensorChannelKind,
    val name: ChannelName = ChannelName.Default,
    val liveTemp: Double?,
)

@Composable
fun DeviceSensorOption.resolveName(): String = name.resolveSensorName(channel = channel, kind = kind)

data class AquaDeviceOption(
    val deviceId: DeviceId,
    val name: String,
    val sensors: List<DeviceSensorOption>,
)

/**
 * Flow sensor state shown on the sensors screen.
 *
 * @property rateDlH Live flow rate in deciliters per hour, or `null` when the sensor reports no flow / is disconnected.
 * @property pulsesPerLiter Impulse calibration currently stored on the device, or `null` when unset or not calibratable.
 * @property isCalibratable Whether the device accepts a pulses-per-liter calibration write (e.g. OCTO, QUADRO).
 */
data class FlowSensorItem(
    val rateDlH: Int?,
    val pulsesPerLiter: Int?,
    val isCalibratable: Boolean,
) {
    val rateLitersPerHour: Double?
        get() = rateDlH?.let { it / 10.0 }

    companion object {
        /** Valid range of the 16-bit impulse calibration register. */
        val PULSES_RANGE: IntRange = 1..65535
    }
}

sealed interface SensorsUiState {
    data object Loading : SensorsUiState

    data class Ready(
        val sensors: List<SensorItem>,
        val selectedSensorChannel: Int,
        val flowSensor: FlowSensorItem? = null,
        val isFlowSensorSelected: Boolean = false,
        val flowPulsesDraft: Int? = null,
        val isFlashingFlowPulses: Boolean = false,
        val hideDisconnectedSensors: Boolean = false,
        val hideUnconfiguredVirtualSensors: Boolean = false,
        val availableHostSensors: List<HostSensorOption> = emptyList(),
        val availableAquaDevices: List<AquaDeviceOption> = emptyList(),
        val virtualFeedDrafts: Map<Int, VirtualSensorFeedDraft> = emptyMap(),
        val offsetDrafts: Map<Int, Double> = emptyMap(),
        val isFlashingOffset: Boolean = false,
        val isApplyingVirtualFeed: Boolean = false,
    ) : SensorsUiState {
        val selectedSensor: SensorItem?
            get() = sensors.firstOrNull { it.channel == selectedSensorChannel }

        fun isSensorOffsetModified(sensor: SensorItem): Boolean {
            if (sensor.telemetry.kind == SensorChannelKind.VIRTUAL) return false
            val draft = offsetDrafts[sensor.channel] ?: return false
            return draft != sensor.calibrationOffset
        }

        fun isVirtualFeedModified(sensor: SensorItem): Boolean {
            if (sensor.telemetry.kind != SensorChannelKind.VIRTUAL) return false
            val draft = virtualFeedDrafts[sensor.channel] ?: return false
            return draft.toFeedSource() != sensor.virtualFeedSource
        }

        fun isSensorModified(sensor: SensorItem): Boolean = isSensorOffsetModified(sensor) || isVirtualFeedModified(sensor)

        fun effectiveOffset(sensor: SensorItem): Double = offsetDrafts[sensor.channel] ?: sensor.calibrationOffset

        fun effectiveVirtualFeedDraft(sensor: SensorItem): VirtualSensorFeedDraft = virtualFeedDrafts[sensor.channel] ?: sensor.virtualFeedSource.toDraft()

        val isFlowPulsesModified: Boolean
            get() = flowPulsesDraft != null && flowPulsesDraft != flowSensor?.pulsesPerLiter

        val effectiveFlowPulses: Int?
            get() = flowPulsesDraft ?: flowSensor?.pulsesPerLiter
    }
}

sealed interface SensorsUiEvent {
    value class SelectSensor(
        val channel: Int,
    ) : SensorsUiEvent

    data class RenameSensor(
        val channel: Int,
        val name: ChannelName,
    ) : SensorsUiEvent

    data object ToggleShowAllSensors : SensorsUiEvent

    data class SetSensorTargetType(
        val channel: Int,
        val targetType: SensorTargetType,
    ) : SensorsUiEvent

    data class UpdateVirtualFeedDraft(
        val channel: Int,
        val draft: VirtualSensorFeedDraft,
    ) : SensorsUiEvent

    value class ApplyVirtualFeed(
        val channel: Int,
    ) : SensorsUiEvent

    value class DiscardVirtualFeedDraft(
        val channel: Int,
    ) : SensorsUiEvent

    data class UpdateOffsetDraft(
        val channel: Int,
        val offset: Double,
    ) : SensorsUiEvent

    value class FlashOffset(
        val channel: Int,
    ) : SensorsUiEvent

    value class DiscardOffsetDraft(
        val channel: Int,
    ) : SensorsUiEvent

    data object SelectFlowSensor : SensorsUiEvent

    value class UpdateFlowPulsesDraft(
        val pulsesPerLiter: Int,
    ) : SensorsUiEvent

    data object DiscardFlowPulsesDraft : SensorsUiEvent

    data object FlashFlowPulses : SensorsUiEvent
}

sealed interface SensorsUiEffect
