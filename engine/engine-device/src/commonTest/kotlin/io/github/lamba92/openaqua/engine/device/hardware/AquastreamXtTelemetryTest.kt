package io.github.lamba92.openaqua.engine.device.hardware

import io.github.lamba92.openaqua.model.device.CoolingChannelKind
import io.github.lamba92.openaqua.model.device.CoolingChannelTelemetry
import io.github.lamba92.openaqua.model.device.DeviceRegistry
import io.github.lamba92.openaqua.model.device.SensorChannelKind
import io.github.lamba92.openaqua.model.device.SensorTelemetry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class AquastreamXtTelemetryTest {
    @Test
    fun readsFirmwareAndTelemetryWithFeatureReports() {
        val report = UByteArray(0x42)
        report[0] = 0x04u
        report.putU16Le(0x09, 732)
        report.putU16Le(0x0B, 292)
        report.putU16Le(0x0D, 4144)
        report.putU16Le(0x0F, 0x7FFF)
        report.putU16Le(0x11, 3080)
        report.putU16Le(0x13, 10_274)
        report.putU16Le(0x1B, 2000)
        report.putU16Le(0x1D, 0x04)
        report.putU16Le(0x32, 1018)

        val raw = RawHidDevice("test-pump", DeviceRegistry.AQUACOMPUTER_VENDOR_ID, DeviceRegistry.AQUASTREAM_XT.productId)
        var featureReads = 0
        val transport =
            object : RawHidDeviceTransport {
                override fun scanDevices(): List<RawHidDevice> = listOf(raw)

                override fun readFeatureReport(
                    device: RawHidDevice,
                    reportId: Int,
                    reportLength: Int,
                ): UByteArray {
                    assertEquals(raw, device)
                    assertEquals(0x04, reportId)
                    assertEquals(report.size, reportLength)
                    featureReads++
                    return report
                }

                override fun streamInputReports(
                    device: RawHidDevice,
                    reportId: Int,
                    reportLength: Int,
                ): Flow<UByteArray> = error("Unexpected interrupt input stream")

                override fun writeFeatureReport(
                    device: RawHidDevice,
                    report: UByteArray,
                ): Unit = error("Unexpected feature report write")

                override fun writeOutputReport(
                    device: RawHidDevice,
                    report: UByteArray,
                ): Unit = error("Unexpected output report write")

                override suspend fun feedBulkReports(
                    device: RawHidDevice,
                    reports: Flow<UByteArray>,
                ): Unit = error("Unexpected bulk report write")
            }

        val controller = HardwareController(transport)
        val device = controller.scanDevices().single()
        val telemetry = runBlocking { controller.streamTelemetry(device).first() }

        assertEquals(2, featureReads)
        assertEquals(1018, device.firmwareVersion)
        assertEquals(SensorTelemetry.Connected(0, tempCelsius = 41.4), telemetry.sensors[0])
        assertEquals(SensorTelemetry.Disconnected(1), telemetry.sensors[1])
        assertEquals(SensorTelemetry.Connected(2, SensorChannelKind.INTEGRATED_COOLANT, 30.8), telemetry.sensors[2])
        val pump = assertIs<CoolingChannelTelemetry.Connected>(telemetry.fans[0])
        assertEquals(CoolingChannelKind.PUMP, pump.kind)
        assertEquals(4380, pump.rpm)
        assertEquals(12.0, pump.voltageVolts)
        assertEquals(0.462, pump.currentAmps)
        assertNull(pump.pwmPercent)
        assertEquals(CoolingChannelTelemetry.Disconnected(1), telemetry.fans[1])
    }

    private fun UByteArray.putU16Le(
        offset: Int,
        value: Int,
    ) {
        this[offset] = value.toUByte()
        this[offset + 1] = (value shr 8).toUByte()
    }
}
