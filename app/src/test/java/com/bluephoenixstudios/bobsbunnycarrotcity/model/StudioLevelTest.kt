package com.bluephoenixstudios.bobsbunnycarrotcity.model

import com.bluephoenixstudios.bobsbunnycarrotcity.game.LevelBuilder
import org.junit.Assert.*
import org.junit.Test

class StudioLevelTest {
    @Test fun allEditorChoicesRoundTripAndFeedRealBuilder() {
        for (biome in StudioLevel.biomes) for (platform in StudioLevel.platforms)
            for (enemy in StudioLevel.enemies) for (item in StudioLevel.powerUps) {
                val layout = StudioLevel.Layout(biome, List(6) { index ->
                    CustomStudioBlock(index, platform, enemy, item)
                })
                val decoded = StudioLevel.decode(StudioLevel.encode(layout))
                assertEquals(layout, decoded)
                val built = LevelBuilder.buildStage(StudioLevel.stage(decoded))
                assertEquals(biome, built.config.biome)
                assertEquals(layout.blocks, built.config.customStudioBlocks)
                assertEquals(List(6) { platform }, built.platforms.filter { it.height == 28f }.map { it.kind })
                assertEquals(if (enemy == null) emptyList() else List(6) { enemy }, built.enemies.map { it.kind })
                assertEquals(if (item == null) emptyList() else List(6) { item }, built.powerUps.map { it.type })
            }
    }

    @Test fun rejectsChecksummedButUnsupportedContentAndInvalidIndices() {
        val fields = Array(6) { arrayOf("SOLID", "-", "-") }
        fields[4][2] = "NOT_A_POWERUP"
        assertNull(StudioLevel.decodeOrNull(StudioLevelCodec.encode("GOLDEN_WORLD_KINGDOM", fields)))
        fields[4][2] = "-"
        fields[4][0] = "ILLUSION_BOOKSHELF" // real enum, not admitted to Studio palette
        assertNull(StudioLevel.decodeOrNull(StudioLevelCodec.encode("GOLDEN_WORLD_KINGDOM", fields)))
        assertNull(StudioLevel.decodeOrNull("STUDIO-GOL-000000000000"))
        val invalid = StudioLevel.Layout(StudioLevel.biomes.first(), List(6) { CustomStudioBlock(0, PlatformKind.SOLID, null, null) })
        assertTrue(runCatching { StudioLevel.encode(invalid) }.isFailure)
    }
}
