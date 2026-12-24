package com.bluephoenixstudios.bobsbunnycarrotcity.game

import com.bluephoenixstudios.bobsbunnycarrotcity.model.BiomeTheme
import com.bluephoenixstudios.bobsbunnycarrotcity.model.EnemyKind
import com.bluephoenixstudios.bobsbunnycarrotcity.model.GameCatalog
import com.bluephoenixstudios.bobsbunnycarrotcity.model.StageConfig
import org.junit.Assert.*
import org.junit.Test

class LevelBuilderEdgeCaseTest {

    @Test fun allCatalogStagesBuildWithoutErrors() {
        for (stage in GameCatalog.stages) {
            val built = LevelBuilder.buildStage(stage)
            assertEquals(stage.biome, built.config.biome)
            assertTrue("Stage ${stage.id} should have platforms", built.platforms.isNotEmpty())
            assertTrue("Stage ${stage.id} should have carrots", built.carrots.isNotEmpty())
        }
    }

    @Test fun bossStagesHaveCorrectBossEnemy() {
        val bossStages = GameCatalog.stages.filter { it.isBossStage }
        assertTrue("Should have boss stages", bossStages.isNotEmpty())
        for (stage in bossStages) {
            val built = LevelBuilder.buildStage(stage)
            val bosses = built.enemies.filter { it.kind.isBoss }
            assertTrue("Boss stage ${stage.id} should have at least one boss", bosses.isNotEmpty())
            for (boss in bosses) {
                assertTrue("Boss HP should be >= 3", boss.bossHp >= 3)
                assertTrue("Boss HP should be <= 7", boss.bossHp <= 7)
            }
        }
    }

    @Test fun nonBossStagesHaveNoMiniBosses() {
        val normalStages = GameCatalog.stages.filter { !it.isBossStage && !it.code.startsWith("RUSH") }
        for (stage in normalStages) {
            val built = LevelBuilder.buildStage(stage)
            val bosses = built.enemies.filter { it.kind.isBoss }
            assertTrue("Normal stage ${stage.id} should have no bosses (found ${bosses.size})",
                bosses.isEmpty())
        }
    }

    @Test fun allBiomeThemesUsedInAtLeastOneStage() {
        val usedBiomes = GameCatalog.stages.map { it.biome }.toSet()
        for (biome in BiomeTheme.entries) {
            if (biome == BiomeTheme.GOLDEN_WORLD_KINGDOM) continue
            assertTrue("BiomeTheme.${biome.name} should be used in at least one stage",
                biome in usedBiomes || biome == BiomeTheme.GOLDEN_WORLD_KINGDOM)
        }
    }

    @Test fun stageConfigWorldNumbersAreConsistent() {
        for (stage in GameCatalog.stages) {
            assertTrue("Stage ${stage.id} world number >= 1", stage.worldNumber >= 1)
            assertTrue("Stage ${stage.id} world number <= 11", stage.worldNumber <= 11)
            assertTrue("Stage ${stage.id} length > 0", stage.lengthWorldUnits > 0f)
            assertTrue("Stage ${stage.id} par time > 0", stage.parTimeSeconds > 0f)
        }
    }

    @Test fun groundYIsPositive() {
        assertTrue(LevelBuilder.GROUND_Y > 0f)
    }

    @Test fun platformKindsMappedToAllBiomes() {
        for (biome in BiomeTheme.entries) {
            val stage = StageConfig(
                id = 100, worldNumber = 1, code = "TEST", title = "Test",
                subtitle = "Test", biome = biome, lengthWorldUnits = 2000f,
                parTimeSeconds = 30f, isGoldenRift = false, recommendedHint = ""
            )
            val built = LevelBuilder.buildStage(stage)
            assertTrue("Biome ${biome.name} should produce platforms", built.platforms.isNotEmpty())
        }
    }

    @Test fun stageIdsAreUnique() {
        val ids = GameCatalog.stages.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test fun stageCodesAreUnique() {
        val codes = GameCatalog.stages.map { it.code }
        assertEquals(codes.size, codes.toSet().size)
    }

    @Test fun enemyKindBossesAndMinionsAreDisjoint() {
        val bosses = EnemyKind.entries.filter { it.isBoss }
        val minions = EnemyKind.entries.filter { !it.isBoss }
        assertTrue("Should have bosses", bosses.isNotEmpty())
        assertTrue("Should have minions", minions.isNotEmpty())
        assertEquals(EnemyKind.entries.size, bosses.size + minions.size)
    }
}
