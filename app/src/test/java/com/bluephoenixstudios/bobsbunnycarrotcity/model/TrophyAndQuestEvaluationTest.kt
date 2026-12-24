package com.bluephoenixstudios.bobsbunnycarrotcity.model

import org.junit.Assert.*
import org.junit.Test

class TrophyAndQuestEvaluationTest {

    @Test fun firstHopTrophyUnlocksAtOneStarOnly() {
        val trophy = GameCatalog.franchiseTrophies.first { it.id == "trophy_first_hop" }
        assertFalse(trophy.isUnlocked(0, 0, 0, 0, 0))
        assertTrue(trophy.isUnlocked(0, 0, 1, 0, 0))
        assertTrue(trophy.isUnlocked(999, 999, 1, 999, 999))
    }

    @Test fun carrotTycoonRequires300Carrots() {
        val trophy = GameCatalog.franchiseTrophies.first { it.id == "trophy_carrot_tycoon" }
        assertFalse(trophy.isUnlocked(299, 0, 0, 0, 0))
        assertTrue(trophy.isUnlocked(300, 0, 0, 0, 0))
    }

    @Test fun goldenMonumentRequires6Shards() {
        val trophy = GameCatalog.franchiseTrophies.first { it.id == "trophy_golden_monument" }
        assertFalse(trophy.isUnlocked(0, 5, 0, 0, 0))
        assertTrue(trophy.isUnlocked(0, 6, 0, 0, 0))
    }

    @Test fun bossSlayerRequires3Bosses() {
        val trophy = GameCatalog.franchiseTrophies.first { it.id == "trophy_boss_slayer" }
        assertFalse(trophy.isUnlocked(0, 0, 0, 2, 0))
        assertTrue(trophy.isUnlocked(0, 0, 0, 3, 0))
    }

    @Test fun partyChampRequiresOneMpWin() {
        val trophy = GameCatalog.franchiseTrophies.first { it.id == "trophy_party_champ" }
        assertFalse(trophy.isUnlocked(0, 0, 0, 0, 0))
        assertTrue(trophy.isUnlocked(0, 0, 0, 0, 1))
    }

    @Test fun crownSovereignRequires15Stars() {
        val trophy = GameCatalog.franchiseTrophies.first { it.id == "trophy_crown_sovereign" }
        assertFalse(trophy.isUnlocked(0, 0, 14, 0, 0))
        assertTrue(trophy.isUnlocked(0, 0, 15, 0, 0))
    }

    @Test fun multiverseAnimatorRequires5Bosses() {
        val trophy = GameCatalog.franchiseTrophies.first { it.id == "trophy_multiverse_animator" }
        assertFalse(trophy.isUnlocked(0, 0, 0, 4, 0))
        assertTrue(trophy.isUnlocked(0, 0, 0, 5, 0))
    }

    @Test fun trophiesRejectInsufficientProgressAcrossAllDimensions() {
        for (trophy in GameCatalog.franchiseTrophies) {
            assertFalse("${trophy.id} should not unlock with all zeros",
                trophy.isUnlocked(0, 0, 0, 0, 0))
        }
    }

    @Test fun djTurnipQuestRequires150Carrots() {
        val quest = GameCatalog.cityQuests.first { it.id == "quest_dj_turnip" }
        assertFalse(quest.isCompletedCheck(149, 0, 0, 0))
        assertTrue(quest.isCompletedCheck(150, 0, 0, 0))
        assertEquals(75, quest.rewardCarrots)
        assertEquals(1, quest.rewardShards)
    }

    @Test fun mayorMarrowQuestRequires3Shards() {
        val quest = GameCatalog.cityQuests.first { it.id == "quest_mayor_marrow" }
        assertFalse(quest.isCompletedCheck(0, 2, 0, 0))
        assertTrue(quest.isCompletedCheck(0, 3, 0, 0))
    }

    @Test fun moleMechanicQuestRequires8Stars() {
        val quest = GameCatalog.cityQuests.first { it.id == "quest_mole_mechanic" }
        assertFalse(quest.isCompletedCheck(0, 0, 7, 0))
        assertTrue(quest.isCompletedCheck(0, 0, 8, 0))
    }

    @Test fun cosmicChampionQuestRequires2Bosses() {
        val quest = GameCatalog.cityQuests.first { it.id == "quest_cosmic_champion" }
        assertFalse(quest.isCompletedCheck(0, 0, 0, 1))
        assertTrue(quest.isCompletedCheck(0, 0, 0, 2))
    }

    @Test fun sovereignQuestRequires3Bosses() {
        val quest = GameCatalog.cityQuests.first { it.id == "quest_24k_sovereign" }
        assertFalse(quest.isCompletedCheck(0, 0, 0, 2))
        assertTrue(quest.isCompletedCheck(0, 0, 0, 3))
    }

    @Test fun inkwellDirectorQuestRequires12Stars() {
        val quest = GameCatalog.cityQuests.first { it.id == "quest_inkwell_director" }
        assertFalse(quest.isCompletedCheck(0, 0, 11, 0))
        assertTrue(quest.isCompletedCheck(0, 0, 12, 0))
    }

    @Test fun questRewardsAreStrictlyPositive() {
        for (quest in GameCatalog.cityQuests) {
            assertTrue("${quest.id} rewardCarrots must be positive", quest.rewardCarrots > 0)
            assertTrue("${quest.id} rewardShards must be positive", quest.rewardShards > 0)
        }
    }

    @Test fun questsHaveStrictlyAscendingDifficulty() {
        val quests = GameCatalog.cityQuests
        for (i in 1 until quests.size) {
            assertTrue("${quests[i].id} should reward more carrots than ${quests[i - 1].id}",
                quests[i].rewardCarrots >= quests[i - 1].rewardCarrots)
        }
    }
}
