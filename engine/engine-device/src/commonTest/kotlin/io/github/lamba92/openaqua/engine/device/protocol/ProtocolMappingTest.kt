package io.github.lamba92.openaqua.engine.device.protocol

import io.github.lamba92.openaqua.model.FeatureState
import io.github.lamba92.openaqua.model.device.CoolantQualityTelemetry
import io.github.lamba92.openaqua.model.device.CoolingChannelTelemetry
import io.github.lamba92.openaqua.model.device.CopyFanConfig
import io.github.lamba92.openaqua.model.device.CurveFanConfig
import io.github.lamba92.openaqua.model.device.CurvePoint
import io.github.lamba92.openaqua.model.device.DetectedHardwareDevice
import io.github.lamba92.openaqua.model.device.DeviceAlias
import io.github.lamba92.openaqua.model.device.DeviceCapability
import io.github.lamba92.openaqua.model.device.DeviceConfig
import io.github.lamba92.openaqua.model.device.DeviceId
import io.github.lamba92.openaqua.model.device.DeviceRegistry
import io.github.lamba92.openaqua.model.device.DisplayConfig
import io.github.lamba92.openaqua.model.device.FanCapability
import io.github.lamba92.openaqua.model.device.FanChannelDescriptor
import io.github.lamba92.openaqua.model.device.FanLimits
import io.github.lamba92.openaqua.model.device.FixedFanConfig
import io.github.lamba92.openaqua.model.device.FlashConfigRequest
import io.github.lamba92.openaqua.model.device.ReportSigner
import io.github.lamba92.openaqua.model.device.RgbpxPortConfig
import io.github.lamba92.openaqua.model.device.TargetTempFanConfig
import io.github.lamba92.openaqua.model.device.UnconfiguredFanConfig
import io.github.lamba92.openaqua.model.device.findFanCapability
import io.github.lamba92.openaqua.model.device.flashableProtocol
import io.github.lamba92.openaqua.model.device.hardwareToLogicalSensorIndex
import io.github.lamba92.openaqua.model.device.logicalToHardwareSensorIndex
import io.github.lamba92.openaqua.model.device.requireCapability
import io.github.lamba92.openaqua.model.device.validateRequestMatchesDevice
import io.github.lamba92.openaqua.model.device.virtualSensorsChannelRange
import io.github.lamba92.openaqua.model.device.virtualSensorsStartChannel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProtocolMappingTest {
    @Test
    fun testHighFlowNextTemperatureOffsets() {
        val descriptor = DeviceRegistry.HIGH_FLOW_NEXT
        val report = UByteArray(descriptor.flashableProtocol.configReportLength)
        report[0x0A] = 0x37u
        report[0x2B] = 0xFFu
        report[0x2C] = 0xCEu
        report[0x2E] = 0x1Eu

        val config = ConfigParser.parseConfig(descriptor, report)
        assertEquals(listOf(0 to -0.5, 1 to 0.3), config.sensorOffsets.map { it.channel to it.offsetCelsius })
    }

    @Test
    fun testHighFlowNextCoolantTelemetry() {
        val descriptor = DeviceRegistry.HIGH_FLOW_NEXT
        val device =
            DetectedHardwareDevice(
                id = DeviceId.from("test-high-flow-next"),
                alias = DeviceAlias.from("high-flow-next-test"),
                type = descriptor.type,
                name = descriptor.name,
            )
        val report = UByteArray(descriptor.protocol.statusReportLength)
        report[0x51] = 0x05u
        report[0x52] = 0xC2u
        report[0x59] = 0x27u
        report[0x5A] = 0x10u
        report[0x5F] = 0x65u
        report[0x60] = 0xB3u

        val telemetry = StatusReportParser.parse(device, report)
        assertEquals(FeatureState.Active(1474), telemetry.flowRateDlH)
        assertEquals(CoolantQualityTelemetry(10_000, 26_035), telemetry.coolantQuality)
        assertEquals(CoolantQualityTelemetry(10_000, null), StatusReportParser.parse(device, report.copyOf(0x60)).coolantQuality)

        report[0x59] = 0xFFu
        report[0x5A] = 0xFFu
        report[0x5F] = 0u
        report[0x60] = 0u
        assertEquals(CoolantQualityTelemetry(null, 0), StatusReportParser.parse(device, report).coolantQuality)
    }

    @Test
    fun testAquaeroFanTelemetryLayout() {
        val layout = DeviceRegistry.AQUAERO.requireCapability<DeviceCapability.Fans>().telemetryLayout
        val report = ubyteArrayOf(0x05u, 0x97u, 0x12u, 0xFCu, 0x04u, 0xB0u, 0x00u, 0x8Du, 0x00u, 0xA9u)
        val fan = assertIs<CoolingChannelTelemetry.Connected>(StatusReportParser.parseFan(0, report, 0, layout))

        assertEquals(1431, fan.rpm)
        assertEquals(12.0, fan.voltageVolts)
        assertEquals(0.141, fan.currentAmps)
        assertEquals(1.69, fan.powerWatts)
        assertNull(fan.pwmPercent)
        assertEquals(48.6, fan.outputPercent)
    }

    @Test
    fun testOctoVirtualSensorsReportLayoutAndCrc() {
        val octo = DeviceRegistry.OCTO
        assertEquals(51, octo.requireCapability<DeviceCapability.VirtualSensors>().reportSize)

        val temperatures =
            mapOf(
                0 to 31.25,
                1 to 42.50,
            )

        val report = VirtualSensorsWriter.buildReport(octo, temperatures)
        assertEquals(51, report.size)
        assertEquals(0x04u.toUByte(), report[0])

        // Slot 0 (centi-C: 3125 = 0x0C35)
        assertEquals(0x0Cu.toUByte(), report[1])
        assertEquals(0x35u.toUByte(), report[2])
        // Slot 1 (centi-C: 4250 = 0x109A)
        assertEquals(0x10u.toUByte(), report[3])
        assertEquals(0x9Au.toUByte(), report[4])
        // Slot 2 (disabled: 0x7FFF)
        assertEquals(0x7Fu.toUByte(), report[5])
        assertEquals(0xFFu.toUByte(), report[6])

        // Types at offset 0x21 (33)
        assertEquals(3u.toUByte(), report[0x21])
        assertEquals(3u.toUByte(), report[0x21 + 1])
        assertEquals(0u.toUByte(), report[0x21 + 2])

        // Verify trailer CRC bytes are populated
        val readCrc = ((report[49].toInt() shl 8) or report[50].toInt()) and 0xFFFF
        assertTrue(readCrc != 0)
    }

    @Test
    fun testQuadroVirtualSensorsReportLayout() {
        val quadro = DeviceRegistry.QUADRO
        assertEquals(67, quadro.requireCapability<DeviceCapability.VirtualSensors>().reportSize)

        val report = VirtualSensorsWriter.buildReport(quadro, mapOf(0 to 25.0))
        assertEquals(67, report.size)
        assertEquals(0x04u.toUByte(), report[0])

        // Unknown 0x64 block at offset 0x31..0x40 (49..64)
        for (i in 0 until 16) {
            assertEquals(0x64u.toUByte(), report[0x31 + i])
        }

        // Verify trailer CRC bytes are populated
        val readCrc = ((report[65].toInt() shl 8) or report[66].toInt()) and 0xFFFF
        assertTrue(readCrc != 0)
    }

    @Test
    fun testFanSensorHardwareIndexMappingForOcto() {
        val octo = DeviceRegistry.OCTO
        val report = UByteArray(octo.flashableProtocol.configReportLength)
        val baseOffset = 0x5A // Fan 1 ctrl offset

        // 1. Physical sensor 0 (Sensor 1) -> hw index 0
        val curveSensor0 =
            CurveFanConfig(
                channel = 0,
                sensorIndex = 0,
                points = (0 until 16).map { CurvePoint(20.0 + it, 30.0 + it) },
            )
        ConfigWriter.encodeFanChannelConfig(report, baseOffset, curveSensor0, octo)
        val hwSensor0 = ((report[baseOffset + 3].toInt() shl 8) or report[baseOffset + 4].toInt())
        assertEquals(0, hwSensor0)

        val parsedSensor0 = ConfigParser.parseFanChannelConfig(report, baseOffset, channel = 0, descriptor = octo)
        assertIs<CurveFanConfig>(parsedSensor0)
        assertEquals(0, parsedSensor0.sensorIndex)

        // 2. Physical sensor 3 (Sensor 4) -> hw index 3
        val curveSensor3 = curveSensor0.copy(sensorIndex = 3)
        ConfigWriter.encodeFanChannelConfig(report, baseOffset, curveSensor3, octo)
        val hwSensor3 = ((report[baseOffset + 3].toInt() shl 8) or report[baseOffset + 4].toInt())
        assertEquals(3, hwSensor3)

        val parsedSensor3 = ConfigParser.parseFanChannelConfig(report, baseOffset, channel = 0, descriptor = octo)
        assertIs<CurveFanConfig>(parsedSensor3)
        assertEquals(3, parsedSensor3.sensorIndex)

        // 3. Virtual sensor 1 (Channel 4) -> hw index 5 (Flow sensor is 4)
        val curveVirtual1 = curveSensor0.copy(sensorIndex = 4)
        ConfigWriter.encodeFanChannelConfig(report, baseOffset, curveVirtual1, octo)
        val hwSensorVirt1 = ((report[baseOffset + 3].toInt() shl 8) or report[baseOffset + 4].toInt())
        assertEquals(5, hwSensorVirt1)

        val parsedVirt1 = ConfigParser.parseFanChannelConfig(report, baseOffset, channel = 0, descriptor = octo)
        assertIs<CurveFanConfig>(parsedVirt1)
        assertEquals(4, parsedVirt1.sensorIndex)

        // 4. Virtual sensor 16 (Channel 19) -> hw index 20
        val curveVirtual16 = curveSensor0.copy(sensorIndex = 19)
        ConfigWriter.encodeFanChannelConfig(report, baseOffset, curveVirtual16, octo)
        val hwSensorVirt16 = ((report[baseOffset + 3].toInt() shl 8) or report[baseOffset + 4].toInt())
        assertEquals(20, hwSensorVirt16)

        val parsedVirt16 = ConfigParser.parseFanChannelConfig(report, baseOffset, channel = 0, descriptor = octo)
        assertIs<CurveFanConfig>(parsedVirt16)
        assertEquals(19, parsedVirt16.sensorIndex)

        // 5. Hardware index 4 (Flow sensor) -> parsed as UnconfiguredFanConfig
        val curveByte = octo.findFanCapability<FanCapability.Curve>()?.modeByte?.toUByte() ?: 0x02u
        report[baseOffset + 0] = curveByte
        report[baseOffset + 3] = 0x00u
        report[baseOffset + 4] = 0x04u
        val parsedFlow = ConfigParser.parseFanChannelConfig(report, baseOffset, channel = 0, descriptor = octo)
        assertIs<UnconfiguredFanConfig>(parsedFlow)

        // 6. Target temp with Virtual sensor 1 (Channel 4)
        val targetTempConfig = TargetTempFanConfig(channel = 0, sensorIndex = 4, targetTempCelsius = 35.0)
        ConfigWriter.encodeFanChannelConfig(report, baseOffset, targetTempConfig, octo)
        val hwTargetTempSensor = ((report[baseOffset + 3].toInt() shl 8) or report[baseOffset + 4].toInt())
        assertEquals(5, hwTargetTempSensor)

        val parsedTargetTemp = ConfigParser.parseFanChannelConfig(report, baseOffset, channel = 0, descriptor = octo)
        assertIs<TargetTempFanConfig>(parsedTargetTemp)
        assertEquals(4, parsedTargetTemp.sensorIndex)
        assertEquals(35.0, parsedTargetTemp.targetTempCelsius)
    }

    @Test
    fun testFanLimitsEncodeAndParse() {
        val octo = DeviceRegistry.OCTO
        val report = UByteArray(octo.flashableProtocol.configReportLength)
        val setupOffset = 0x12 // Fan 1 setup offset

        val limits =
            FanLimits(
                minPowerPercent = 10.0,
                maxPowerPercent = 95.0,
                startBoost = true,
                holdMinPower = true,
                fallbackPowerPercent = 75.0,
            )

        ConfigWriter.encodeFanLimits(report, setupOffset, limits)

        // flags: holdMin (0x01) | startBoost (0x02) = 0x03
        assertEquals(0x03u.toUByte(), report[setupOffset])
        // min: 10.0% -> 1000 = 0x03E8
        assertEquals(0x03u.toUByte(), report[setupOffset + 1])
        assertEquals(0xE8u.toUByte(), report[setupOffset + 2])
        // max: 95.0% -> 9500 = 0x251C
        assertEquals(0x25u.toUByte(), report[setupOffset + 3])
        assertEquals(0x1Cu.toUByte(), report[setupOffset + 4])
        // fallback: 75.0% -> 7500 = 0x1D4C
        assertEquals(0x1Du.toUByte(), report[setupOffset + 5])
        assertEquals(0x4Cu.toUByte(), report[setupOffset + 6])

        val parsed = ConfigParser.parseFanLimits(report, setupOffset)
        assertEquals(10.0, parsed.minPowerPercent, 0.1)
        assertEquals(95.0, parsed.maxPowerPercent, 0.1)
        assertEquals(75.0, parsed.fallbackPowerPercent, 0.1)
        assertEquals(true, parsed.startBoost)
        assertEquals(true, parsed.holdMinPower)
    }

    @Test
    fun testApplyAndVerifyFlashConfigWithFanLimits() {
        val octo = DeviceRegistry.OCTO
        val report = UByteArray(octo.flashableProtocol.configReportLength)

        val limits =
            FanLimits(
                minPowerPercent = 0.0,
                maxPowerPercent = 100.0,
                startBoost = true,
                holdMinPower = false,
                fallbackPowerPercent = 100.0,
            )

        val request = FlashConfigRequest(fans = mapOf(3 to FixedFanConfig(channel = 3, powerPercent = 50.0, limits = limits)))
        ConfigWriter.applyFlashConfig(report, octo, request)

        val parsedConfig =
            ConfigParser.parseConfig(
                descriptor = octo,
                report = report,
            )

        ConfigWriter.verifyFlashConfig(request, parsedConfig)
        val readFan = parsedConfig.fans.firstOrNull { it.channel == 3 }
        assertEquals(0.0, readFan?.limits?.minPowerPercent)
        assertEquals(100.0, readFan?.limits?.maxPowerPercent)
    }

    @Test
    fun testValidateRequestMatchesDeviceValid() {
        val octo = DeviceRegistry.OCTO
        val validRequest =
            FlashConfigRequest(
                fans =
                    mapOf(
                        0 to
                            FixedFanConfig(
                                channel = 0,
                                powerPercent = 50.0,
                                limits =
                                    FanLimits(
                                        minPowerPercent = 10.0,
                                        maxPowerPercent = 90.0,
                                    ),
                            ),
                    ),
                sensorOffsets = mapOf(1 to 1.5),
                flowPulsesPerLiter = 450,
                rgbpx = mapOf(0 to RgbpxPortConfig(port = 0, ledCount = 10, brightnessPercent = 50)),
            )
        octo.validateRequestMatchesDevice(validRequest)
    }

    @Test
    fun testValidateRequestMatchesDeviceInvalidFanChannel() {
        val quadro = DeviceRegistry.QUADRO
        val invalidRequest =
            FlashConfigRequest(
                fans = mapOf(4 to FixedFanConfig(channel = 4, powerPercent = 50.0)),
            )
        val ex =
            assertFailsWith<IllegalArgumentException> {
                quadro.validateRequestMatchesDevice(invalidRequest)
            }
        assertEquals("Invalid fan channel 4 for Aquacomputer QUADRO", ex.message)
    }

    @Test
    fun testValidateRequestMatchesDeviceInvalidSensorChannel() {
        val d5Next = DeviceRegistry.D5_NEXT
        val invalidRequest =
            FlashConfigRequest(
                sensorOffsets = mapOf(1 to 2.0),
            )
        val ex =
            assertFailsWith<IllegalArgumentException> {
                d5Next.validateRequestMatchesDevice(invalidRequest)
            }
        assertEquals("Invalid sensor channel 1 for Aquacomputer D5 Next", ex.message)
    }

    @Test
    fun testValidateRequestMatchesDeviceInvalidRgbpxPort() {
        val quadro = DeviceRegistry.QUADRO
        val invalidRequest =
            FlashConfigRequest(
                rgbpx = mapOf(1 to RgbpxPortConfig(port = 1, ledCount = 10, brightnessPercent = 50)),
            )
        val ex =
            assertFailsWith<IllegalArgumentException> {
                quadro.validateRequestMatchesDevice(invalidRequest)
            }
        assertEquals("Invalid RGBpx port 1 for Aquacomputer QUADRO", ex.message)
    }

    @Test
    fun testValidateRequestMatchesDeviceUnsupportedFlowCalibration() {
        val d5Next = DeviceRegistry.D5_NEXT
        val invalidRequest =
            FlashConfigRequest(
                flowPulsesPerLiter = 500,
            )
        val ex =
            assertFailsWith<IllegalArgumentException> {
                d5Next.validateRequestMatchesDevice(invalidRequest)
            }
        assertEquals("Device Aquacomputer D5 Next does not support flow sensor calibration", ex.message)
    }

    @Test
    fun testValidateRequestMatchesDeviceUnsupportedDisplay() {
        val octo = DeviceRegistry.OCTO
        val invalidRequest =
            FlashConfigRequest(
                display = DisplayConfig(brightnessPercent = 80),
            )
        val ex =
            assertFailsWith<IllegalArgumentException> {
                octo.validateRequestMatchesDevice(invalidRequest)
            }
        assertEquals("Device Aquacomputer OCTO does not support display configuration", ex.message)
    }

    @Test
    fun testVirtualSensorsChannelMappingAndRange() {
        val octo = DeviceRegistry.OCTO
        assertEquals(4, octo.virtualSensorsStartChannel)
        assertEquals(4..19, octo.virtualSensorsChannelRange)
        assertEquals(0, VirtualSensorsWriter.channelToSlot(octo, 4))
        assertEquals(15, VirtualSensorsWriter.channelToSlot(octo, 19))

        val d5Next = DeviceRegistry.D5_NEXT
        assertEquals(1, d5Next.virtualSensorsStartChannel)
        assertEquals(1..8, d5Next.virtualSensorsChannelRange)
        assertEquals(0, VirtualSensorsWriter.channelToSlot(d5Next, 1))
        assertEquals(7, VirtualSensorsWriter.channelToSlot(d5Next, 8))

        val exOcto =
            assertFailsWith<IllegalArgumentException> {
                VirtualSensorsWriter.channelToSlot(octo, 3)
            }
        assertEquals("Channel 3 is not a valid virtual sensor for Aquacomputer OCTO (valid channels: 4..19)", exOcto.message)

        val reportFromChannels =
            VirtualSensorsWriter.buildReportFromChannels(
                descriptor = octo,
                temperaturesByChannel = mapOf(4 to 30.0, 5 to 40.0),
            )
        assertEquals(51, reportFromChannels.size)
        assertEquals(0x04u.toUByte(), reportFromChannels[0])
    }

    @Test
    fun testParseConfigWithBasicFanUsesStandardLimits() {
        val octo = DeviceRegistry.OCTO
        val basicDescriptor =
            octo.copy(
                capabilities =
                    octo.capabilities.map { cap ->
                        when (cap) {
                            is DeviceCapability.Fans -> {
                                cap.copy(
                                    channels =
                                        cap.channels.map {
                                            when (it.channel) {
                                                0 -> FanChannelDescriptor.Basic(it.channel, it.ctrlOffset, it.statusOffset)
                                                else -> it
                                            }
                                        },
                                )
                            }

                            else -> {
                                cap
                            }
                        }
                    },
            )
        val report = UByteArray(basicDescriptor.flashableProtocol.configReportLength)
        val config = ConfigParser.parseConfig(basicDescriptor, report)
        assertEquals(FanLimits.Standard, config.fans.first { it.channel == 0 }.limits)
    }

    @Test
    fun testApplyFlashConfigFailsWhenFanLacksLimits() {
        val octo = DeviceRegistry.OCTO
        val basicDescriptor =
            octo.copy(
                capabilities =
                    octo.capabilities.map { cap ->
                        when (cap) {
                            is DeviceCapability.Fans -> {
                                cap.copy(
                                    channels =
                                        cap.channels.map {
                                            when (it.channel) {
                                                0 -> FanChannelDescriptor.Basic(it.channel, it.ctrlOffset, it.statusOffset)
                                                else -> it
                                            }
                                        },
                                )
                            }

                            else -> {
                                cap
                            }
                        }
                    },
            )
        val report = UByteArray(basicDescriptor.flashableProtocol.configReportLength)
        val request =
            FlashConfigRequest(
                fans = mapOf(0 to FixedFanConfig(channel = 0, powerPercent = 50.0)),
            )

        val ex =
            assertFailsWith<IllegalArgumentException> {
                ConfigWriter.applyFlashConfig(report, basicDescriptor, request)
            }
        assertEquals("Fan channel 0 does not support fan limits on Aquacomputer OCTO", ex.message)
    }

    @Test
    fun testVerifyFlashConfigFailsOnLimitsMismatch() {
        val octo = DeviceRegistry.OCTO
        val expected =
            FlashConfigRequest(
                fans =
                    mapOf(
                        0 to
                            FixedFanConfig(
                                channel = 0,
                                powerPercent = 50.0,
                                limits = FanLimits(minPowerPercent = 10.0, maxPowerPercent = 90.0),
                            ),
                    ),
            )
        val actual =
            DeviceConfig(
                fans =
                    listOf(
                        FixedFanConfig(
                            channel = 0,
                            powerPercent = 50.0,
                            limits = FanLimits(minPowerPercent = 20.0, maxPowerPercent = 90.0),
                        ),
                    ),
            )

        val ex =
            assertFailsWith<IllegalStateException> {
                ConfigWriter.verifyFlashConfig(expected, actual)
            }
        assertTrue(ex.message?.contains("Verification failed on fan 0 minPower: expected 10.0%, read 20.0%") == true)
    }

    @Test
    fun testD5NextChannelOffsets() {
        val d5Next = DeviceRegistry.D5_NEXT
        val channels = d5Next.requireCapability<DeviceCapability.Fans>().channels
        val pump = assertIs<FanChannelDescriptor.WithLimits>(channels.first { it.channel == 0 })
        val fan = assertIs<FanChannelDescriptor.WithLimits>(channels.first { it.channel == 1 })

        assertEquals(0x96, pump.ctrlOffset)
        assertEquals(0x38, pump.setupOffset)
        assertEquals(0x6C, pump.statusOffset)

        assertEquals(0x41, fan.ctrlOffset)
        assertEquals(0x2F, fan.setupOffset)
        assertEquals(0x5F, fan.statusOffset)
    }

    @Test
    fun testParseFanLimitsClampsOutOfRangeValues() {
        val report = UByteArray(10)
        // Simulate out-of-range report: raw min = 12000 (120%), raw max = 5000 (50%), raw fallback = 47100 (471%)
        report[0] = 0x03u
        report[1] = 0x2Eu
        report[2] = 0xE0u // 12000
        report[3] = 0x13u
        report[4] = 0x88u // 5000
        report[5] = 0xB7u
        report[6] = 0xFCu // 47100 -> 471.0%

        val limits = ConfigParser.parseFanLimits(report, 0)
        assertEquals(50.0, limits.maxPowerPercent)
        assertEquals(50.0, limits.minPowerPercent) // clamped to max
        assertEquals(100.0, limits.fallbackPowerPercent) // clamped to 100
    }

    @Test
    fun testQuadroFollowFanModeEncodingAndParsing() {
        val quadro = DeviceRegistry.QUADRO
        val report = UByteArray(quadro.flashableProtocol.configReportLength)
        val baseOffset = 0x36 // Fan 0 ctrl offset on QUADRO

        // Issue #8: Fan 0 follows Fan 1 -> mode 0x03 + 1 = 0x04
        val followConfig = CopyFanConfig(channel = 0, sourceChannel = 1)
        ConfigWriter.encodeFanChannelConfig(report, baseOffset, followConfig, quadro)

        assertEquals(0x04u.toUByte(), report[baseOffset])
        assertEquals(0xFFu.toUByte(), report[baseOffset + 3])
        assertEquals(0xFFu.toUByte(), report[baseOffset + 4])

        val parsed = ConfigParser.parseFanChannelConfig(report, baseOffset, channel = 0, descriptor = quadro)
        assertIs<CopyFanConfig>(parsed)
        assertEquals(0, parsed.channel)
        assertEquals(1, parsed.sourceChannel)

        // Verify FlashConfig verification passes
        val actualDeviceConfig = DeviceConfig(fans = listOf(parsed))
        val expectedRequest = FlashConfigRequest(fans = mapOf(0 to followConfig))
        ConfigWriter.verifyFlashConfig(expectedRequest, actualDeviceConfig)

        // Self-following mode (0x03 + 0 = 0x03) parses as UnconfiguredFanConfig
        report[baseOffset] = 0x03u
        val parsedSelf = ConfigParser.parseFanChannelConfig(report, baseOffset, channel = 0, descriptor = quadro)
        assertIs<UnconfiguredFanConfig>(parsedSelf)
        assertEquals(3, parsedSelf.rawMode)

        // Out-of-bounds follow channel for QUADRO (max source channel is 3, mode 0x06)
        val invalidFollow = CopyFanConfig(channel = 0, sourceChannel = 4)
        assertFailsWith<IllegalStateException> {
            ConfigWriter.encodeFanChannelConfig(report, baseOffset, invalidFollow, quadro)
        }
    }

    @Test
    fun testOctoFollowFanModeEncodingAndParsing() {
        val octo = DeviceRegistry.OCTO
        val report = UByteArray(octo.flashableProtocol.configReportLength)
        val baseOffset = 0x36

        // OCTO supports channels 0..7, so follow mode goes up to 0x03 + 7 = 0x0A
        val followConfig = CopyFanConfig(channel = 0, sourceChannel = 7)
        ConfigWriter.encodeFanChannelConfig(report, baseOffset, followConfig, octo)

        assertEquals(0x0Au.toUByte(), report[baseOffset])

        val parsed = ConfigParser.parseFanChannelConfig(report, baseOffset, channel = 0, descriptor = octo)
        assertIs<CopyFanConfig>(parsed)
        assertEquals(7, parsed.sourceChannel)
    }

    @Test
    fun testUnsupportedOrUnknownModeFallback() {
        val quadro = DeviceRegistry.QUADRO
        val report = UByteArray(quadro.flashableProtocol.configReportLength)
        val baseOffset = 0x36

        // 0x48 (TwoPoint mode) is not supported on QUADRO (only on Aquaero)
        report[baseOffset] = 0x48u
        val parsed = ConfigParser.parseFanChannelConfig(report, baseOffset, channel = 0, descriptor = quadro)
        assertIs<UnconfiguredFanConfig>(parsed)
        assertEquals(0x48, parsed.rawMode)
    }

    @Test
    fun testSensorIndexHardwareMapping() {
        val octo = DeviceRegistry.OCTO
        // Physical sensors 0..3 map 1:1
        assertEquals(0, octo.logicalToHardwareSensorIndex(0))
        assertEquals(3, octo.logicalToHardwareSensorIndex(3))
        assertEquals(0, octo.hardwareToLogicalSensorIndex(0))
        assertEquals(3, octo.hardwareToLogicalSensorIndex(3))

        // Hardware slot 4 is Flow sensor -> null logical
        assertEquals(null, octo.hardwareToLogicalSensorIndex(4))

        // Virtual sensors (logical 4..19) map to hardware 5..20
        assertEquals(5, octo.logicalToHardwareSensorIndex(4))
        assertEquals(20, octo.logicalToHardwareSensorIndex(19))
        assertEquals(4, octo.hardwareToLogicalSensorIndex(5))
        assertEquals(19, octo.hardwareToLogicalSensorIndex(20))

        // Device without hwSensorSlot (e.g. AQUAERO) maps 1:1
        val aquaero = DeviceRegistry.AQUAERO
        assertEquals(4, aquaero.logicalToHardwareSensorIndex(4))
        assertEquals(4, aquaero.hardwareToLogicalSensorIndex(4))
    }

    @Test
    fun testPrepareFlashReportsSequencing() {
        val octo = DeviceRegistry.OCTO
        val report = UByteArray(octo.flashableProtocol.configReportLength)
        val request = FlashConfigRequest(flowPulsesPerLiter = 450)

        val octoReports = ConfigWriter.prepareFlashReports(report, octo, request)
        assertEquals(2, octoReports.size)
        assertEquals(octo.flashableProtocol.configReportLength, octoReports[0].size)
        assertEquals(11, octoReports[1].size)
        assertEquals(ConfigWriter.SECONDARY_COMMIT_REPORT.toList(), octoReports[1].toList())

        val aquaero = DeviceRegistry.AQUAERO
        val aquaeroReport = UByteArray(aquaero.flashableProtocol.configReportLength)
        val aquaeroReports = ConfigWriter.prepareFlashReports(aquaeroReport, aquaero, FlashConfigRequest())
        assertEquals(2, aquaeroReports.size)
        assertEquals(aquaeroReport.toList(), aquaeroReports[0].toList())
        assertEquals(ubyteArrayOf(0x06u, 0x00u, 0x02u, 0x00u, 0x00u, 0x00u, 0x00u).toList(), aquaeroReports[1].toList())

        val highFlowUsb = DeviceRegistry.HIGH_FLOW_USB
        val hfReport = UByteArray(64)
        assertFailsWith<IllegalStateException> {
            ConfigWriter.prepareFlashReports(hfReport, highFlowUsb, FlashConfigRequest())
        }
    }

    @Test
    fun testReportSignerCrc16UsbInPlace() {
        val buffer = UByteArray(5)
        buffer[0] = 0x01u
        buffer[1] = 0x02u
        buffer[2] = 0x03u
        val returned = ReportSigner.Crc16Usb.sign(buffer)
        returned[0] = 0xAAu
        assertEquals(0xAAu.toUByte(), buffer[0])
        assertTrue(buffer[3] != 0x00u.toUByte() || buffer[4] != 0x00u.toUByte())
    }
}
