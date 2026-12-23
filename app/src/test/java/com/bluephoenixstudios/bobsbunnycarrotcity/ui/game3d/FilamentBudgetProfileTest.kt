package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilamentBudgetProfileTest {

    @Test
    fun highDetailModelUsesFullPostProcessingWithoutDynamicRes() {
        val profile = resolveModelBudgetProfile("models/characters/bobs_bunny_classic.glb")
        assertEquals(1024, profile.shadowMapSize)
        assertFalse(profile.lowHdrColorBuffer)
        assertTrue(profile.enableFxaa)
        assertTrue(profile.enableBloom)
        assertFalse(profile.enableDynamicResolution)
        assertEquals(0.70f, profile.minScale, 1e-5f)
        assertEquals(0.90f, profile.maxScale, 1e-5f)
    }

    @Test
    fun mediumLodEnablesDynamicResolutionWithFullPostProcessing() {
        val profile = resolveModelBudgetProfile("models/characters/bobs_bunny_adventure_lod1.glb")
        assertEquals(1024, profile.shadowMapSize)
        assertFalse(profile.lowHdrColorBuffer)
        assertTrue(profile.enableFxaa)
        assertTrue(profile.enableBloom)
        assertTrue(profile.enableDynamicResolution)
        assertEquals(0.70f, profile.minScale, 1e-5f)
        assertEquals(0.90f, profile.maxScale, 1e-5f)
    }

    @Test
    fun lowLodDropsShadowsHdrFxaaBloomAndLowersResolutionBounds() {
        val profile = resolveModelBudgetProfile("models/characters/bobs_bunny_classic_lod2.glb")
        assertEquals(512, profile.shadowMapSize)
        assertTrue(profile.lowHdrColorBuffer)
        assertFalse(profile.enableFxaa)
        assertFalse(profile.enableBloom)
        assertTrue(profile.enableDynamicResolution)
        assertEquals(0.55f, profile.minScale, 1e-5f)
        assertEquals(0.72f, profile.maxScale, 1e-5f)
    }
}
