package io.github.lamba92.openaqua.engine.device.hardware

import io.github.lamba92.openaqua.model.device.DeviceRegistry
import io.github.lamba92.openaqua.model.device.FanLimits
import io.github.lamba92.openaqua.model.device.FixedFanConfig
import io.github.lamba92.openaqua.model.device.FlashConfigRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class AquaeroFanConfigurationTest {
    @Test
    fun reusesExistingPresetAndEnablesFullOutputOnlyOnSelectedChannel() {
        val original = initialReport()
        original.setWord(0x55C, 10_000)
        val expected = original.copyOf()
        expected.enableDirectOutput()
        expected.setWord(0x21C, 0x5C)

        verifyFixedOutput(original, expected, 100.0)
    }

    @Test
    fun usesAnUnusedPresetWhenAnotherFanSharesTheOriginal() {
        val original = initialReport()
        original.setWord(0x21C, 0x5C)
        original.setWord(0x230, 0x5C)
        original.setWord(0x55C, 4_000)
        val expected = original.copyOf()
        expected.enableDirectOutput()
        expected.setWord(0x21C, 0x5D)
        expected.setWord(0x55E, 7_500)

        verifyFixedOutput(original, expected, 75.0)
    }

    @Test
    fun storesSelectedOutputWithoutScalingOrClipping() {
        for (power in listOf(0, 10, 17, 20, 50, 79, 80, 100)) {
            val original = initialReport()
            val expected = original.copyOf()
            expected.enableDirectOutput()
            expected.setWord(0x21C, 0x5C)
            expected.setWord(0x55C, power * 100)

            verifyFixedOutput(original, expected, power.toDouble())
        }
    }

    private fun UByteArray.enableDirectOutput() {
        setWord(0x210, 0)
        setWord(0x212, 10_000)
        this[0x21A] = 0x04u
    }

    private fun initialReport(): UByteArray =
        UByteArray(0xA93).apply {
            this[0] = 0x0Bu
            for (fan in 0..3) {
                val offset = 0x20C + fan * 0x14
                setWord(offset + 4, 3_000)
                setWord(offset + 6, 6_100)
                this[offset + 0x0E] = 0x05u
                this[offset + 0x0F] = 0x02u
                setWord(offset + 0x10, 0x58)
            }
            setWord(size - 2, 0x1234)
        }

    private fun verifyFixedOutput(
        original: UByteArray,
        expected: UByteArray,
        power: Double,
    ) {
        val raw = RawHidDevice("offline-aquaero", DeviceRegistry.AQUACOMPUTER_VENDOR_ID, DeviceRegistry.AQUAERO.productId)
        val reports = mutableListOf<UByteArray>()
        var stored = original.copyOf()
        val transport =
            object : RawHidDeviceTransport {
                override fun scanDevices(): List<RawHidDevice> = listOf(raw)

                override fun readFeatureReport(
                    device: RawHidDevice,
                    reportId: Int,
                    reportLength: Int,
                ): UByteArray {
                    assertEquals(raw, device)
                    assertEquals(0x0B, reportId)
                    assertEquals(0xA93, reportLength)
                    return stored.copyOf()
                }

                override fun streamInputReports(
                    device: RawHidDevice,
                    reportId: Int,
                    reportLength: Int,
                ): Flow<UByteArray> = emptyFlow()

                override fun writeFeatureReport(
                    device: RawHidDevice,
                    report: UByteArray,
                ) {
                    assertEquals(raw, device)
                    reports += report.copyOf()
                    if (reports.size == 2) stored = reports.first().copyOf()
                }

                override fun writeOutputReport(
                    device: RawHidDevice,
                    report: UByteArray,
                ): Unit = error("Unexpected output report")

                override suspend fun feedBulkReports(
                    device: RawHidDevice,
                    reports: Flow<UByteArray>,
                ): Unit = error("Unexpected bulk reports")
            }

        val controller = HardwareController(transport)
        val result =
            controller.flashConfig(
                controller.scanDevices().single(),
                FlashConfigRequest(
                    fans = mapOf(0 to FixedFanConfig(0, power)),
                ),
            )

        assertEquals(2, reports.size)
        assertContentEquals(expected.toByteArray(), reports[0].toByteArray())
        assertContentEquals(byteArrayOf(6, 0, 2, 0, 0, 0, 0), reports[1].toByteArray())
        assertEquals(FixedFanConfig(0, power, FanLimits.Standard), result.fans.first())
    }

    private fun UByteArray.setWord(
        offset: Int,
        value: Int,
    ) {
        this[offset] = (value ushr 8).toUByte()
        this[offset + 1] = value.toUByte()
    }
}
