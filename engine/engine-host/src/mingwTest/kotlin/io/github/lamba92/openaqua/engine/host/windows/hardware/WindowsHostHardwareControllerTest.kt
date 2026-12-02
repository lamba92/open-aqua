package io.github.lamba92.openaqua.engine.host.windows.hardware

import io.github.lamba92.libhwmon.ControlMode
import io.github.lamba92.libhwmon.HardwareDescriptor
import io.github.lamba92.libhwmon.HardwareId
import io.github.lamba92.libhwmon.HardwareReading
import io.github.lamba92.libhwmon.HardwareType
import io.github.lamba92.libhwmon.HwmonClient
import io.github.lamba92.libhwmon.HwmonNotSupportedException
import io.github.lamba92.libhwmon.SensorDescriptor
import io.github.lamba92.libhwmon.SensorId
import io.github.lamba92.libhwmon.SensorReading
import io.github.lamba92.libhwmon.SensorType
import io.github.lamba92.libhwmon.TelemetrySnapshot
import io.github.lamba92.openaqua.model.host.HostDeviceType
import io.github.lamba92.openaqua.model.host.HostFanControlRequest
import io.github.lamba92.openaqua.model.host.HostFanDescriptor
import io.github.lamba92.openaqua.model.host.HostFanId
import io.github.lamba92.openaqua.model.host.HostFanTelemetry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class WindowsHostHardwareControllerTest {
    private class FakeHwmonClient(
        private val hardwareTree: List<HardwareDescriptor> = emptyList(),
        private val failingSetControlIds: Set<SensorId> = emptySet(),
    ) : HwmonClient {
        val softwareCommands = mutableListOf<Pair<SensorId, Float>>()
        val softwareCommandReceived = CompletableDeferred<Unit>()
        val defaultRestorations = mutableListOf<SensorId>()
        var restoreAllCalls = 0
        var closed = false

        override suspend fun getHardwareTree(): List<HardwareDescriptor> = hardwareTree

        override suspend fun sampleTelemetry(): TelemetrySnapshot = TelemetrySnapshot(emptyList())

        override fun telemetryFlow(interval: Duration): Flow<TelemetrySnapshot> = emptyFlow()

        override suspend fun setControlSoftware(
            sensorId: SensorId,
            percent: Float,
        ) {
            if (sensorId in failingSetControlIds) {
                throw HwmonNotSupportedException("Simulated failure for $sensorId")
            }
            softwareCommands.add(sensorId to percent)
            softwareCommandReceived.complete(Unit)
        }

        override suspend fun setControlDefault(sensorId: SensorId) {
            defaultRestorations.add(sensorId)
        }

        override suspend fun restoreAllControlDefaults() {
            restoreAllCalls++
        }

        override fun close() {
            closed = true
        }
    }

    @Test
    fun zeroRpmHostFansIncludingGpuAreDisconnectedAndSpinningFansStayControllable() {
        val snapshot =
            TelemetrySnapshot(
                hardware =
                    listOf(
                        HardwareReading(
                            id = HardwareId("/motherboard"),
                            name = "ASUS ROG",
                            type = HardwareType.MOTHERBOARD,
                            subHardware =
                                listOf(
                                    HardwareReading(
                                        id = HardwareId("/lpc/nct6798d"),
                                        name = "Nuvoton NCT6798D",
                                        type = HardwareType.SUPER_IO,
                                        sensors =
                                            listOf(
                                                SensorReading(
                                                    id = SensorId("/lpc/nct6798d/fan/0"),
                                                    name = "CPU Fan",
                                                    type = SensorType.FAN,
                                                    value = 0f,
                                                ),
                                                SensorReading(
                                                    id = SensorId("/lpc/nct6798d/control/0"),
                                                    name = "CPU Fan",
                                                    type = SensorType.CONTROL,
                                                    value = 0f,
                                                    controlMode = ControlMode.DEFAULT,
                                                ),
                                                SensorReading(
                                                    id = SensorId("/lpc/nct6798d/fan/1"),
                                                    name = "Chassis Fan 1",
                                                    type = SensorType.FAN,
                                                    value = 1150f,
                                                ),
                                                SensorReading(
                                                    id = SensorId("/lpc/nct6798d/control/1"),
                                                    name = "Chassis Fan 1",
                                                    type = SensorType.CONTROL,
                                                    value = 45f,
                                                    controlMode = ControlMode.SOFTWARE,
                                                ),
                                                SensorReading(
                                                    id = SensorId("/lpc/nct6798d/fan/2"),
                                                    name = "Opt Fan",
                                                    type = SensorType.FAN,
                                                    value = 0f,
                                                ),
                                            ),
                                    ),
                                ),
                        ),
                        HardwareReading(
                            id = HardwareId("/gpu-nvidia/0"),
                            name = "NVIDIA GeForce RTX 4090",
                            type = HardwareType.GPU_NVIDIA,
                            sensors =
                                listOf(
                                    SensorReading(
                                        id = SensorId("/gpu-nvidia/0/fan/0"),
                                        name = "GPU Fan 1",
                                        type = SensorType.FAN,
                                        value = 0f,
                                    ),
                                    SensorReading(
                                        id = SensorId("/gpu-nvidia/0/control/0"),
                                        name = "GPU Fan 1",
                                        type = SensorType.CONTROL,
                                        value = 0f,
                                        controlMode = ControlMode.DEFAULT,
                                    ),
                                    SensorReading(
                                        id = SensorId("/gpu-nvidia/0/fan/1"),
                                        name = "GPU Fan 2",
                                        type = SensorType.FAN,
                                        value = 0f,
                                    ),
                                    SensorReading(
                                        id = SensorId("/gpu-nvidia/0/control/1"),
                                        name = "GPU Fan 2",
                                        type = SensorType.CONTROL,
                                        value = 40f,
                                        controlMode = ControlMode.SOFTWARE,
                                    ),
                                    SensorReading(
                                        id = SensorId("/gpu-nvidia/0/fan/2"),
                                        name = "GPU Fan 3",
                                        type = SensorType.FAN,
                                        value = 1320f,
                                    ),
                                    SensorReading(
                                        id = SensorId("/gpu-nvidia/0/control/2"),
                                        name = "GPU Fan 3",
                                        type = SensorType.CONTROL,
                                        value = 50f,
                                        controlMode = ControlMode.DEFAULT,
                                    ),
                                ),
                        ),
                        HardwareReading(
                            id = HardwareId("/aqua/octo/0"),
                            name = "Aquacomputer OCTO",
                            type = HardwareType.CONTROLLER,
                            sensors =
                                listOf(
                                    SensorReading(
                                        id = SensorId("/aqua/octo/0/fan/0"),
                                        name = "Fan 1",
                                        type = SensorType.FAN,
                                        value = 1200f,
                                    ),
                                ),
                        ),
                    ),
            )

        val telemetry = snapshot.toHostTelemetry()
        val fansById = telemetry.fans.associateBy { it.id.value }

        assertIs<HostFanTelemetry.Disconnected>(fansById["/lpc/nct6798d/fan/0"])
        val chassis = assertIs<HostFanTelemetry.Controllable>(fansById["/lpc/nct6798d/fan/1"])
        assertEquals(1150, chassis.rpm)
        assertEquals(45.0, chassis.pwmPercent)
        assertEquals(false, chassis.isFollowingBiosCurve)
        assertIs<HostFanTelemetry.Disconnected>(fansById["/lpc/nct6798d/fan/2"])

        assertIs<HostFanTelemetry.Disconnected>(fansById["/gpu-nvidia/0/fan/0"])
        assertIs<HostFanTelemetry.Disconnected>(fansById["/gpu-nvidia/0/fan/1"])

        val gpuSpinning = assertIs<HostFanTelemetry.Controllable>(fansById["/gpu-nvidia/0/fan/2"])
        assertEquals(1320, gpuSpinning.rpm)
        assertEquals(50.0, gpuSpinning.pwmPercent)
        assertEquals(true, gpuSpinning.isFollowingBiosCurve)

        assertTrue("/aqua/octo/0/fan/0" !in fansById)
    }

    @Test
    fun streamFanControlResolvesControlSensorAndRestoresDefaultsOnCancelAndFailureIsolation(): Unit =
        runBlocking {
            val tree =
                listOf(
                    HardwareDescriptor(
                        id = HardwareId("/motherboard"),
                        name = "ASUS ROG",
                        type = HardwareType.MOTHERBOARD,
                        subHardware =
                            listOf(
                                HardwareDescriptor(
                                    id = HardwareId("/lpc/nct6798d"),
                                    name = "Nuvoton NCT6798D",
                                    type = HardwareType.SUPER_IO,
                                    sensors =
                                        listOf(
                                            SensorDescriptor(
                                                id = SensorId("/lpc/nct6798d/fan/0"),
                                                name = "CPU Fan",
                                                index = 0,
                                                type = SensorType.FAN,
                                                hasControl = false,
                                            ),
                                            SensorDescriptor(
                                                id = SensorId("/lpc/nct6798d/control/0"),
                                                name = "CPU Fan",
                                                index = 0,
                                                type = SensorType.CONTROL,
                                                hasControl = true,
                                            ),
                                            SensorDescriptor(
                                                id = SensorId("/lpc/nct6798d/fan/1"),
                                                name = "Broken Header",
                                                index = 1,
                                                type = SensorType.FAN,
                                                hasControl = false,
                                            ),
                                            SensorDescriptor(
                                                id = SensorId("/lpc/nct6798d/control/1"),
                                                name = "Broken Header",
                                                index = 1,
                                                type = SensorType.CONTROL,
                                                hasControl = true,
                                            ),
                                        ),
                                ),
                            ),
                    ),
                )

            val fakeClient =
                FakeHwmonClient(
                    hardwareTree = tree,
                    failingSetControlIds = setOf(SensorId("/lpc/nct6798d/control/1")),
                )
            val controller = WindowsHostHardwareController(fakeClient)

            val hostInfo = controller.getHostInfo()
            assertEquals(1, hostInfo.devices.size)
            val motherboard = hostInfo.devices.first()
            assertEquals(HostDeviceType.MOTHERBOARD, motherboard.type)
            assertEquals(2, motherboard.fans.size)
            assertIs<HostFanDescriptor.Controllable>(motherboard.fans.first())

            val requests = Channel<HostFanControlRequest>(Channel.UNLIMITED)
            val streamJob =
                launch {
                    controller.streamFanControl(requests.consumeAsFlow())
                }

            requests.send(HostFanControlRequest(HostFanId("/lpc/nct6798d/fan/1"), 50.0))
            requests.send(HostFanControlRequest(HostFanId("/lpc/nct6798d/fan/0"), 72.5))

            withTimeout(2.seconds) {
                fakeClient.softwareCommandReceived.await()
            }

            assertEquals(
                listOf(SensorId("/lpc/nct6798d/control/0") to 72.5f),
                fakeClient.softwareCommands,
            )

            controller.restoreFanDefault(HostFanId("/lpc/nct6798d/fan/0"))
            assertEquals(listOf(SensorId("/lpc/nct6798d/control/0")), fakeClient.defaultRestorations)

            requests.close()
            streamJob.cancelAndJoin()
            assertEquals(1, fakeClient.restoreAllCalls)

            controller.close()
            assertTrue(fakeClient.closed)
        }
}
