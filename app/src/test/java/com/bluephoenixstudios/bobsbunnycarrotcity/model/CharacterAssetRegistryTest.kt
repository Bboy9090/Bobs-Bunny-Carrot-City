package com.bluephoenixstudios.bobsbunnycarrotcity.model

import org.junit.Assert.*
import org.junit.Test

class CharacterAssetRegistryTest {
    @Test fun allHeroPathsEndWithGlb() {
        val bobPath = "models/characters/bobs_bunny_classic.glb"
        for (hero in PlayableHero.entries) {
            val path = stageHeroModelPath(hero, bobPath)
            assertTrue("$hero path must end with .glb", path.endsWith(".glb"))
            assertTrue("$hero path must start with models/", path.startsWith("models/"))
        }
    }

    @Test fun nonBobHeroesProduceDistinctPaths() {
        val bobPath = "models/characters/bobs_bunny_classic.glb"
        val nonBobPaths = PlayableHero.entries
            .filter { it != PlayableHero.BOBS_BUNNY }
            .map { stageHeroModelPath(it, bobPath) }
        assertEquals(nonBobPaths.size, nonBobPaths.toSet().size)
    }

    @Test fun everyPlayableHeroResolvesItsOwnMeshAndOnlyBobUsesCostumes() {
        val classic = "models/characters/bobs_bunny_classic_lod2.glb"
        val adventure = "models/characters/bobs_bunny_adventure_lod2.glb"
        val expected = mapOf(
            PlayableHero.BOBS_BUNNY to classic,
            PlayableHero.ROXY_SPARKS to "models/characters/roxy_sparks.glb",
            PlayableHero.BRICK_BADGER to "models/characters/brick_badger.glb",
            PlayableHero.GOLDEN_BOBS_CHAMPION to "models/characters/golden24k_bobs.glb",
            PlayableHero.COSMIC_EMPRESS_BUNZILLA to "models/villains/empress_bunzilla.glb",
            PlayableHero.REFORMED_DON_FOXONE to "models/villains/don_foxone.glb"
        )
        assertEquals(PlayableHero.entries.toSet(), expected.keys)
        assertEquals(expected.size, expected.values.toSet().size)
        for ((hero, path) in expected) {
            assertEquals(path, stageHeroModelPath(hero, classic))
            assertEquals(if (hero == PlayableHero.BOBS_BUNNY) adventure else path,
                stageHeroModelPath(hero, adventure))
        }
    }
}
