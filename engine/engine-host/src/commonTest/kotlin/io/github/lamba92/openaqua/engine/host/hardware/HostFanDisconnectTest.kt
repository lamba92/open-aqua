package io.github.lamba92.openaqua.engine.host.hardware

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HostFanDisconnectTest {
    @Test
    fun hostFanWithZeroOrNullRpmIsDisconnected() {
        assertTrue(isHostFanDisconnected(rpm = 0))
        assertTrue(isHostFanDisconnected(rpm = -1))
        assertTrue(isHostFanDisconnected(rpm = null))
    }

    @Test
    fun hostFanWithPositiveRpmIsConnected() {
        assertFalse(isHostFanDisconnected(rpm = 1))
        assertFalse(isHostFanDisconnected(rpm = 850))
        assertFalse(isHostFanDisconnected(rpm = 1400))
    }
}
