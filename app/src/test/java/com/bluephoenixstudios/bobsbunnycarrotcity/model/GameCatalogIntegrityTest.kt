package com.bluephoenixstudios.bobsbunnycarrotcity.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameCatalogIntegrityTest {

    @Test
    fun stagesHaveUniqueIdsCodesPositiveBoundsAndBossRush() {
        val stages = GameCatalog.stages
        assertEquals(20, stages.size)
        assertEquals("Duplicate stage IDs", stages.size, stages.map { it.id }.toSet().size)
        assertEquals("Duplicate stage codes", stages.size, stages.map { it.code }.toSet().size)

        for (stage in stages) {
            assertTrue("${stage.code} title must not be blank", stage.title.isNotBlank())
            assertTrue("${stage.code} subtitle must not be blank", stage.subtitle.isNotBlank())
            assertTrue("${stage.code} length must be positive", stage.lengthWorldUnits > 0f)
            assertTrue("${stage.code} parTime must be positive", stage.parTimeSeconds > 0f)
            if (stage.isBossStage && !stage.isBossRush) {
                assertTrue("${stage.code} boss stage must specify a boss enemy kind", stage.bossEnemyKind != null)
            }
        }

        val worlds = stages.map { it.worldNumber }.toSet()
        for (world in 1..10) {
            assertTrue("Missing stage coverage for World $world", world in worlds)
        }
        assertTrue("Expected at least one Boss Rush stage", stages.any { it.isBossRush })
    }

    @Test
    fun swagItemsTrophiesAndQuestsHaveUniqueIdsAndValidRewards() {
        val swag = GameCatalog.swagItems
        assertTrue(swag.isNotEmpty())
        assertEquals("Duplicate swag item IDs", swag.size, swag.map { it.id }.toSet().size)
        for (item in swag) {
            assertTrue("${item.id} name must not be blank", item.name.isNotBlank())
            assertTrue("${item.id} cost must be non-negative", item.costCarrots >= 0)
        }
        val categories = swag.map { it.category }.toSet()
        for (cat in SwagCategory.entries) {
            assertTrue("No swag items found for category $cat", cat in categories)
        }

        val trophies = GameCatalog.franchiseTrophies
        assertTrue(trophies.isNotEmpty())
        assertEquals("Duplicate trophy IDs", trophies.size, trophies.map { it.id }.toSet().size)
        for (trophy in trophies) {
            assertTrue("${trophy.id} title must not be blank", trophy.title.isNotBlank())
            assertTrue("${trophy.id} description must not be blank", trophy.description.isNotBlank())
        }

        val quests = GameCatalog.cityQuests
        assertTrue(quests.isNotEmpty())
        assertEquals("Duplicate quest IDs", quests.size, quests.map { it.id }.toSet().size)
        for (quest in quests) {
            assertTrue("${quest.id} npcName must not be blank", quest.npcName.isNotBlank())
            assertTrue("${quest.id} rewardCarrots must be non-negative", quest.rewardCarrots >= 0)
            assertTrue("${quest.id} rewardShards must be non-negative", quest.rewardShards >= 0)
        }
    }

    @Test
    fun playableHeroesAndBobSkinsAreComplete() {
        assertTrue(PlayableHero.entries.size >= 6)
        assertEquals(
            "Duplicate hero display names",
            PlayableHero.entries.size,
            PlayableHero.entries.map { it.displayName }.toSet().size
        )
        assertEquals(listOf(BobSkin.CLASSIC, BobSkin.ADVENTURE), BobSkin.entries)
    }
}
