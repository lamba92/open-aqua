package io.github.lamba92.openaqua.app.repository

import io.github.lamba92.openaqua.app.coroutine.CoroutineScopeProvider
import io.github.lamba92.openaqua.app.coroutine.getScope
import io.github.lamba92.openaqua.app.model.HostFanConfig
import io.github.lamba92.openaqua.app.model.HostFanStoredData
import io.github.lamba92.openaqua.app.permission.HardwareAccessService
import io.github.lamba92.openaqua.app.permission.HardwareAccessState
import io.github.lamba92.openaqua.model.device.CurveMath
import io.github.lamba92.openaqua.model.host.HostFanControlRequest
import io.github.lamba92.openaqua.model.host.HostFanDescriptor
import io.github.lamba92.openaqua.model.host.HostFanId
import io.github.lamba92.openaqua.model.host.HostFanTelemetry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.round
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Applies configured host fan control policies (`Fixed` and `AutoCurve`) to [OpenAquaHostEngineApi]
 * while hardware access is granted, evaluates dynamic curves against live host and Aqua sensor
 * telemetry, and restores BIOS defaults when fans return to `FollowBios` or on app shutdown.
 */
class HostFanControlService(
    private val openAquaHostEngineApi: Lazy<OpenAquaHostEngineApi>,
    private val deviceDataCacheService: DeviceDataCacheService,
    private val appDataRepository: AppDataRepository,
    private val hardwareAccessService: HardwareAccessService,
    coroutineScopeProvider: CoroutineScopeProvider,
    private val streamRetryDelay: Duration = 2.seconds,
) {

    private val coroutineScope = coroutineScopeProvider.getScope(Dispatchers.Default)
    private val logger = coroutineScope.logger

    private val controlMutex = Mutex()
    private val retryTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private var mainJob: Job? = null
    private var requestChannel: Channel<HostFanControlRequest>? = null
    private var streamJob: Job? = null
    private val activeControlledChannels = mutableSetOf<HostFanId>()
    private val lastAppliedPwm = mutableMapOf<HostFanId, Double>()
    private val biosRevertStreak = mutableMapOf<HostFanId, Int>()

    init {
        mainJob =
            coroutineScope.launch {
                val hostFansFlow =
                    appDataRepository.state
                        .filterIsInstance<AppDataRepository.State.Ready>()
                        .map { it.data.hostFans }
                        .distinctUntilChanged()

                hardwareAccessService.state
                    .map { it is HardwareAccessState.Granted }
                    .distinctUntilChanged()
                    .collectLatest { granted ->
                        if (!granted) {
                            stopActiveStream(restoreDefaults = false)
                            return@collectLatest
                        }

                        try {
                            combine(
                                hostFansFlow,
                                deviceDataCacheService.state,
                                retryTrigger.onStart { emit(Unit) },
                            ) { hostFans, deviceStates, _ ->
                                hostFans to deviceStates
                            }.collect { (hostFans, deviceStates) ->
                                syncControl(
                                    controlScope = this,
                                    hostFans = hostFans,
                                    deviceStates = deviceStates,
                                )
                            }
                        } finally {
                            withContext(NonCancellable) {
                                val shouldRestore = hardwareAccessService.state.value is HardwareAccessState.Granted
                                stopActiveStream(restoreDefaults = shouldRestore)
                            }
                        }
                    }
            }
    }

    suspend fun shutdown() {
        val job =
            controlMutex.withLock {
                val current = mainJob
                mainJob = null
                current
            }
        job?.cancelAndJoin()
    }

    private suspend fun syncControl(
        controlScope: CoroutineScope,
        hostFans: Map<HostFanId, HostFanStoredData>,
        deviceStates: List<DeviceState>,
    ) {
        val hostReady =
            deviceStates
                .filterIsInstance<DeviceState.Host.Ready>()
                .firstOrNull()
                ?: return

        val controllableFanIds =
            hostReady.info.devices
                .flatMap { it.fans }
                .filterIsInstance<HostFanDescriptor.Controllable>()
                .map { it.id }
                .toSet()

        val desiredPwms = computeDesiredPwms(hostFans, controllableFanIds, deviceStates)

        if (desiredPwms.isEmpty()) {
            val wasActive = stopActiveStream(restoreDefaults = false)
            if (wasActive) {
                try {
                    openAquaHostEngineApi.value.restoreFanDefaults()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    logger.e(e) { "Failed to restore host fan defaults: ${e.message}" }
                }
            }
            return
        }

        val liveFanTelemetry = hostReady.telemetry.fans.associateBy { it.id }

        val channelsToRestore: List<HostFanId>
        val requestsToSend: List<HostFanControlRequest>

        controlMutex.withLock {
            channelsToRestore = (activeControlledChannels - desiredPwms.keys).toList()
            for (fanId in channelsToRestore) {
                activeControlledChannels.remove(fanId)
                lastAppliedPwm.remove(fanId)
                biosRevertStreak.remove(fanId)
            }

            if (streamJob?.isActive != true || requestChannel == null) {
                startStreamLocked(controlScope)
            }

            val pendingRequests = mutableListOf<HostFanControlRequest>()
            for ((fanId, targetPwm) in desiredPwms) {
                val previousPwm = lastAppliedPwm[fanId]
                val telemetry = liveFanTelemetry[fanId]
                val revertedToBios =
                    telemetry is HostFanTelemetry.Controllable && telemetry.isFollowingBiosCurve

                val needsBiosResync =
                    if (previousPwm != null && revertedToBios) {
                        val streak = (biosRevertStreak[fanId] ?: 0) + 1
                        biosRevertStreak[fanId] = streak
                        streak >= BIOS_REVERT_RESYNC_THRESHOLD
                    } else {
                        biosRevertStreak[fanId] = 0
                        false
                    }

                val pwmChanged = previousPwm == null || abs(previousPwm - targetPwm) >= PWM_CHANGE_EPSILON
                if (pwmChanged || needsBiosResync) {
                    pendingRequests.add(HostFanControlRequest(channel = fanId, pwmPercent = targetPwm))
                    activeControlledChannels.add(fanId)
                    lastAppliedPwm[fanId] = targetPwm
                    biosRevertStreak[fanId] = 0
                }
            }

            requestsToSend = pendingRequests
        }

        for (fanId in channelsToRestore) {
            try {
                openAquaHostEngineApi.value.restoreFanDefault(fanId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logger.e(e) { "Failed to restore BIOS default for host fan '$fanId': ${e.message}" }
            }
        }

        val channel = controlMutex.withLock { requestChannel }
        if (channel != null) {
            for (request in requestsToSend) {
                channel.trySend(request)
            }
        }
    }

    private fun computeDesiredPwms(
        hostFans: Map<HostFanId, HostFanStoredData>,
        controllableFanIds: Set<HostFanId>,
        deviceStates: List<DeviceState>,
    ): Map<HostFanId, Double> =
        buildMap {
            for ((fanId, stored) in hostFans) {
                if (fanId !in controllableFanIds) continue
                val rawPwm =
                    when (val config = stored.config) {
                        HostFanConfig.FollowBios -> {
                            null
                        }

                        is HostFanConfig.Fixed -> {
                            config.pwmPercent
                        }

                        is HostFanConfig.AutoCurve -> {
                            val temp = resolveFeedSourceValue(config.sensorSource, deviceStates)
                            if (temp != null) {
                                CurveMath.evaluateAutoCurve(
                                    tMin = config.tMin,
                                    tMax = config.tMax,
                                    pMin = config.pMin,
                                    pMax = config.pMax,
                                    shape = config.shape,
                                    temp = temp,
                                )
                            } else {
                                null
                            }
                        }
                    } ?: continue

                put(fanId, roundPwm(rawPwm))
            }
        }

    private fun startStreamLocked(controlScope: CoroutineScope) {
        requestChannel?.close()
        streamJob?.cancel()

        val channel = Channel<HostFanControlRequest>(Channel.UNLIMITED)
        requestChannel = channel
        lastAppliedPwm.clear()
        biosRevertStreak.clear()

        streamJob =
            controlScope.launch {
                try {
                    openAquaHostEngineApi.value.streamFanControl(channel.consumeAsFlow())
                    controlMutex.withLock {
                        if (requestChannel === channel) {
                            requestChannel = null
                            streamJob = null
                            activeControlledChannels.clear()
                            lastAppliedPwm.clear()
                            biosRevertStreak.clear()
                        }
                    }
                    channel.close()
                } catch (e: CancellationException) {
                    channel.close()
                    throw e
                } catch (e: Throwable) {
                    logger.e(e) { "Host fan control stream error: ${e.message}" }
                    controlMutex.withLock {
                        if (requestChannel === channel) {
                            requestChannel = null
                            streamJob = null
                            activeControlledChannels.clear()
                            lastAppliedPwm.clear()
                            biosRevertStreak.clear()
                        }
                    }
                    channel.close()
                    delay(streamRetryDelay)
                    retryTrigger.tryEmit(Unit)
                }
            }
    }

    private suspend fun stopActiveStream(restoreDefaults: Boolean): Boolean {
        val (jobToStop, channelToClose, wasActive) =
            controlMutex.withLock {
                val active = activeControlledChannels.isNotEmpty() || streamJob != null
                val job = streamJob
                val channel = requestChannel
                streamJob = null
                requestChannel = null
                activeControlledChannels.clear()
                lastAppliedPwm.clear()
                biosRevertStreak.clear()
                Triple(job, channel, active)
            }
        channelToClose?.close()
        jobToStop?.cancelAndJoin()
        if (restoreDefaults && wasActive) {
            try {
                openAquaHostEngineApi.value.restoreFanDefaults()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logger.e(e) { "Failed to restore host fan defaults: ${e.message}" }
            }
        }
        return wasActive
    }

    private fun roundPwm(pwm: Double): Double = round(pwm.coerceIn(0.0, 100.0) * 10.0) / 10.0

    private companion object {
        const val PWM_CHANGE_EPSILON = 0.05
        const val BIOS_REVERT_RESYNC_THRESHOLD = 2
    }
}
