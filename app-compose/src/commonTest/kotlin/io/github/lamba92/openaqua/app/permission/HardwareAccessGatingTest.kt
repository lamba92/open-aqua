package io.github.lamba92.openaqua.app.permission

import io.github.lamba92.openaqua.app.coroutine.CoroutineScopeProvider
import io.github.lamba92.openaqua.app.coroutine.DefaultCoroutineScopeProvider
import io.github.lamba92.openaqua.app.feature.permission.PermissionEvent
import io.github.lamba92.openaqua.app.feature.permission.PermissionViewModel
import io.github.lamba92.openaqua.app.repository.DeviceDataCacheService
import io.github.lamba92.openaqua.app.repository.DeviceState
import io.github.lamba92.openaqua.app.repository.OpenAquaDeviceEngineApi
import io.github.lamba92.openaqua.app.repository.OpenAquaHostEngineApi
import io.github.lamba92.openaqua.model.device.DescriptorsResponse
import io.github.lamba92.openaqua.model.device.DeviceConfig
import io.github.lamba92.openaqua.model.device.DeviceId
import io.github.lamba92.openaqua.model.device.DeviceTelemetry
import io.github.lamba92.openaqua.model.device.DevicesResponse
import io.github.lamba92.openaqua.model.device.FeedVirtualSensorsRequest
import io.github.lamba92.openaqua.model.device.FlashConfigRequest
import io.github.lamba92.openaqua.model.host.HostFanControlRequest
import io.github.lamba92.openaqua.model.host.HostFanId
import io.github.lamba92.openaqua.model.host.HostInfo
import io.github.lamba92.openaqua.model.host.HostTelemetry
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.kodein.di.DI
import org.kodein.di.bindSingleton
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class HardwareAccessGatingTest {
    private class FakeHardwareAccessService(
        initialState: HardwareAccessState = HardwareAccessState.Initializing,
    ) : HardwareAccessService {
        override val state = MutableStateFlow(initialState)
        var requestCount = 0

        override fun requestAccess() {
            requestCount++
        }
    }

    private class FakeDeviceEngineApi : OpenAquaDeviceEngineApi {
        var listDevicesCalls = 0

        override suspend fun listDevices(): DevicesResponse {
            listDevicesCalls++
            return DevicesResponse(emptyList())
        }

        override suspend fun listDescriptors(): DescriptorsResponse = error("Not used in test")

        override fun getTelemetryStream(deviceId: DeviceId): Flow<DeviceTelemetry> = error("Not used in test")

        override suspend fun getDeviceConfig(deviceId: DeviceId): DeviceConfig = error("Not used in test")

        override suspend fun feedVirtualSensors(
            deviceId: DeviceId,
            source: Flow<FeedVirtualSensorsRequest>,
        ) = Unit

        override suspend fun flashConfig(
            deviceId: DeviceId,
            config: FlashConfigRequest,
        ): DeviceConfig = error("Not used in test")
    }

    private class FakeHostEngineApi : OpenAquaHostEngineApi {
        var getHostInfoCalls = 0

        override suspend fun getHostInfo(): HostInfo {
            getHostInfoCalls++
            return HostInfo(emptyList())
        }

        override fun getTelemetryStream(): Flow<HostTelemetry> =
            flow {
                emit(HostTelemetry())
                delay(50.milliseconds)
            }

        override suspend fun streamFanControl(requests: Flow<HostFanControlRequest>) = Unit

        override suspend fun restoreFanDefault(channel: HostFanId) = Unit

        override suspend fun restoreFanDefaults() = Unit
    }

    @Test
    fun hostAndDevicesRemainBlockedUntilHardwareAccessGranted(): Unit =
        runBlocking {
            val scopeProvider = DefaultCoroutineScopeProvider()
            try {
                val accessService = FakeHardwareAccessService(HardwareAccessState.Initializing)
                var deviceApiCreated = false
                var hostApiCreated = false
                val deviceApi = FakeDeviceEngineApi()
                val hostApi = FakeHostEngineApi()
                val di =
                    DI {
                        bindSingleton<OpenAquaDeviceEngineApi> {
                            deviceApiCreated = true
                            deviceApi
                        }
                        bindSingleton<OpenAquaHostEngineApi> {
                            hostApiCreated = true
                            hostApi
                        }
                        bindSingleton<HardwareAccessService> { accessService }
                        bindSingleton<CoroutineScopeProvider> { scopeProvider }
                    }
                val cache =
                    DeviceDataCacheService(
                        di = di,
                        pollingIntervals = DeviceDataCacheService.PollingIntervals(deviceConfig = 10.milliseconds, telemetry = 10.milliseconds),
                    )

                delay(60.milliseconds)
                assertFalse(deviceApiCreated)
                assertFalse(hostApiCreated)
                assertEquals(0, hostApi.getHostInfoCalls)
                assertEquals(0, deviceApi.listDevicesCalls)
                assertEquals(listOf(DeviceState.Host.Loading), cache.state.value)

                accessService.state.value = HardwareAccessState.Denied.WindowsPawnIoMissing()
                delay(60.milliseconds)
                assertFalse(deviceApiCreated)
                assertFalse(hostApiCreated)
                assertEquals(0, hostApi.getHostInfoCalls)
                assertEquals(0, deviceApi.listDevicesCalls)
                assertEquals(listOf(DeviceState.Host.Loading), cache.state.value)

                accessService.state.value = HardwareAccessState.Requesting.WindowsPawnIo
                delay(60.milliseconds)
                assertFalse(deviceApiCreated)
                assertFalse(hostApiCreated)
                assertEquals(0, hostApi.getHostInfoCalls)
                assertEquals(0, deviceApi.listDevicesCalls)
                assertEquals(listOf(DeviceState.Host.Loading), cache.state.value)

                accessService.state.value = HardwareAccessState.Granted
                val readyStates =
                    withTimeout(3.seconds) {
                        cache.state.first { list -> list.any { it is DeviceState.Host.Ready } }
                    }
                assertTrue(deviceApiCreated)
                assertTrue(hostApiCreated)
                assertTrue(hostApi.getHostInfoCalls >= 1)
                assertTrue(deviceApi.listDevicesCalls >= 1)
                assertIs<DeviceState.Host.Ready>(readyStates.first())
            } finally {
                scopeProvider.cancelAll()
            }
        }

    @Test
    fun permissionViewModelMirrorsRequestingStateFromService(): Unit =
        runBlocking {
            val scopeProvider = DefaultCoroutineScopeProvider()
            try {
                val accessService = FakeHardwareAccessService(HardwareAccessState.Denied.WindowsPawnIoMissing())
                val viewModel =
                    PermissionViewModel(
                        hardwareAccessService = accessService,
                        scopeProvider = scopeProvider,
                    )

                withTimeout(2.seconds) {
                    viewModel.state.first { it.permissionState is HardwareAccessState.Denied.WindowsPawnIoMissing }
                }

                viewModel.onEvent(PermissionEvent.RequestPermissions)
                withTimeout(2.seconds) {
                    while (accessService.requestCount == 0) {
                        delay(10.milliseconds)
                    }
                }

                accessService.state.value = HardwareAccessState.Requesting.WindowsPawnIo
                withTimeout(2.seconds) {
                    viewModel.state.first { it.permissionState is HardwareAccessState.Requesting.WindowsPawnIo }
                }

                accessService.state.value = HardwareAccessState.Granted
                withTimeout(2.seconds) {
                    viewModel.state.first { it.permissionState is HardwareAccessState.Granted }
                }
            } finally {
                scopeProvider.cancelAll()
            }
        }
}
