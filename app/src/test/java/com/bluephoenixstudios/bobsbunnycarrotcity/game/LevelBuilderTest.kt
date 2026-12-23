package com.bluephoenixstudios.bobsbunnycarrotcity.game

import com.bluephoenixstudios.bobsbunnycarrotcity.model.BiomeTheme
import com.bluephoenixstudios.bobsbunnycarrotcity.model.EnemyKind
import com.bluephoenixstudios.bobsbunnycarrotcity.model.GameCatalog
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlatformKind
import com.bluephoenixstudios.bobsbunnycarrotcity.model.StageConfig
import org.junit.Assert.*
import org.junit.Test

class LevelBuilderTest {

    @Test fun groundYIsPositive() {
        assertTrue(LevelBuilder.GROUND_Y > 0f)
    }

    @Test fun standardStageHasGroundPlatformAndGoal() {
        val stage = GameCatalog.stages.first { !it.isBossStage && !it.isBossRush }
        val built = LevelBuilder.buildStage(stage)
        assertTrue(built.platforms.isNotEmpty())
        assertTrue(built.goalX > 0f)
        assertTrue(built.goalX <= stage.lengthWorldUnits)
        val ground = built.platforms.first()
        assertEquals(LevelBuilder.GROUND_Y, ground.y, 0.01f)
    }

    @Test fun bossStageContainsExactlyOneBoss() {
        val bossStage = GameCatalog.stages.first { it.isBossStage && !it.isBossRush }
        val built = LevelBuilder.buildStage(bossStage)
        val bosses = built.enemies.filter { it.kind.isBoss }
        assertEquals(1, bosses.size)
    }

    @Test fun bossRushSpawnsFourBossesInSequence() {
        val rushStage = GameCatalog.stages.first { it.isBossRush }
        val built = LevelBuilder.buildStage(rushStage)
        val bosses = built.enemies.filter { it.kind.isBoss }
        assertEquals(4, bosses.size)
        val bossKinds = bosses.map { it.kind }.toSet()
        assertTrue(EnemyKind.DON_FOXONE_BOSS in bossKinds)
        assertTrue(EnemyKind.GREAT_FURTINI_BOSS in bossKinds)
        assertTrue(EnemyKind.WRENCH_BOSS in bossKinds)
        assertTrue(EnemyKind.GOLDEN_GUARDIAN_BOSS in bossKinds)
    }

    @Test fun bossRushHasPowerUpsForEachZone() {
        val rushStage = GameCatalog.stages.first { it.isBossRush }
        val built = LevelBuilder.buildStage(rushStage)
        assertEquals(4, built.powerUps.size)
    }

    @Test fun everyStageHasAtLeastOnePlatform() {
        for (stage in GameCatalog.stages) {
            val built = LevelBuilder.buildStage(stage)
            assertTrue("Stage ${stage.code} has no platforms", built.platforms.isNotEmpty())
        }
    }

    @Test fun everyStageGoalIsReachable() {
        for (stage in GameCatalog.stages) {
            val built = LevelBuilder.buildStage(stage)
            assertTrue("Stage ${stage.code} goal at ${built.goalX} <= 0", built.goalX > 0f)
        }
    }

    @Test fun standardStageSpawnsAtLeastOneEnemy() {
        for (stage in GameCatalog.stages.filter { !it.isBossRush }) {
            val built = LevelBuilder.buildStage(stage)
            assertTrue(
                "Stage ${stage.code} has no enemies",
                built.enemies.isNotEmpty()
            )
        }
    }

    @Test fun standardStageSpawnsCarrots() {
        for (stage in GameCatalog.stages) {
            val built = LevelBuilder.buildStage(stage)
            assertTrue(
                "Stage ${stage.code} has no carrots",
                built.carrots.isNotEmpty()
            )
        }
    }

    @Test fun bossStageHasElevatedPlatformsForTactics() {
        val bossStage = GameCatalog.stages.first { it.isBossStage && !it.isBossRush }
        val built = LevelBuilder.buildStage(bossStage)
        val elevated = built.platforms.filter { it.y < LevelBuilder.GROUND_Y }
        assertTrue("Boss stage needs elevated platforms for tactics", elevated.isNotEmpty())
    }

    @Test fun enemyPatrolBoundsAreValid() {
        for (stage in GameCatalog.stages) {
            val built = LevelBuilder.buildStage(stage)
            for (enemy in built.enemies) {
                assertTrue(
                    "Stage ${stage.code} enemy ${enemy.kind.name} minX=${enemy.minX} >= maxX=${enemy.maxX}",
                    enemy.minX < enemy.maxX
                )
            }
        }
    }

    @Test fun bossHpMatchesMaxHp() {
        for (stage in GameCatalog.stages) {
            val built = LevelBuilder.buildStage(stage)
            for (enemy in built.enemies) {
                assertEquals(
                    "Stage ${stage.code} ${enemy.kind.name} hp != maxHp at spawn",
                    enemy.bossMaxHp, enemy.bossHp
                )
            }
        }
    }

    @Test fun uniqueEnemyIdsPerStage() {
        for (stage in GameCatalog.stages) {
            val built = LevelBuilder.buildStage(stage)
            val ids = built.enemies.map { it.id }
            assertEquals("Stage ${stage.code} has duplicate enemy IDs", ids.size, ids.toSet().size)
        }
    }

    @Test fun uniqueCarrotIdsPerStage() {
        for (stage in GameCatalog.stages) {
            val built = LevelBuilder.buildStage(stage)
            val ids = built.carrots.map { it.id }
            assertEquals("Stage ${stage.code} has duplicate carrot IDs", ids.size, ids.toSet().size)
        }
    }

    @Test fun stageConfigMatchesBuiltData() {
        for (stage in GameCatalog.stages) {
            val built = LevelBuilder.buildStage(stage)
            assertSame(stage, built.config)
        }
    }
}
