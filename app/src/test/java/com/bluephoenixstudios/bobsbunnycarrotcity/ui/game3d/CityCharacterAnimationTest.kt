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

    @Test fun courtAnimationUsesSemanticStateNotPossessionOrOrdinal() {
        assertEquals("idle", selectCourtCharacterClip(0f, false, 0f, 0f).name)
        assertEquals("run", selectCourtCharacterClip(0f, false, 0f, -3f).name)
        assertEquals("jump", selectCourtCharacterClip(1f, false, 0f, 0f).name)
        assertEquals("hit_stagger", selectCourtCharacterClip(0f, true, 3f, 0f).name)
        val shuffled = listOf("heavy_strike", "idle", "jump", "run", "hit_stagger")
        assertEquals(3, resolveCityClipIndex(shuffled, selectCourtCharacterClip(0f, false, 1f, 0f).name))
    }
    @Test fun attacksUseGameplayPhaseInsteadOfDiscardingMostOfTheClip() {
        val clock = CityClipPlayback()
        val attack = CityCharacterClip("heavy_strike")
        assertEquals(0f, clock.sample(attack, 10f, 1.25f, actionPhase(.34f, .34f)), .001f)
        assertEquals(.625f, clock.sample(attack, 10.17f, 1.25f, actionPhase(.17f, .34f)), .001f)
        assertEquals(1.25f, clock.sample(attack, 10.34f, 1.25f, actionPhase(0f, .34f)), .001f)
        assertNull(actionPhase(Float.NaN, .34f))
        assertNull(actionPhase(.1f, 0f))
        val idle=CityCharacterClip("idle", true)
        assertEquals(0f,clock.sample(idle,11f,1f,.8f),.001f)
        assertEquals(.2f,clock.sample(idle,11.2f,1f,.8f),.001f)
    }

    @Test fun airborneStateUsesActualVerticalDirectionAndGlide() {
        assertEquals("jump",selectCityCharacterClip(null,false,false,false,0f,0f,4f).name)
        assertEquals("fall",selectCityCharacterClip(null,false,false,false,0f,0f,-4f).name)
        assertEquals("fall_glide",selectCityCharacterClip(null,false,false,false,0f,0f,-4f,true).name)
        assertEquals("attack_2",selectCityCharacterClip(CombatMoveKind.AIR_COMBO,false,false,false,0f,0f,-4f,true).name)
    }

}
