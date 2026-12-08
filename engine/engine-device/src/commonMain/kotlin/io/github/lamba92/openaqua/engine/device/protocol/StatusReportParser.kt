package io.github.lamba92.openaqua.engine.device.protocol

import io.github.lamba92.openaqua.model.FeatureState
import io.github.lamba92.openaqua.model.FeatureState.Active
import io.github.lamba92.openaqua.model.device.CoolantQualityTelemetry
import io.github.lamba92.openaqua.model.device.CoolingChannelKind
import io.github.lamba92.openaqua.model.device.CoolingChannelTelemetry
import io.github.lamba92.openaqua.model.device.DetectedHardwareDevice
import io.github.lamba92.openaqua.model.device.DeviceCapability
import io.github.lamba92.openaqua.model.device.DeviceTelemetry
import io.github.lamba92.openaqua.model.device.DeviceType
import io.github.lamba92.openaqua.model.device.FanTelemetryLayout
import io.github.lamba92.openaqua.model.device.SensorChannelKind
import io.github.lamba92.openaqua.model.device.SensorTelemetry
import io.github.lamba92.openaqua.model.device.descriptor
import io.github.lamba92.openaqua.model.device.findCapability
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * Parses raw HID status reports into high-level [DeviceTelemetry].
 */
object StatusReportParser {
    /**
     * Parses the binary status report of a detected device.
     *
     * @param device Detected device descriptor holder.
     * @param report Binary payload of the incoming HID status report.
     * @return Fully populated [DeviceTelemetry] snapshot.
     */
    fun parse(
        device: DetectedHardwareDevice,
        report: UByteArray,
    ): DeviceTelemetry {
        val descriptor = device.descriptor()
        val isAquastreamXt = descriptor.type == DeviceType.AQUASTREAM_XT
        val fans =
            when (val fansCap = descriptor.findCapability<DeviceCapability.Fans>()) {
                null -> {
                    emptyList()
                }

                else -> {
                    fansCap.channels.map { fan ->
                        if (isAquastreamXt) {
                            parseAquastreamXtCoolingChannel(fan.channel, report, fan.statusOffset, fan.kind)
                        } else {
                            parseFan(fan.channel, report, fan.statusOffset, fansCap.telemetryLayout, fan.kind)
                        }
                    }
                }
            }
        val tempCap = descriptor.findCapability<DeviceCapability.TemperatureSensors>()
        val physicalSensors =
            when (tempCap) {
                null -> {
                    emptyList()
                }

                else -> {
                    tempCap.sensors.map { sensor ->
                        val raw =
                            if (isAquastreamXt) {
                                readU16Le(report, sensor.statusOffset).toShort()
                            } else {
                                readI16Be(report, sensor.statusOffset)
                            }
                        parseTemp(sensor.channel, raw, tempCap.disconnectedSentinelsWhenReading, sensor.kind)
                    }
                }
            }
        val virtualSensors =
            when (val virtCap = descriptor.findCapability<DeviceCapability.VirtualSensors>()) {
                null -> {
                    emptyList()
                }

                else -> {
                    parseVirtualSensors(
                        report = report,
                        statusOffset = virtCap.statusOffset,
                        count = virtCap.count,
                        startChannel = tempCap?.sensors?.size ?: 0,
                        disconnectedSentinels = virtCap.disconnectedSentinelsWhenReading,
                    )
                }
            }
        val flowRateDlH =
            when (val flowCap = descriptor.findCapability<DeviceCapability.FlowSensor>()) {
                is DeviceCapability.FlowSensor -> {
                    when (val flowRaw = readU16Be(report, flowCap.statusOffset)) {
                        in 1..65534 -> Active(flowRaw)
                        else -> FeatureState.Disconnected
                    }
                }

                null -> {
                    FeatureState.Unsupported
                }
            }
        val display =
            when (descriptor.findCapability<DeviceCapability.Display>()) {
                is DeviceCapability.Display -> FeatureState.Disconnected
                null -> FeatureState.Unsupported
            }
        return DeviceTelemetry(
            fans = fans,
            sensors = physicalSensors + virtualSensors,
            flowRateDlH = flowRateDlH,
            display = display,
            coolantQuality =
                descriptor.findCapability<DeviceCapability.CoolantQuality>()?.let { capability ->
                    CoolantQualityTelemetry(
                        qualityCentiPercent =
                            capability.qualityPercentOffset
                                ?.takeIf { it in 0 until report.lastIndex }
                                ?.let { readU16Be(report, it) }
                                ?.takeIf { it in 0..10_000 },
                        conductivityNanoSiemensPerCm =
                            capability.conductivityOffset
                                ?.takeIf { it in 0 until report.lastIndex }
                                ?.let { readU16Be(report, it) },
                    )
                },
        )
    }

    private fun readU16Be(
        report: UByteArray,
        offset: Int,
    ): Int {
        if (offset + 1 >= report.size) return 0
        return ((report[offset].toInt() and 0xFF) shl 8) or (report[offset + 1].toInt() and 0xFF)
    }

    private fun readI16Be(
        report: UByteArray,
        offset: Int,
    ): Short {
        if (offset + 1 >= report.size) return 0
        return (((report[offset].toInt() and 0xFF) shl 8) or (report[offset + 1].toInt() and 0xFF)).toShort()
    }

    private fun readU16Le(
        report: UByteArray,
        offset: Int,
    ): Int {
        if (offset + 1 >= report.size) return 0
        return report[offset].toInt() or (report[offset + 1].toInt() shl 8)
    }

    private fun parseAquastreamXtCoolingChannel(
        channel: Int,
        report: UByteArray,
        speedOffset: Int,
        kind: CoolingChannelKind,
    ): CoolingChannelTelemetry {
        val isPump = kind == CoolingChannelKind.PUMP
        val period = readU16Le(report, speedOffset)
        if (period == 0 || (!isPump && readU16Le(report, 0x1D) == 0x04)) {
            return CoolingChannelTelemetry.Disconnected(channel, kind)
        }

        // The legacy report stores the tachometer period and scaled voltage/current samples.
        val rpm = ((if (isPump) 45_000_000.0 else 5_646_000.0) / period).roundToInt()
        val voltageVolts = if (isPump) readU16Le(report, 0x09) / 61.0 else readU16Le(report, 0x07) / 63.0
        val currentAmps =
            if (isPump) {
                ((readU16Le(report, 0x0B) * 1.76).roundToInt() - 52).coerceAtLeast(0) / 1000.0
            } else {
                null
            }
        return CoolingChannelTelemetry.Connected(
            channel = channel,
            kind = kind,
            rpm = rpm,
            powerWatts = currentAmps?.times(voltageVolts),
            voltageVolts = voltageVolts,
            currentAmps = currentAmps,
            pwmPercent = null,
        )
    }

    fun parseFan(
        channel: Int,
        report: UByteArray,
        baseOffset: Int,
        layout: FanTelemetryLayout = FanTelemetryLayout.Standard,
        kind: CoolingChannelKind = CoolingChannelKind.FAN,
    ): CoolingChannelTelemetry {
        val rawPwm = layout.pwmOffset?.let { readU16Be(report, baseOffset + it) }
        val rawVoltage = readU16Be(report, baseOffset + layout.voltageOffset)
        val rawCurrent = readU16Be(report, baseOffset + layout.currentOffset)
        val rawPower = readU16Be(report, baseOffset + layout.powerOffset)
        val rawRpm = readU16Be(report, baseOffset + layout.rpmOffset)
        val rawOutput = layout.outputPercentOffset?.let { readU16Be(report, baseOffset + it) }

        val pwmPercent = rawPwm?.let { round((it.toDouble() / 100.0) * 10.0) / 10.0 }
        val voltageVolts = round((rawVoltage.toDouble() / 100.0) * 100.0) / 100.0
        val currentAmps = round((rawCurrent.toDouble() / 1000.0) * 1000.0) / 1000.0
        val powerWatts = round((rawPower.toDouble() / 100.0) * 100.0) / 100.0

        val status = if (baseOffset + layout.statusOffset < report.size) report[baseOffset + layout.statusOffset].toInt() else 0
        val isDisconnected = rawRpm == 0 && ((status and layout.statusDisconnectedMask) != 0 || (currentAmps == 0.0 && powerWatts == 0.0))

        return if (isDisconnected) {
            CoolingChannelTelemetry.Disconnected(
                channel = channel,
                kind = kind,
            )
        } else {
            CoolingChannelTelemetry.Connected(
                channel = channel,
                kind = kind,
                rpm = rawRpm,
                powerWatts = powerWatts,
                voltageVolts = voltageVolts,
                currentAmps = currentAmps,
                pwmPercent = pwmPercent,
                outputPercent = rawOutput?.takeIf { it in 0..10_000 }?.div(100.0),
            )
        }
    }

    private fun parseTemp(
        channel: Int,
        raw: Short,
        disconnectedSentinels: Set<Short>,
        kind: SensorChannelKind = SensorChannelKind.PHYSICAL_NTC,
    ): SensorTelemetry =
        when (raw) {
            in disconnectedSentinels -> {
                SensorTelemetry.Disconnected(
                    channel = channel,
                    kind = kind,
                )
            }

            else -> {
                SensorTelemetry.Connected(
                    channel = channel,
                    kind = kind,
                    tempCelsius = round((raw.toDouble() / 100.0) * 10.0) / 10.0,
                )
            }
        }

    private fun parseVirtualSensors(
        report: UByteArray,
        statusOffset: Int,
        count: Int,
        startChannel: Int,
        disconnectedSentinels: Set<Short>,
    ): List<SensorTelemetry> =
        (0 until count).map { i ->
            val channel = startChannel + i
            val offset = statusOffset + (i * 2)
            val raw = readI16Be(report, offset)
            when (raw) {
                in disconnectedSentinels -> {
                    SensorTelemetry.Disconnected(
                        channel = channel,
                        kind = SensorChannelKind.VIRTUAL,
                    )
                }

                else -> {
                    SensorTelemetry.Connected(
                        channel = channel,
                        kind = SensorChannelKind.VIRTUAL,
                        tempCelsius = round((raw.toDouble() / 100.0) * 10.0) / 10.0,
                    )
                }
            }
        }
}
