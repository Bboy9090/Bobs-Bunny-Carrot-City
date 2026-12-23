package com.bluephoenixstudios.bobsbunnycarrotcity.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CityVitalityAndCombatWindowTest {

    @Test
    fun cityVitality_enforcesRangeGraceDodgeDefeatAndCheckpointRecovery() {
        val vitality = CityVitality()
        assertEquals(CityVitality.MAX_HEALTH, vitality.health)
        assertFalse(vitality.isDefeated)

        // Rejected invalid/out-of-range/dodge hits
        assertEquals(0, vitality.hit(0, 1.0f, 0.5f, false))
        assertEquals(0, vitality.hit(-10, 1.0f, 0.5f, false))
        assertEquals(0, vitality.hit(20, 2.31f, 0.5f, false))
        assertEquals(0, vitality.hit(20, 1.0f, 1.36f, false))
        assertEquals(0, vitality.hit(20, -0.1f, 0.5f, false))
        assertEquals(0, vitality.hit(20, Float.NaN, 0.5f, false))
        assertEquals(0, vitality.hit(20, 1.0f, Float.POSITIVE_INFINITY, false))
        assertEquals(0, vitality.hit(20, 1.0f, 0.5f, true))
        assertEquals(CityVitality.MAX_HEALTH, vitality.health)

        // Valid hit applies damage and triggers 0.65s grace window
        assertEquals(35, vitality.hit(35, 1.2f, 0.6f, false))
        assertEquals(65, vitality.health)
        assertEquals(0, vitality.hit(20, 1.2f, 0.6f, false))

        // Invalid dt values do not advance grace window
        vitality.step(Float.NaN)
        vitality.step(-1f)
        assertEquals(0, vitality.hit(20, 1.2f, 0.6f, false))

        // After grace expires, lethal hit clamps health to 0
        vitality.step(0.65f)
        assertEquals(65, vitality.hit(999, 0.5f, 0.5f, false))
        assertEquals(0, vitality.health)
        assertTrue(vitality.isDefeated)
        assertEquals(0, vitality.hit(10, 0.5f, 0.5f, false))

        // Checkpoint recovery restores full health with 1.0s grace
        vitality.recoverAtCheckpoint()
        assertEquals(CityVitality.MAX_HEALTH, vitality.health)
        assertFalse(vitality.isDefeated)
        assertEquals(0, vitality.hit(20, 0.5f, 0.5f, false))
        vitality.step(1.0f)
        assertEquals(20, vitality.hit(20, 0.5f, 0.5f, false))
        assertEquals(80, vitality.health)
    }

    @Test
    fun combatActionWindow_enforcesLightChainRecoveryAndTimeout() {
        val window = CombatActionWindow()
        assertEquals(1, window.nextLight())
        assertTrue(window.permits(1, 0f, false, true))
        assertFalse(window.permits(2, 0f, false, true))
        assertFalse(window.permits(1, 0f, false, false))
        assertFalse(window.permits(0, 0f, true, true))
        assertFalse(window.permits(1, Float.NaN, false, true))
        assertFalse(window.permits(1, 0.05f, false, true))
        assertTrue(window.permits(0, 0f, true, false))

        window.accepted(1, 0.14f)
        assertEquals(2, window.nextLight())
        assertFalse(window.permits(1, 0f, false, true))
        assertTrue(window.permits(2, 0f, false, true))

        window.step(0.14f)
        window.accepted(2, 0.16f)
        assertEquals(3, window.nextLight())
        window.step(0.16f)
        window.accepted(3, 0.20f)
        // After 3rd light, nextLight wraps to 1
        assertEquals(1, window.nextLight())

        // Timeout resets chain cleanly; invalid dt ignored
        window.step(Float.NaN)
        window.step(-0.5f)
        window.step(2.0f)
        assertEquals(1, window.nextLight())

        // Out-of-range accepted light resets sequence
        window.accepted(1, 0.1f)
        assertEquals(2, window.nextLight())
        window.accepted(99, 0.1f)
        assertEquals(1, window.nextLight())
    }
}
