package io.github.lamba92.openaqua.app.feature.device.fans

import io.github.lamba92.openaqua.app.feature.device.common.toPwmFanItems
import io.github.lamba92.openaqua.model.device.CoolingChannelTelemetry
import io.github.lamba92.openaqua.model.device.DeviceRegistry
import io.github.lamba92.openaqua.model.device.FanLimits
import io.github.lamba92.openaqua.model.device.FixedFanConfig
import io.github.lamba92.openaqua.model.device.FlashConfigRequest
import io.github.lamba92.openaqua.model.device.TargetTempFanConfig
import io.github.lamba92.openaqua.model.device.validateRequestMatchesDevice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class FanConfigurationPolicyTest {
    @Test
    fun aquaeroRetainsOtherModeDraftsButOnlySavesFixedPwm() {
        val config = FixedFanConfig(channel = 0, powerPercent = 100.0, limits = FanLimits(30.0, 61.0))
        val telemetry = listOf(CoolingChannelTelemetry.Disconnected(channel = 0))
        val aero = DeviceRegistry.AQUAERO
        val aquaeroState =
            FansUiState.Ready(
                fans = telemetry.toPwmFanItems(aero, listOf(config)),
                selectedFanChannel = 0,
                sensors = emptyList(),
                fanDrafts = mapOf(0 to FanDraft.Fixed(channel = 0, powerPercent = 100.0)),
            )

        assertTrue(aquaeroState.fans.single().isConfigurable)
        assertTrue(aquaeroState.isFanModified(aquaeroState.fans.single()))
        val fixed = FixedFanConfig(channel = 0, powerPercent = 100.0, limits = FanLimits.Standard)
        assertEquals(fixed, aquaeroState.pendingFans.single().second)
        aero.validateRequestMatchesDevice(FlashConfigRequest(fans = mapOf(0 to fixed)))

        assertEquals(
            CurveMode.FIXED,
            aquaeroState.fans
                .single()
                .toInitialDraft(defaultSensorIndex = 0)
                .mode,
        )
        val unsupportedDrafts = listOf(FanDraft.AutoCurve(0), FanDraft.TargetTemp(0), FanDraft.Copy(0, sourceChannel = 1))
        for (draft in unsupportedDrafts) {
            val state = aquaeroState.copy(fanDrafts = mapOf(0 to draft))
            assertTrue(state.isFanModified(state.fans.single()))
            assertTrue(state.pendingFans.isEmpty())
        }
        val targetTemp = TargetTempFanConfig(channel = 0, sensorIndex = 0, targetTempCelsius = 40.0)
        assertFailsWith<IllegalArgumentException> {
            aero.validateRequestMatchesDevice(FlashConfigRequest(fans = mapOf(0 to targetTemp)))
        }

        val octoState = aquaeroState.copy(fans = telemetry.toPwmFanItems(DeviceRegistry.OCTO, listOf(config.copy(powerPercent = 50.0))))
        assertTrue(octoState.fans.single().isConfigurable)
        assertEquals(FixedFanConfig(channel = 0, powerPercent = 100.0), octoState.pendingFans.single().second)
    }
}
