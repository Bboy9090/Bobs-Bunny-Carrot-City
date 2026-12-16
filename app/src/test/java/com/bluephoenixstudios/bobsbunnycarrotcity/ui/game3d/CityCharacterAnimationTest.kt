package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import com.bluephoenixstudios.bobsbunnycarrotcity.game.CombatMoveKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CityCharacterAnimationTest {
    @Test
    fun gameplayStatesChooseNamedClips() {
        assertEquals("idle", selectCityCharacterClip(null, true, false, false, 0f, 0f).name)
        assertEquals("run", selectCityCharacterClip(null, true, false, false, -2f, 0f).name)
        assertEquals("jump", selectCityCharacterClip(null, false, false, false, 2f, 0f).name)
        assertEquals("dodge", selectCityCharacterClip(null, true, false, true, 2f, 0f).name)
        assertEquals("ability_cast", selectCityCharacterClip(null, true, true, false, 2f, 0f).name)
        assertEquals("attack_1", selectCityCharacterClip(CombatMoveKind.LIGHT_1, true, false, false, 2f, 0f).name)
        assertEquals("attack_2", selectCityCharacterClip(CombatMoveKind.AIR_COMBO, false, false, false, 2f, 0f).name)
        assertEquals("attack_3", selectCityCharacterClip(CombatMoveKind.LIGHT_3, true, false, false, 0f, 0f).name)
    }

    @Test
    fun reorderingDoesNotSelectTheWrongAnimation() {
        val names = listOf("heavy_strike", "run", "attack_1", "idle")
        assertEquals(3, resolveCityClipIndex(names, "idle"))
        assertEquals(3, resolveCityClipIndex(names, "unavailable"))
        assertEquals(0, resolveCityClipIndex(names.reversed(), "idle"))
        assertNull(resolveCityClipIndex(listOf("run"), "unavailable"))
    }

    @Test
    fun attackStartsAtZeroClampsAndReturnsToLocomotion() {
        val clock = CityClipPlayback()
        val run = CityCharacterClip("run", loop = true)
        val attack = CityCharacterClip("attack_1")
        assertEquals(0f, clock.sample(run, 10f, 1f), 0.001f)
        assertEquals(0.25f, clock.sample(run, 11.25f, 1f), 0.001f)
        assertEquals(0f, clock.sample(attack, 11.5f, 0.5f), 0.001f)
        assertEquals(0.5f, clock.sample(attack, 12.25f, 0.5f), 0.001f)
        assertEquals(0f, clock.sample(run, 13f, 1f), 0.001f)
    }
}
