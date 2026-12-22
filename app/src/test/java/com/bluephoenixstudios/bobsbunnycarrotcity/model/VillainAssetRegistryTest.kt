package com.bluephoenixstudios.bobsbunnycarrotcity.model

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
        assertEquals("models/villains/don_foxone.glb", stageEnemyModelPath(EnemyKind.DON_FOXONE_BOSS))
        assertEquals("models/villains/great_furtini.glb", stageEnemyModelPath(EnemyKind.GREAT_FURTINI_BOSS))
        assertEquals("models/villains/empress_bunzilla.glb", stageEnemyModelPath(EnemyKind.EMPRESS_BUNZILLA_BOSS))
    }
}
