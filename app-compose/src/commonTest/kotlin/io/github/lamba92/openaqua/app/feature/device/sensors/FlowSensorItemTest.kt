package io.github.lamba92.openaqua.app.feature.device.sensors

import io.github.lamba92.openaqua.app.repository.DeviceState
import io.github.lamba92.openaqua.model.FeatureState
import io.github.lamba92.openaqua.model.device.DetectedHardwareDevice
import io.github.lamba92.openaqua.model.device.DeviceAlias
import io.github.lamba92.openaqua.model.device.DeviceConfig
import io.github.lamba92.openaqua.model.device.DeviceDescriptor
import io.github.lamba92.openaqua.model.device.DeviceId
import io.github.lamba92.openaqua.model.device.DeviceRegistry
import io.github.lamba92.openaqua.model.device.DeviceTelemetry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FlowSensorItemTest {
    private fun readyState(
        descriptor: DeviceDescriptor,
        flowRateDlH: FeatureState<Int> = FeatureState.Unsupported,
        flowPulsesPerLiter: FeatureState<Int> = FeatureState.Unsupported,
    ) = DeviceState.Aqua.Ready(
        device =
            DetectedHardwareDevice(
                id = DeviceId.from("flow-test"),
                alias = DeviceAlias.from("flow-test"),
                name = descriptor.name,
                type = descriptor.type,
            ),
        descriptor = descriptor,
        telemetry = DeviceTelemetry(flowRateDlH = flowRateDlH),
        config = DeviceConfig(flowPulsesPerLiter = flowPulsesPerLiter),
    )

    @Test
    fun quadroExposesCalibratableFlowSensorWithLiveRate() {
        val item =
            readyState(
                descriptor = DeviceRegistry.QUADRO,
                flowRateDlH = FeatureState.Active(1234),
                flowPulsesPerLiter = FeatureState.Active(169),
            ).toFlowSensorItem()

        requireNotNull(item)
        assertTrue(item.isCalibratable)
        assertEquals(1234, item.rateDlH)
        assertEquals(123.4, item.rateLitersPerHour)
        assertEquals(169, item.pulsesPerLiter)
    }

    @Test
    fun disconnectedFlowAndUnsetCalibrationMapToNull() {
        val item =
            readyState(
                descriptor = DeviceRegistry.QUADRO,
                flowRateDlH = FeatureState.Disconnected,
                flowPulsesPerLiter = FeatureState.Disconnected,
            ).toFlowSensorItem()

        requireNotNull(item)
        assertNull(item.rateDlH)
        assertNull(item.rateLitersPerHour)
        assertNull(item.pulsesPerLiter)
    }

    @Test
    fun directFlowSensorIsNotCalibratable() {
        val item =
            readyState(
                descriptor = DeviceRegistry.HIGH_FLOW_NEXT,
                flowRateDlH = FeatureState.Active(900),
            ).toFlowSensorItem()

        requireNotNull(item)
        assertFalse(item.isCalibratable)
        assertEquals(900, item.rateDlH)
    }

    @Test
    fun deviceWithoutFlowCapabilityHasNoFlowSensor() {
        assertNull(readyState(DeviceRegistry.FARBWERK_360).toFlowSensorItem())
    }

    @Test
    fun pulsesDraftIsModifiedOnlyWhenDifferentFromStoredValue() {
        val base =
            SensorsUiState.Ready(
                sensors = emptyList(),
                selectedSensorChannel = 0,
                flowSensor = FlowSensorItem(rateDlH = 1000, pulsesPerLiter = 169, isCalibratable = true),
            )

        assertFalse(base.isFlowPulsesModified)
        assertEquals(169, base.effectiveFlowPulses)

        val sameDraft = base.copy(flowPulsesDraft = 169)
        assertFalse(sameDraft.isFlowPulsesModified)

        val changedDraft = base.copy(flowPulsesDraft = 170)
        assertTrue(changedDraft.isFlowPulsesModified)
        assertEquals(170, changedDraft.effectiveFlowPulses)
    }
}
