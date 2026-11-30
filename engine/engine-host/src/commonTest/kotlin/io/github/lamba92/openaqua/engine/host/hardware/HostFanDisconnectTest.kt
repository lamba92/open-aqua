package io.github.lamba92.openaqua.engine.host.hardware

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HostFanDisconnectTest {
    @Test
    fun motherboardFanWithZeroRpmIsDisconnectedEvenAtZeroPwm() {
        assertTrue(isControllableHostFanDisconnected(rpm = 0, pwmPercent = 0.0, isGpu = false))
        assertTrue(isControllableHostFanDisconnected(rpm = 0, pwmPercent = 50.0, isGpu = false))
        assertTrue(isControllableHostFanDisconnected(rpm = -1, pwmPercent = 0.0, isGpu = false))
        assertTrue(isControllableHostFanDisconnected(rpm = null, pwmPercent = 0.0, isGpu = false))
    }

    @Test
    fun motherboardFanWithPositiveRpmIsConnected() {
        assertFalse(isControllableHostFanDisconnected(rpm = 850, pwmPercent = 40.0, isGpu = false))
        assertFalse(isControllableHostFanDisconnected(rpm = 1, pwmPercent = 0.0, isGpu = false))
    }

    @Test
    fun gpuZeroRpmAtZeroPwmStaysConnected() {
        assertFalse(isControllableHostFanDisconnected(rpm = 0, pwmPercent = 0.0, isGpu = true))
    }

    @Test
    fun gpuZeroRpmAtNonZeroPwmOrNullRpmIsDisconnected() {
        assertTrue(isControllableHostFanDisconnected(rpm = 0, pwmPercent = 35.0, isGpu = true))
        assertTrue(isControllableHostFanDisconnected(rpm = null, pwmPercent = 0.0, isGpu = true))
    }

    @Test
    fun gpuSpinningFanIsConnected() {
        assertFalse(isControllableHostFanDisconnected(rpm = 1400, pwmPercent = 55.0, isGpu = true))
    }
}
