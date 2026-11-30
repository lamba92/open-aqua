package io.github.lamba92.openaqua.app.repository

import io.github.lamba92.openaqua.app.coroutine.CoroutineScopeProvider
import io.github.lamba92.openaqua.app.coroutine.DefaultCoroutineScopeProvider
import io.github.lamba92.openaqua.app.model.BaseAppDataDir
import io.github.lamba92.openaqua.app.model.HostFanConfig
import io.github.lamba92.openaqua.app.model.VirtualSensorFeedSource
import io.github.lamba92.openaqua.app.permission.HardwareAccessService
import io.github.lamba92.openaqua.app.permission.HardwareAccessState
import io.github.lamba92.openaqua.kotlinx.io.deleteIfExists
import io.github.lamba92.openaqua.kotlinx.io.resolve
import io.github.lamba92.openaqua.model.device.CurveMath
import io.github.lamba92.openaqua.model.device.DescriptorsResponse
import io.github.lamba92.openaqua.model.device.DetectedHardwareDevice
import io.github.lamba92.openaqua.model.device.DeviceAlias
import io.github.lamba92.openaqua.model.device.DeviceConfig
import io.github.lamba92.openaqua.model.device.DeviceId
import io.github.lamba92.openaqua.model.device.DeviceTelemetry
import io.github.lamba92.openaqua.model.device.DeviceType
import io.github.lamba92.openaqua.model.device.DevicesResponse
import io.github.lamba92.openaqua.model.device.FeedVirtualSensorsRequest
import io.github.lamba92.openaqua.model.device.FlashConfigRequest
import io.github.lamba92.openaqua.model.device.SensorTelemetry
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.io.files.SystemTemporaryDirectory
import org.kodein.di.DI
import org.kodein.di.bindSingleton
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class HostFanControlServiceTest {
    private val fan1Id = HostFanId("/lpc/nct6798d/fan/0")
    private val fan2Id = HostFanId("/lpc/nct6798d/fan/1")
    private val readOnlyFanId = HostFanId("/lpc/nct6798d/fan/2")
    private val hostSensorId = HostSensorId("/amdcpu/0/temperature/0")
    private val aquaDeviceId = DeviceId.from("octo-test")

    private val defaultHostInfo =
        HostInfo(
            devices =
                listOf(
                    HostDevice(
                        id = HostDeviceId("/amdcpu/0"),
                        name = "Test CPU",
                        type = HostDeviceType.CPU,
                        sensors = listOf(HostSensorDescriptor(hostSensorId, "CPU Package")),
                    ),
                    HostDevice(
                        id = HostDeviceId("/lpc/nct6798d"),
                        name = "Test Super I/O",
                        type = HostDeviceType.MOTHERBOARD,
                        fans =
                            listOf(
                                HostFanDescriptor.Controllable(fan1Id, "Fan 1"),
                                HostFanDescriptor.Controllable(fan2Id, "Fan 2"),
                                HostFanDescriptor.ReadOnly(readOnlyFanId, "Pump Tach"),
                            ),
                    ),
                ),
        )

    private class FakeHardwareAccessService(
        initialState: HardwareAccessState = HardwareAccessState.Granted,
    ) : HardwareAccessService {
        override val state = MutableStateFlow(initialState)

        override fun requestAccess() = Unit
    }

    private class FakeDeviceEngineApi(
        private val deviceId: DeviceId,
    ) : OpenAquaDeviceEngineApi {
        val detectedDevices = MutableStateFlow<List<DetectedHardwareDevice>>(emptyList())
        val telemetry = MutableStateFlow(DeviceTelemetry(sensors = emptyList(), fans = emptyList()))

        override suspend fun listDevices(): DevicesResponse = DevicesResponse(detectedDevices.value)

        override suspend fun listDescriptors(): DescriptorsResponse = error("Not used")

        override fun getTelemetryStream(deviceId: DeviceId): Flow<DeviceTelemetry> = telemetry

        override suspend fun getDeviceConfig(deviceId: DeviceId): DeviceConfig = DeviceConfig()

        override suspend fun feedVirtualSensors(
            deviceId: DeviceId,
            source: Flow<FeedVirtualSensorsRequest>,
        ) = Unit

        override suspend fun flashConfig(
            deviceId: DeviceId,
            config: FlashConfigRequest,
        ): DeviceConfig = DeviceConfig()
    }

    private class FakeHostEngineApi(
        private val hostInfo: HostInfo,
        initialTelemetry: HostTelemetry,
    ) : OpenAquaHostEngineApi {
        val telemetryFlow = MutableStateFlow(initialTelemetry)
        val receivedRequests = MutableStateFlow<List<HostFanControlRequest>>(emptyList())
        val restoredSingles = MutableStateFlow<List<HostFanId>>(emptyList())
        val restoreAllCount = MutableStateFlow(0)
        val streamStartCount = MutableStateFlow(0)

        override suspend fun getHostInfo(): HostInfo = hostInfo

        override fun getTelemetryStream(): Flow<HostTelemetry> = telemetryFlow

        override suspend fun streamFanControl(requests: Flow<HostFanControlRequest>) {
            streamStartCount.update { it + 1 }
            try {
                requests.collect { req ->
                    receivedRequests.update { it + req }
                }
            } finally {
                restoreAllCount.update { it + 1 }
            }
        }

        override suspend fun restoreFanDefault(channel: HostFanId) {
            restoredSingles.update { it + channel }
        }

        override suspend fun restoreFanDefaults() {
            restoreAllCount.update { it + 1 }
        }
    }

    private fun newTempDir(): BaseAppDataDir {
        val dirName = "open-aqua-hostfan-test-${Random.nextInt(100_000, 999_999)}"
        return BaseAppDataDir(SystemTemporaryDirectory.resolve(dirName))
    }

    private fun cleanupTempDir(dir: BaseAppDataDir) {
        dir.configFile.path.deleteIfExists()
        dir.path.deleteIfExists()
    }

    private fun makeTelemetry(
        hostTemp: Double? = 40.0,
        fan1BiosMode: Boolean = true,
    ): HostTelemetry =
        HostTelemetry(
            sensors =
                listOf(
                    if (hostTemp != null) {
                        HostSensorTelemetry.Connected(hostSensorId, hostTemp)
                    } else {
                        HostSensorTelemetry.Disconnected(hostSensorId)
                    },
                ),
            fans =
                listOf(
                    HostFanTelemetry.Controllable(
                        id = fan1Id,
                        rpm = 1000,
                        pwmPercent = 50.0,
                        isFollowingBiosCurve = fan1BiosMode,
                    ),
                    HostFanTelemetry.Controllable(
                        id = fan2Id,
                        rpm = 1100,
                        pwmPercent = 50.0,
                        isFollowingBiosCurve = true,
                    ),
                ),
        )

    private inner class Harness(
        val scopeProvider: DefaultCoroutineScopeProvider,
        val baseDir: BaseAppDataDir,
        val accessService: FakeHardwareAccessService,
        val deviceApi: FakeDeviceEngineApi,
        val hostApi: FakeHostEngineApi,
        val appDataRepository: AppDataRepository,
        val cacheService: DeviceDataCacheService,
        val service: HostFanControlService,
    ) {
        suspend fun close() {
            service.shutdown()
            scopeProvider.cancelAll()
            cleanupTempDir(baseDir)
        }
    }

    private fun createHarness(
        initialAccess: HardwareAccessState = HardwareAccessState.Granted,
        hostApiRef: MutableStateFlow<Boolean>? = null,
    ): Harness {
        val scopeProvider = DefaultCoroutineScopeProvider()
        val baseDir = newTempDir()
        val accessService = FakeHardwareAccessService(initialAccess)
        val deviceApi = FakeDeviceEngineApi(aquaDeviceId)
        val hostApi = FakeHostEngineApi(defaultHostInfo, makeTelemetry())
        val appDataRepository = AppDataRepository(scopeProvider, baseDir)
        val di =
            DI {
                bindSingleton<OpenAquaDeviceEngineApi> { deviceApi }
                bindSingleton<OpenAquaHostEngineApi> {
                    hostApiRef?.value = true
                    hostApi
                }
                bindSingleton<HardwareAccessService> { accessService }
                bindSingleton<CoroutineScopeProvider> { scopeProvider }
            }
        val cacheService =
            DeviceDataCacheService(
                di = di,
                pollingIntervals = DeviceDataCacheService.PollingIntervals(deviceConfig = 10.milliseconds, telemetry = 10.milliseconds),
            )
        val service =
            HostFanControlService(
                openAquaHostEngineApi =
                    lazy {
                        hostApiRef?.value = true
                        hostApi
                    },
                deviceDataCacheService = cacheService,
                appDataRepository = appDataRepository,
                hardwareAccessService = accessService,
                coroutineScopeProvider = scopeProvider,
                streamRetryDelay = 20.milliseconds,
            )
        return Harness(
            scopeProvider = scopeProvider,
            baseDir = baseDir,
            accessService = accessService,
            deviceApi = deviceApi,
            hostApi = hostApi,
            appDataRepository = appDataRepository,
            cacheService = cacheService,
            service = service,
        )
    }

    @Test
    fun doesNotTouchHostEngineUntilAccessGrantedAndControlledFanConfigured(): Unit =
        runBlocking {
            val apiCreated = MutableStateFlow(false)
            val harness = createHarness(initialAccess = HardwareAccessState.Denied.WindowsPawnIoMissing(), hostApiRef = apiCreated)
            try {
                withTimeout(2.seconds) {
                    harness.appDataRepository.state.first { it is AppDataRepository.State.Ready }
                }
                harness.appDataRepository.setHostFanConfig(fan1Id, HostFanConfig.Fixed(70.0))
                delay(60.milliseconds)

                assertFalse(apiCreated.value)
                assertEquals(0, harness.hostApi.streamStartCount.value)
                val requestsBeforeGrant = harness.hostApi.receivedRequests.value
                assertTrue(requestsBeforeGrant.isEmpty())

                harness.accessService.state.value = HardwareAccessState.Granted
                withTimeout(3.seconds) {
                    harness.hostApi.receivedRequests.first { reqs ->
                        reqs.any { it.channel == fan1Id && it.pwmPercent == 70.0 }
                    }
                }
                assertTrue(apiCreated.value)
            } finally {
                harness.close()
            }
        }

    @Test
    fun fixedAutoCurveSingleRestoreSensorDisconnectFallbackAndShutdown(): Unit =
        runBlocking {
            val harness = createHarness()
            try {
                withTimeout(3.seconds) {
                    harness.cacheService.state.first { list -> list.any { it is DeviceState.Host.Ready } }
                    harness.appDataRepository.state.first { it is AppDataRepository.State.Ready }
                }

                // Nothing configured yet -> stream should not even start
                delay(50.milliseconds)
                assertEquals(0, harness.hostApi.streamStartCount.value)

                // Set fan1 = Fixed(65%), fan2 = AutoCurve(Host sensor, 30..60C -> 20..80% PWM linear)
                harness.appDataRepository.setHostFanConfigs(
                    mapOf(
                        fan1Id to HostFanConfig.Fixed(65.0),
                        fan2Id to
                            HostFanConfig.AutoCurve(
                                sensorSource = VirtualSensorFeedSource.Host(hostSensorId),
                                tMin = 30.0,
                                tMax = 60.0,
                                pMin = 20.0,
                                pMax = 80.0,
                                shape = 0.0,
                            ),
                        readOnlyFanId to HostFanConfig.Fixed(99.0),
                    ),
                )

                val expectedAt40 = CurveMath.evaluateAutoCurve(30.0, 60.0, 20.0, 80.0, 0.0, 40.0)
                withTimeout(3.seconds) {
                    harness.hostApi.receivedRequests.first { reqs ->
                        reqs.any { it.channel == fan1Id && it.pwmPercent == 65.0 } &&
                            reqs.any { it.channel == fan2Id && it.pwmPercent == kotlin.math.round(expectedAt40 * 10.0) / 10.0 }
                    }
                }
                // Read-only fan must be ignored
                val sentRequests = harness.hostApi.receivedRequests.value
                assertFalse(sentRequests.any { it.channel == readOnlyFanId })

                // Raise temperature to 55C -> fan2 updates smoothly
                harness.hostApi.telemetryFlow.value = makeTelemetry(hostTemp = 55.0, fan1BiosMode = false)
                val expectedAt55 = CurveMath.evaluateAutoCurve(30.0, 60.0, 20.0, 80.0, 0.0, 55.0)
                withTimeout(3.seconds) {
                    harness.hostApi.receivedRequests.first { reqs ->
                        reqs.any { it.channel == fan2Id && it.pwmPercent == kotlin.math.round(expectedAt55 * 10.0) / 10.0 }
                    }
                }

                // Sensor disconnects -> fan2 reverts to BIOS default while fan1 stays Fixed
                val singlesBeforeDisconnect = harness.hostApi.restoredSingles.value.size
                harness.hostApi.telemetryFlow.value = makeTelemetry(hostTemp = null, fan1BiosMode = false)
                withTimeout(3.seconds) {
                    harness.hostApi.restoredSingles.first { list ->
                        list.size > singlesBeforeDisconnect && list.last() == fan2Id
                    }
                }

                // Switch fan2 back to FollowBios explicitly and restore Aqua sensor source on fan2
                harness.deviceApi.detectedDevices.value =
                    listOf(
                        DetectedHardwareDevice(
                            id = aquaDeviceId,
                            alias = DeviceAlias.from("octo-test"),
                            name = "Aquacomputer OCTO",
                            type = DeviceType.OCTO,
                        ),
                    )
                harness.deviceApi.telemetry.value =
                    DeviceTelemetry(
                        sensors = listOf(SensorTelemetry.Connected(channel = 0, tempCelsius = 45.0)),
                        fans = emptyList(),
                    )
                withTimeout(3.seconds) {
                    harness.cacheService.state.first { list -> list.any { it is DeviceState.Aqua.Ready } }
                }

                harness.appDataRepository.setHostFanConfig(
                    fan2Id,
                    HostFanConfig.AutoCurve(
                        sensorSource = VirtualSensorFeedSource.Device(aquaDeviceId, channel = 0),
                        tMin = 30.0,
                        tMax = 60.0,
                        pMin = 20.0,
                        pMax = 80.0,
                        shape = 0.0,
                    ),
                )
                val expectedAt45 = CurveMath.evaluateAutoCurve(30.0, 60.0, 20.0, 80.0, 0.0, 45.0)
                withTimeout(3.seconds) {
                    harness.hostApi.receivedRequests.first { reqs ->
                        reqs.any { it.channel == fan2Id && it.pwmPercent == kotlin.math.round(expectedAt45 * 10.0) / 10.0 }
                    }
                }

                // Switch fan2 back to FollowBios while fan1 stays controlled
                val singlesBeforeRevert = harness.hostApi.restoredSingles.value.size
                harness.appDataRepository.setHostFanConfig(fan2Id, HostFanConfig.FollowBios)
                withTimeout(3.seconds) {
                    harness.hostApi.restoredSingles.first { list ->
                        list.size > singlesBeforeRevert && list.last() == fan2Id
                    }
                }

                // Simulate fan1 reverting to BIOS curve across >= 2 telemetry polls -> triggers re-sync
                val requestsBeforeBiosRevert = harness.hostApi.receivedRequests.value.size
                harness.hostApi.telemetryFlow.value = makeTelemetry(hostTemp = 40.0, fan1BiosMode = true)
                delay(30.milliseconds)
                harness.hostApi.telemetryFlow.value = makeTelemetry(hostTemp = 41.0, fan1BiosMode = true)
                withTimeout(3.seconds) {
                    harness.hostApi.receivedRequests.first { reqs ->
                        reqs.drop(requestsBeforeBiosRevert).any { it.channel == fan1Id && it.pwmPercent == 65.0 }
                    }
                }

                // Shutdown restores defaults cleanly
                val restoreAllBeforeShutdown = harness.hostApi.restoreAllCount.value
                harness.service.shutdown()
                assertTrue(harness.hostApi.restoreAllCount.value > restoreAllBeforeShutdown)
            } finally {
                harness.close()
            }
        }
}
