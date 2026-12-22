package com.bluephoenixstudios.bobsbunnycarrotcity.model

import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.GlbContainer
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldAssetRegistryTest {
    private val assetsRoot = File("../assets")

    @Test
    fun everyBiomeResolvesToExistingUnskinnedWorldGlb() {
        for (biome in BiomeTheme.entries) {
            val path = biomeWorldModelPath(biome)
            assertTrue("$biome path must start with models/worlds/", path.startsWith("models/worlds/"))
            assertTrue("$biome path must end with .glb", path.endsWith(".glb"))
            val file = File(assetsRoot, path)
            assertTrue("$biome missing world GLB on disk: $path", file.isFile)
            val parsed = GlbContainer.parse(file.readBytes())
            assertFalse("$biome world GLB must not contain skins: $path", parsed.json.contains("\"skins\""))
            assertFalse("$biome world GLB binary chunk must not be empty", parsed.binary.isEmpty())
        }
    }

    @Test
    fun allGameCatalogStagesHaveValidWorldAndSkyRgb() {
        for (stage in GameCatalog.stages) {
            val worldPath = biomeWorldModelPath(stage.biome)
            assertTrue("Stage ${stage.code} missing GLB: $worldPath", File(assetsRoot, worldPath).isFile)
            val sky = stageBiomeSkyRgb(stage.biome)
            for (ch in listOf(sky.r, sky.g, sky.b)) {
                assertTrue("Stage ${stage.code} sky channel not finite: $sky", ch.isFinite())
                assertTrue("Stage ${stage.code} sky channel out of [0.04, 0.92]: $sky", ch in 0.04f..0.92f)
            }
        }
    }

    @Test
    fun namedSceneConstantsExistAndParseAsGlbs() {
        val constants = listOf(
            NEW_CARROT_CITY_WORLD_PATH,
            COSMIC_COURT_ARENA_PATH,
            SKY_DOME_PATH,
            CLOUD_RING_PATH
        )
        for (path in constants) {
            val file = File(assetsRoot, path)
            assertTrue("Missing scene GLB on disk: $path", file.isFile)
            val parsed = GlbContainer.parse(file.readBytes())
            assertFalse("Scene GLB must not contain skins: $path", parsed.json.contains("\"skins\""))
            assertFalse("Scene GLB binary chunk must not be empty: $path", parsed.binary.isEmpty())
        }
    }

    @Test
    fun worldNumbersOneThroughTenMapToTenDistinctGlbs() {
        val paths = (1..10).map { worldModelPath(it) }
        assertEquals(10, paths.toSet().size)
        for (path in paths) {
            assertTrue("Missing numbered world GLB: $path", File(assetsRoot, path).isFile)
        }
        assertEquals(NEW_CARROT_CITY_WORLD_PATH, worldModelPath(0))
        assertEquals("models/worlds/world_10_golden_world.glb", worldModelPath(11))
    }

    @Test
    fun distinctBiomesProduceDistinctSkyLightingTints() {
        val forest = stageBiomeSkyRgb(BiomeTheme.FOREST_OUTSKIRTS)
        val neon = stageBiomeSkyRgb(BiomeTheme.NEON_ROOFTOPS)
        val golden = stageBiomeSkyRgb(BiomeTheme.GOLDEN_WORLD_KINGDOM)
        assertNotEquals(forest, neon)
        assertNotEquals(forest, golden)
        assertNotEquals(neon, golden)
    }
}
