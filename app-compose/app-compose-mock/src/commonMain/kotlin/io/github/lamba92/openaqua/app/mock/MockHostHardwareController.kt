package io.github.lamba92.openaqua.app.mock

import io.github.lamba92.openaqua.engine.host.hardware.HostHardwareController
import io.github.lamba92.openaqua.model.host.HostDevice
import io.github.lamba92.openaqua.model.host.HostDeviceId
import io.github.lamba92.openaqua.model.host.HostDeviceType
import io.github.lamba92.openaqua.model.host.HostFanControlRequest
import io.github.lamba92.openaqua.model.host.HostFanDescriptor
import io.github.lamba92.openaqua.model.host.HostFanId
import io.github.lamba92.openaqua.model.host.HostFanTelemetry
import io.github.lamba92.openaqua.model.host.HostInfo
import io.github.lamba92.openaqua.model.host.HostSensorDescriptor
import io.github.lamba92.openaqua.model.host.HostSensorId
import io.github.lamba92.openaqua.model.host.HostSensorTelemetry
import io.github.lamba92.openaqua.model.host.HostTelemetry
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlin.math.round
import kotlin.random.Random
import kotlin.time.Duration

val MOCK_HOST_BASE_TEMPERATURES: Map<String, Double> =
    mapOf(
        "mock-cpu:package" to 58.0,
        "mock-cpu:core-avg" to 52.0,
        "mock-cpu:ccd1" to 55.0,
        "mock-cpu:ccd2" to 51.0,
        "mock-gpu:edge" to 41.0,
        "mock-gpu:hotspot" to 44.0,
        "mock-gpu:memory" to 42.0,
        "mock-mb:chipset" to 48.0,
        "mock-mb:vrm" to 39.5,
        "mock-mb:ambient" to 31.0,
        "mock-nvme1:composite" to 40.0,
        "mock-nvme1:flash" to 46.0,
    )

val MOCK_HOST_INFO: HostInfo =
    HostInfo(
        devices =
            listOf(
                HostDevice(
                    id = HostDeviceId("mock-cpu"),
                    name = "Mock AMD Ryzen 9 7950X",
                    type = HostDeviceType.CPU,
                    sensors =
                        listOf(
                            HostSensorDescriptor(HostSensorId("mock-cpu:package"), "CPU Package"),
                            HostSensorDescriptor(HostSensorId("mock-cpu:core-avg"), "CPU Core Average"),
                            HostSensorDescriptor(HostSensorId("mock-cpu:ccd1"), "CPU CCD1"),
                            HostSensorDescriptor(HostSensorId("mock-cpu:ccd2"), "CPU CCD2"),
                        ),
                ),
                HostDevice(
                    id = HostDeviceId("mock-gpu"),
                    name = "Mock NVIDIA GeForce RTX 4090",
                    type = HostDeviceType.GPU,
                    sensors =
                        listOf(
                            HostSensorDescriptor(HostSensorId("mock-gpu:edge"), "GPU Edge"),
                            HostSensorDescriptor(HostSensorId("mock-gpu:hotspot"), "GPU Hotspot"),
                            HostSensorDescriptor(HostSensorId("mock-gpu:memory"), "GPU Memory"),
                        ),
                    fans =
                        listOf(
                            HostFanDescriptor.Controllable(HostFanId("mock-gpu:fan1"), "GPU Fan 1"),
                            HostFanDescriptor.Controllable(HostFanId("mock-gpu:fan2"), "GPU Fan 2"),
                        ),
                ),
                HostDevice(
                    id = HostDeviceId("mock-mb"),
                    name = "Mock ASUS ROG CROSSHAIR X670E HERO",
                    type = HostDeviceType.MOTHERBOARD,
                    sensors =
                        listOf(
                            HostSensorDescriptor(HostSensorId("mock-mb:chipset"), "Motherboard Chipset"),
                            HostSensorDescriptor(HostSensorId("mock-mb:vrm"), "Motherboard VRM"),
                            HostSensorDescriptor(HostSensorId("mock-mb:ambient"), "Motherboard Ambient"),
                            HostSensorDescriptor(HostSensorId("mock-mb:t-sensor1"), "External 2-Pin T-Sensor"),
                            HostSensorDescriptor(HostSensorId("mock-mb:w-pump-sensor"), "Water In/Out Sensor"),
                        ),
                    fans =
                        listOf(
                            HostFanDescriptor.Controllable(HostFanId("mock-mb:cpu-fan"), "CPU Fan Header"),
                            HostFanDescriptor.Controllable(HostFanId("mock-mb:cha-fan1"), "Chassis Fan 1"),
                            HostFanDescriptor.Controllable(HostFanId("mock-mb:cha-fan2"), "Chassis Fan 2"),
                            HostFanDescriptor.Controllable(HostFanId("mock-mb:cha-fan3"), "Chassis Fan 3"),
                            HostFanDescriptor.Controllable(HostFanId("mock-mb:aio-pump"), "AIO Pump Header"),
                            HostFanDescriptor.ReadOnly(HostFanId("mock-mb:pwr-fan"), "Power Fan Header"),
                            HostFanDescriptor.ReadOnly(HostFanId("mock-mb:opt-fan"), "CPU Optional Fan Header"),
                        ),
                ),
                HostDevice(
                    id = HostDeviceId("mock-nvme1"),
                    name = "Mock Samsung SSD 990 PRO 2TB",
                    type = HostDeviceType.STORAGE,
                    sensors =
                        listOf(
                            HostSensorDescriptor(HostSensorId("mock-nvme1:composite"), "Composite"),
                            HostSensorDescriptor(HostSensorId("mock-nvme1:flash"), "Flash Memory"),
                        ),
                ),
            ),
    )

val MOCK_DISCONNECTED_FANS: Set<String> = setOf("mock-mb:cha-fan3", "mock-mb:aio-pump", "mock-mb:opt-fan")
val MOCK_DISCONNECTED_SENSORS: Set<String> = setOf("mock-mb:t-sensor1", "mock-mb:w-pump-sensor")

object MockHostHardwareController : HostHardwareController {
    private val fanPwmLevels = MutableStateFlow<Map<HostFanId, Double>>(emptyMap())

    override suspend fun getHostInfo(): HostInfo = MOCK_HOST_INFO

    override fun getTelemetryFlow(pollingInterval: Duration): Flow<HostTelemetry> =
        flow {
            while (currentCoroutineContext().isActive) {
                val pwms = fanPwmLevels.value
                val telemetryList =
                    MOCK_HOST_INFO.devices
                        .flatMap { it.sensors }
                        .map { sensor ->
                            if (sensor.id.value in MOCK_DISCONNECTED_SENSORS) {
                                HostSensorTelemetry.Disconnected(sensor.id)
                            } else {
                                val base = MOCK_HOST_BASE_TEMPERATURES[sensor.id.value] ?: 40.0
                                val jitter = Random.nextDouble(-0.7, 0.7)
                                val temp = round((base + jitter) * 10.0) / 10.0
                                HostSensorTelemetry.Connected(
                                    id = sensor.id,
                                    tempCelsius = temp,
                                )
                            }
                        }

                val fanTelemetryList =
                    MOCK_HOST_INFO.devices
                        .flatMap { it.fans }
                        .map { fan ->
                            if (fan.id.value in MOCK_DISCONNECTED_FANS) {
                                HostFanTelemetry.Disconnected(fan.id)
                            } else {
                                when (fan) {
                                    is HostFanDescriptor.Controllable -> {
                                        val pwm = pwms[fan.id] ?: 50.0
                                        val baseRpm = (pwm / 100.0 * 1800.0).toInt()
                                        val jitter = Random.nextInt(-15, 16)
                                        HostFanTelemetry.Controllable(
                                            id = fan.id,
                                            rpm = (baseRpm + jitter).coerceAtLeast(0),
                                            pwmPercent = pwm,
                                            isFollowingBiosCurve = !pwms.containsKey(fan.id),
                                        )
                                    }

                                    is HostFanDescriptor.ReadOnly -> {
                                        val jitter = Random.nextInt(-15, 16)
                                        HostFanTelemetry.ReadOnly(
                                            id = fan.id,
                                            rpm = (950 + jitter).coerceAtLeast(0),
                                        )
                                    }
                                }
                            }
                        }

                emit(
                    HostTelemetry(
                        sensors = telemetryList,
                        fans = fanTelemetryList,
                    ),
                )
                delay(pollingInterval)
            }
        }

    override suspend fun streamFanControl(requests: Flow<HostFanControlRequest>) {
        try {
            requests.collect { request ->
                fanPwmLevels.update { it + (request.channel to request.pwmPercent) }
            }
        } finally {
            fanPwmLevels.value = emptyMap()
        }
    }

    override suspend fun restoreFanDefault(channel: HostFanId) {
        fanPwmLevels.update { it - channel }
    }

    override suspend fun restoreFanDefaults() {
        fanPwmLevels.value = emptyMap()
    }
}
