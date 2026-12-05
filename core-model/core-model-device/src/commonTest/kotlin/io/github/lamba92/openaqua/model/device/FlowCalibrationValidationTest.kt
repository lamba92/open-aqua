package io.github.lamba92.openaqua.model.device

import kotlin.test.Test
import kotlin.test.assertFailsWith

class FlowCalibrationValidationTest {
    @Test
    fun quadroAcceptsPulsesWithinRegisterRange() {
        DeviceRegistry.QUADRO.validateRequestMatchesDevice(FlashConfigRequest(flowPulsesPerLiter = 1))
        DeviceRegistry.QUADRO.validateRequestMatchesDevice(FlashConfigRequest(flowPulsesPerLiter = 169))
        DeviceRegistry.QUADRO.validateRequestMatchesDevice(FlashConfigRequest(flowPulsesPerLiter = 65535))
    }

    @Test
    fun quadroRejectsPulsesOutsideRegisterRange() {
        assertFailsWith<IllegalArgumentException> {
            DeviceRegistry.QUADRO.validateRequestMatchesDevice(FlashConfigRequest(flowPulsesPerLiter = 0))
        }
        assertFailsWith<IllegalArgumentException> {
            DeviceRegistry.QUADRO.validateRequestMatchesDevice(FlashConfigRequest(flowPulsesPerLiter = 65536))
        }
    }

    @Test
    fun directFlowDeviceRejectsCalibration() {
        assertFailsWith<IllegalArgumentException> {
            DeviceRegistry.HIGH_FLOW_NEXT.validateRequestMatchesDevice(FlashConfigRequest(flowPulsesPerLiter = 169))
        }
    }
}
