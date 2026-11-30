package io.github.lamba92.openaqua.engine.host.hardware

import io.github.lamba92.openaqua.model.host.HostFanControlRequest
import io.github.lamba92.openaqua.model.host.HostFanId
import io.github.lamba92.openaqua.model.host.HostInfo
import io.github.lamba92.openaqua.model.host.HostTelemetry
import kotlinx.coroutines.flow.Flow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

interface HostHardwareController {
    suspend fun getHostInfo(): HostInfo

    fun getTelemetryFlow(pollingInterval: Duration = 1.seconds): Flow<HostTelemetry>

    suspend fun streamFanControl(requests: Flow<HostFanControlRequest>)

    suspend fun restoreFanDefault(channel: HostFanId)

    suspend fun restoreFanDefaults()
}

internal fun isControllableHostFanDisconnected(
    rpm: Int?,
    pwmPercent: Double,
    isGpu: Boolean,
): Boolean = rpm == null || (rpm <= 0 && (!isGpu || pwmPercent > 0.0))
