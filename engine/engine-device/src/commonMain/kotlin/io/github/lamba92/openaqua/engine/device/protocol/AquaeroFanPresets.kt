package io.github.lamba92.openaqua.engine.device.protocol

import io.github.lamba92.openaqua.model.device.FanChannelConfig
import io.github.lamba92.openaqua.model.device.FanChannelDescriptor
import io.github.lamba92.openaqua.model.device.FanLimits
import io.github.lamba92.openaqua.model.device.FixedFanConfig
import io.github.lamba92.openaqua.model.device.UnconfiguredFanConfig
import kotlin.math.roundToInt

/** Aquaero uses numbered preset controllers as sources for physical fan outputs. */
internal object AquaeroFanPresets {
    private const val PRESET_BASE = 0x55C
    private const val FIRST_PRESET_SOURCE = 0x5C
    private const val LAST_PRESET_SOURCE = FIRST_PRESET_SOURCE + 31
    private const val SOURCE_OFFSET = 0x10
    private const val MIN_POWER_OFFSET = 0x04
    private const val MAX_POWER_OFFSET = 0x06
    private const val FLAGS_OFFSET = 0x0E
    private const val CONTROL_MODE_OFFSET = 0x0F

    fun parse(
        report: UByteArray,
        fan: FanChannelDescriptor.PresetControlled,
    ): FanChannelConfig {
        val source = report.readU16(fan.ctrlOffset + SOURCE_OFFSET)
        val minPower = report.readU16(fan.ctrlOffset + MIN_POWER_OFFSET).coerceAtMost(10_000)
        val maxPower = report.readU16(fan.ctrlOffset + MAX_POWER_OFFSET).coerceIn(minPower, 10_000)
        val flags = report[fan.ctrlOffset + FLAGS_OFFSET].toInt()
        val limits =
            FanLimits(
                minPowerPercent = minPower / 100.0,
                maxPowerPercent = maxPower / 100.0,
                holdMinPower = flags and 0x01 != 0,
                startBoost = flags and 0x04 != 0,
            )
        return if (source in FIRST_PRESET_SOURCE..LAST_PRESET_SOURCE) {
            FixedFanConfig(fan.channel, report.readU16(presetOffset(source)).coerceAtMost(10_000) / 100.0, limits)
        } else {
            UnconfiguredFanConfig(fan.channel, rawMode = source, limits = limits)
        }
    }

    fun apply(
        report: UByteArray,
        fan: FanChannelDescriptor.PresetControlled,
        config: FixedFanConfig,
    ) {
        require(report[fan.ctrlOffset + CONTROL_MODE_OFFSET].toInt() in listOf(0, 2)) {
            "Aquaero fan ${fan.channel + 1} must be in power or PWM mode for a fixed output"
        }
        val offset = fan.ctrlOffset + SOURCE_OFFSET
        val target = (config.powerPercent * 100).roundToInt()
        val current = report.readU16(offset)
        // The Linux driver uses the first four presets for manual control. Reusing an
        // existing value is safe even if other outputs already reference that preset.
        val preferred = FIRST_PRESET_SOURCE + fan.channel
        val candidates = listOf(preferred) + (FIRST_PRESET_SOURCE until FIRST_PRESET_SOURCE + 4).filter { it != preferred }
        val matching =
            current.takeIf { it in FIRST_PRESET_SOURCE..LAST_PRESET_SOURCE && report.readU16(presetOffset(it)) == target }
                ?: candidates.firstOrNull { report.readU16(presetOffset(it)) == target }
        val source =
            matching ?: candidates.firstOrNull { candidate ->
                // References may also appear in output blocks OpenAqua does not model.
                // Treat any matching word outside this fan's assignment as in use.
                (0 until report.lastIndex).none { it != offset && report.readU16(it) == candidate }
            } ?: error("No unused aquaero preset is available for fan ${fan.channel + 1}")
        // A preset is applied through the fan output's own range. Use the full
        // range so the preset reaches the output unchanged, including zero.
        report.writeU16(fan.ctrlOffset + MIN_POWER_OFFSET, 0)
        report.writeU16(fan.ctrlOffset + MAX_POWER_OFFSET, 10_000)
        val flagsOffset = fan.ctrlOffset + FLAGS_OFFSET
        report[flagsOffset] = (report[flagsOffset].toInt() and 0xFE).toUByte()
        if (matching == null) report.writeU16(presetOffset(source), target)
        if (source != current) report.writeU16(offset, source)
    }

    private fun presetOffset(source: Int): Int = PRESET_BASE + (source - FIRST_PRESET_SOURCE) * 2

    private fun UByteArray.readU16(offset: Int): Int = (this[offset].toInt() shl 8) or this[offset + 1].toInt()

    private fun UByteArray.writeU16(
        offset: Int,
        value: Int,
    ) {
        this[offset] = (value ushr 8).toUByte()
        this[offset + 1] = value.toUByte()
    }
}
