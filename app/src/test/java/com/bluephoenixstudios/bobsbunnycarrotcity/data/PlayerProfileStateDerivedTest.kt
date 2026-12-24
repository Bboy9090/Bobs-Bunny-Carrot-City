package com.bluephoenixstudios.bobsbunnycarrotcity.data

import com.bluephoenixstudios.bobsbunnycarrotcity.model.DailyWeatherMutator
import com.bluephoenixstudios.bobsbunnycarrotcity.model.GameCatalog
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlayableHero
import org.junit.Assert.*
import org.junit.Test

class PlayerProfileStateDerivedTest {

    @Test fun totalStarsEarnedSumsAllStages() {
        val stars = (1..20).associateWith { 2 }
        val state = PlayerProfileState(stageStars = stars)
        assertEquals(40, state.totalStarsEarned)
    }

    @Test fun totalStarsEarnedIsZeroByDefault() {
        val state = PlayerProfileState()
        assertEquals(0, state.totalStarsEarned)
    }

    @Test fun bossStagesClearedCountOnlyCountsBossStagesWithStars() {
        val bossIds = GameCatalog.stages.filter { it.isBossStage }.map { it.id }
        assertTrue("Should have boss stages", bossIds.isNotEmpty())
        val stars = bossIds.associateWith { 1 } + ((1..20).toSet() - bossIds.toSet()).associateWith { 3 }
        val state = PlayerProfileState(stageStars = stars)
        assertEquals(bossIds.size, state.bossStagesClearedCount)
    }

    @Test fun bossStagesClearedCountIsZeroWhenNoBossCleared() {
        val state = PlayerProfileState(stageStars = (1..20).associateWith { 0 })
        assertEquals(0, state.bossStagesClearedCount)
    }

    @Test fun goldenStatueTierNameAtEachThreshold() {
        assertEquals("Tier 1: Wooden Carrot Crate Pedestal",
            PlayerProfileState(goldenShards = 0).goldenStatueTierName)
        assertEquals("Tier 1: Wooden Carrot Crate Pedestal",
            PlayerProfileState(goldenShards = 1).goldenStatueTierName)
        assertEquals("Tier 2: Polished Bronze Bunny Plaza",
            PlayerProfileState(goldenShards = 2).goldenStatueTierName)
        assertEquals("Tier 2: Polished Bronze Bunny Plaza",
            PlayerProfileState(goldenShards = 3).goldenStatueTierName)
        assertEquals("Tier 3: Gleaming Silver Street Statue",
            PlayerProfileState(goldenShards = 4).goldenStatueTierName)
        assertEquals("Tier 3: Gleaming Silver Street Statue",
            PlayerProfileState(goldenShards = 5).goldenStatueTierName)
        assertEquals("Tier 4: Solid 24-Karat Bobs Monument",
            PlayerProfileState(goldenShards = 6).goldenStatueTierName)
        assertEquals("Tier 4: Solid 24-Karat Bobs Monument",
            PlayerProfileState(goldenShards = 9).goldenStatueTierName)
        assertEquals("Tier 5: 24-Karat Golden World Portal (FULLY POWERED!)",
            PlayerProfileState(goldenShards = 10).goldenStatueTierName)
        assertEquals("Tier 5: 24-Karat Golden World Portal (FULLY POWERED!)",
            PlayerProfileState(goldenShards = 15).goldenStatueTierName)
    }

    @Test fun goldenWorldProgressFractionAtBoundaries() {
        assertEquals(0f, PlayerProfileState(goldenShards = 0).goldenWorldProgressFraction, 0.001f)
        assertEquals(0.2f, PlayerProfileState(goldenShards = 2).goldenWorldProgressFraction, 0.001f)
        assertEquals(0.5f, PlayerProfileState(goldenShards = 5).goldenWorldProgressFraction, 0.001f)
        assertEquals(1.0f, PlayerProfileState(goldenShards = 10).goldenWorldProgressFraction, 0.001f)
        assertEquals(1.0f, PlayerProfileState(goldenShards = 15).goldenWorldProgressFraction, 0.001f)
    }

    @Test fun selectedHeroFallsBackWhenIdInvalid() {
        val state = PlayerProfileState(selectedHeroId = "nonexistent_hero")
        assertEquals(PlayableHero.BOBS_BUNNY, state.selectedHero)
    }

    @Test fun selectedHeroResolvesAllValidIds() {
        for (hero in PlayableHero.entries) {
            val state = PlayerProfileState(selectedHeroId = hero.id)
            assertEquals(hero, state.selectedHero)
        }
    }

    @Test fun activeMutatorFallsBackWhenIdInvalid() {
        val state = PlayerProfileState(activeMutatorId = "nonexistent_mutator")
        assertEquals(DailyWeatherMutator.CLEAR_SKIES, state.activeMutator)
    }

    @Test fun activeMutatorResolvesAllValidIds() {
        for (mutator in DailyWeatherMutator.entries) {
            val state = PlayerProfileState(activeMutatorId = mutator.id)
            assertEquals(mutator, state.activeMutator)
        }
    }

    @Test fun defaultProfileHasFiveOwnedItems() {
        val state = PlayerProfileState()
        assertEquals(5, state.ownedItemIds.size)
        assertTrue(state.ownedItemIds.contains("head_classic_shades"))
        assertTrue(state.ownedItemIds.contains("hoodie_orange_drip"))
        assertTrue(state.ownedItemIds.contains("kicks_high_tops"))
        assertTrue(state.ownedItemIds.contains("trail_stardust"))
        assertTrue(state.ownedItemIds.contains("badge_coyote_plus"))
    }

    @Test fun defaultEquippedItemsMatchOwnedDefaults() {
        val state = PlayerProfileState()
        assertTrue(state.ownedItemIds.contains(state.equippedHeadgearId))
        assertTrue(state.ownedItemIds.contains(state.equippedHoodieId))
        assertTrue(state.ownedItemIds.contains(state.equippedKicksId))
        assertTrue(state.ownedItemIds.contains(state.equippedTrailId))
        assertTrue(state.ownedItemIds.contains(state.equippedBadgeId))
    }

    @Test fun cosmicCourtDefaultsToLocked() {
        val state = PlayerProfileState()
        assertFalse(state.cosmicCourtUnlocked)
        assertEquals(0, state.cosmicCourtWins)
        assertEquals(0, state.cosmicCourtLosses)
    }
}
