package com.bluephoenixstudios.bobsbunnycarrotcity.data

import com.bluephoenixstudios.bobsbunnycarrotcity.model.DailyWeatherMutator
import com.bluephoenixstudios.bobsbunnycarrotcity.model.GameCatalog
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlayableHero
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerProfileStateTest {

    @Test
    fun defaultsMatchStarterLoadoutAndCatalogSize() {
        val state = PlayerProfileState()
        assertEquals(250, state.totalCarrots)
        assertEquals(5, state.goldenShards)
        assertEquals(20, state.highestUnlockedStage)
        assertEquals(20, state.stageStars.size)
        assertEquals(0, state.totalStarsEarned)
        assertEquals(0, state.bossStagesClearedCount)
        assertEquals(PlayableHero.BOBS_BUNNY, state.selectedHero)
        assertEquals(DailyWeatherMutator.CLEAR_SKIES, state.activeMutator)
    }

    @Test
    fun selectedHeroAndMutatorResolveValidIdsAndFallbackOnUnknown() {
        val valid = PlayerProfileState(
            selectedHeroId = PlayableHero.ROXY_SPARKS.id,
            activeMutatorId = DailyWeatherMutator.entries.last().id
        )
        assertEquals(PlayableHero.ROXY_SPARKS, valid.selectedHero)
        assertEquals(DailyWeatherMutator.entries.last(), valid.activeMutator)

        val fallback = PlayerProfileState(
            selectedHeroId = "unknown_hero_id",
            activeMutatorId = "unknown_mutator_id"
        )
        assertEquals(PlayableHero.BOBS_BUNNY, fallback.selectedHero)
        assertEquals(DailyWeatherMutator.CLEAR_SKIES, fallback.activeMutator)
    }

    @Test
    fun totalStarsAndBossClearCountReflectCatalogBossStages() {
        val bossIds = GameCatalog.stages.filter { it.isBossStage }.map { it.id }
        val nonBossId = GameCatalog.stages.first { !it.isBossStage }.id
        assertTrue(bossIds.isNotEmpty())

        val stars = (1..20).associateWith { 0 }.toMutableMap().apply {
            put(nonBossId, 3)
            put(bossIds.first(), 2)
            if (bossIds.size > 1) put(bossIds[1], 1)
        }
        val state = PlayerProfileState(stageStars = stars)
        val expectedBosses = if (bossIds.size > 1) 2 else 1
        val expectedStars = 3 + 2 + (if (bossIds.size > 1) 1 else 0)
        assertEquals(expectedStars, state.totalStarsEarned)
        assertEquals(expectedBosses, state.bossStagesClearedCount)
    }

    @Test
    fun goldenStatueTiersAndProgressFractionClampCorrectly() {
        assertEquals("Tier 1: Wooden Carrot Crate Pedestal", PlayerProfileState(goldenShards = 0).goldenStatueTierName)
        assertEquals("Tier 1: Wooden Carrot Crate Pedestal", PlayerProfileState(goldenShards = 1).goldenStatueTierName)
        assertEquals("Tier 2: Polished Bronze Bunny Plaza", PlayerProfileState(goldenShards = 2).goldenStatueTierName)
        assertEquals("Tier 3: Gleaming Silver Street Statue", PlayerProfileState(goldenShards = 4).goldenStatueTierName)
        assertEquals("Tier 4: Solid 24-Karat Bobs Monument", PlayerProfileState(goldenShards = 6).goldenStatueTierName)
        assertEquals(
            "Tier 5: 24-Karat Golden World Portal (FULLY POWERED!)",
            PlayerProfileState(goldenShards = 10).goldenStatueTierName
        )

        assertEquals(0f, PlayerProfileState(goldenShards = 0).goldenWorldProgressFraction, 1e-5f)
        assertEquals(0.5f, PlayerProfileState(goldenShards = 5).goldenWorldProgressFraction, 1e-5f)
        assertEquals(1.0f, PlayerProfileState(goldenShards = 10).goldenWorldProgressFraction, 1e-5f)
        assertEquals(1.0f, PlayerProfileState(goldenShards = 42).goldenWorldProgressFraction, 1e-5f)
    }
}
