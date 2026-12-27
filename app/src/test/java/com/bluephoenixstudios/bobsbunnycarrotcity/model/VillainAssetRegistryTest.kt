package com.bluephoenixstudios.bobsbunnycarrotcity.model

import com.bluephoenixstudios.bobsbunnycarrotcity.game.LevelBuilder
import org.junit.Assert.*
import org.junit.Test

class VillainAssetRegistryTest {

    @Test fun everyEnemyKindResolvesToAValidAssetPath() {
        for (kind in EnemyKind.entries) {
            val path = stageEnemyModelPath(kind)
            assertTrue("$kind path must start with models/villains/", path.startsWith("models/villains/"))
            assertTrue("$kind path must end with .glb", path.endsWith(".glb"))
        }
    }

    @Test fun bossEnemiesUseDistinctCanonicalModels() {
        val bosses = EnemyKind.entries.filter { it.isBoss }
        assertTrue("At least 4 boss types expected", bosses.size >= 4)
        for (boss in bosses) {
            val path = stageEnemyModelPath(boss)
            assertFalse("Boss $boss must not use sly_scout_fox.glb", path.contains("sly_scout_fox"))
        }
    }

    @Test fun bossEnemiesAreTallerThanMinions() {
        val minionHeight = stageEnemyHeight(EnemyKind.SLY_SCOUT)
        for (kind in EnemyKind.entries.filter { it.isBoss }) {
            assertTrue("Boss ${kind.name} must be taller than minions",
                stageEnemyHeight(kind) > minionHeight)
        }
    }

    @Test fun knownCanonicalPathsAreCorrect() {
        assertEquals("models/villains/sly_scout_fox.glb", stageEnemyModelPath(EnemyKind.SLY_SCOUT))
        assertEquals("models/villains/sly_scout_fox.glb", stageEnemyModelPath(EnemyKind.STREET_SWEEPER))
        assertEquals("models/villains/wrench_fox.glb", stageEnemyModelPath(EnemyKind.WRENCH_FOX))
        assertEquals("models/villains/mecha_fox.glb", stageEnemyModelPath(EnemyKind.MECHA_FOX))
        assertEquals("models/villains/gladiator_fox.glb", stageEnemyModelPath(EnemyKind.GLADIATOR_FOX))
        assertEquals("models/villains/illusion_phantom.glb", stageEnemyModelPath(EnemyKind.ILLUSION_PHANTOM))
        assertEquals("models/villains/don_foxone.glb", stageEnemyModelPath(EnemyKind.DON_FOXONE_BOSS))
        assertEquals("models/villains/great_furtini.glb", stageEnemyModelPath(EnemyKind.GREAT_FURTINI_BOSS))
        assertEquals("models/villains/empress_bunzilla.glb", stageEnemyModelPath(EnemyKind.EMPRESS_BUNZILLA_BOSS))
        assertEquals("models/villains/golden_guardian_boss.glb", stageEnemyModelPath(EnemyKind.GOLDEN_GUARDIAN_BOSS))
        assertEquals("models/villains/omega_animator_boss.glb", stageEnemyModelPath(EnemyKind.OMEGA_ANIMATOR_BOSS))
    }

    @Test fun previouslySharedEnemiesNowHaveUniqueModels() {
        val mecha = stageEnemyModelPath(EnemyKind.MECHA_FOX)
        val gladiator = stageEnemyModelPath(EnemyKind.GLADIATOR_FOX)
        val phantom = stageEnemyModelPath(EnemyKind.ILLUSION_PHANTOM)
        val guardian = stageEnemyModelPath(EnemyKind.GOLDEN_GUARDIAN_BOSS)
        val omega = stageEnemyModelPath(EnemyKind.OMEGA_ANIMATOR_BOSS)
        val uniquePaths = setOf(mecha, gladiator, phantom, guardian, omega)
        assertEquals("All 5 previously-shared enemies must have distinct GLBs", 5, uniquePaths.size)
        assertFalse("MECHA_FOX must not share wrench_fox", mecha.contains("wrench_fox"))
        assertFalse("GLADIATOR_FOX must not share sly_scout_fox", gladiator.contains("sly_scout_fox"))
        assertFalse("ILLUSION_PHANTOM must not share great_furtini", phantom.contains("great_furtini"))
        assertFalse("GOLDEN_GUARDIAN_BOSS must not share don_foxone", guardian.contains("don_foxone"))
        assertFalse("OMEGA_ANIMATOR_BOSS must not share empress_bunzilla", omega.contains("empress_bunzilla"))
    }

    @Test fun everyGameCatalogStageSpawnsEnemiesWithValidAssets() {
        val knownGlbs = setOf(
            "models/villains/sly_scout_fox.glb",
            "models/villains/wrench_fox.glb",
            "models/villains/don_foxone.glb",
            "models/villains/great_furtini.glb",
            "models/villains/empress_bunzilla.glb",
            "models/villains/mecha_fox.glb",
            "models/villains/gladiator_fox.glb",
            "models/villains/illusion_phantom.glb",
            "models/villains/golden_guardian_boss.glb",
            "models/villains/omega_animator_boss.glb"
        )
        for (stage in GameCatalog.stages) {
            val built = LevelBuilder.buildStage(stage)
            for (enemy in built.enemies) {
                val path = stageEnemyModelPath(enemy.kind)
                assertTrue(
                    "Stage ${stage.code} spawns ${enemy.kind.name} → $path not in known GLBs",
                    path in knownGlbs
                )
            }
        }
    }

    @Test fun allRegistryPathsMapToKnownOnDiskAssets() {
        val knownAssets = setOf(
            "models/villains/sly_scout_fox.glb",
            "models/villains/wrench_fox.glb",
            "models/villains/don_foxone.glb",
            "models/villains/great_furtini.glb",
            "models/villains/empress_bunzilla.glb",
            "models/villains/mecha_fox.glb",
            "models/villains/gladiator_fox.glb",
            "models/villains/illusion_phantom.glb",
            "models/villains/golden_guardian_boss.glb",
            "models/villains/omega_animator_boss.glb"
        )
        for (kind in EnemyKind.entries) {
            val path = stageEnemyModelPath(kind)
            assertTrue(
                "${kind.name} maps to $path which is not a known on-disk asset",
                path in knownAssets
            )
        }
    }

    @Test fun bossRushGauntletSpawnsAllFourBosses() {
        val rushStage = GameCatalog.stages.first { it.isBossRush }
        val built = LevelBuilder.buildStage(rushStage)
        val bossKinds = built.enemies.map { it.kind }.filter { it.isBoss }.toSet()
        assertTrue("Rush must spawn DON_FOXONE_BOSS", EnemyKind.DON_FOXONE_BOSS in bossKinds)
        assertTrue("Rush must spawn GREAT_FURTINI_BOSS", EnemyKind.GREAT_FURTINI_BOSS in bossKinds)
        assertTrue("Rush must spawn WRENCH_BOSS", EnemyKind.WRENCH_BOSS in bossKinds)
        assertTrue("Rush must spawn GOLDEN_GUARDIAN_BOSS", EnemyKind.GOLDEN_GUARDIAN_BOSS in bossKinds)
    }
}
