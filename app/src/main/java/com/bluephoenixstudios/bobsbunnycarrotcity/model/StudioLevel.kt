package com.bluephoenixstudios.bobsbunnycarrotcity.model

/** The same closed editor choices are used for editing, import and persistence. */
object StudioLevel {
    val biomes = listOf(BiomeTheme.GOLDEN_WORLD_KINGDOM, BiomeTheme.NEON_ROOFTOPS, BiomeTheme.COSMIC_HARE_FORTRESS)
    val platforms = listOf(PlatformKind.RAINBOW_BRIDGE, PlatformKind.CABLE_CAR_RAIL,
        PlatformKind.BOUNCY_AWNING, PlatformKind.RHYTHM_BEAT_BLOCK, PlatformKind.UPDRAFT_VENT, PlatformKind.SOLID)
    val enemies = listOf(null, EnemyKind.SLY_SCOUT, EnemyKind.STREET_SWEEPER, EnemyKind.MECHA_FOX,
        EnemyKind.GLADIATOR_FOX, EnemyKind.GOLDEN_GUARDIAN_BOSS, EnemyKind.WRENCH_FOX, EnemyKind.ILLUSION_PHANTOM)
    val powerUps = listOf(null, PowerUpType.RAINBOW_CARROT, PowerUpType.GOLDEN_BOBS,
        PowerUpType.WASABI_CARROT, PowerUpType.SWAG_SHADES, PowerUpType.SPRING_KICKS)

    data class Layout(val biome: BiomeTheme, val blocks: List<CustomStudioBlock>)

    fun encode(layout: Layout): String {
        require(layout.biome in biomes && layout.blocks.size == StudioLevelCodec.SEGMENTS)
        val fields = layout.blocks.mapIndexed { index, block ->
            require(block.segmentIndex == index && block.platformKind in platforms &&
                block.enemyKind in enemies && block.powerUpType in powerUps)
            arrayOf(block.platformKind.name, block.enemyKind?.name ?: "-", block.powerUpType?.name ?: "-")
        }.toTypedArray()
        return StudioLevelCodec.encode(layout.biome.name, fields)
    }

    fun decode(code: String): Layout {
        val fields = StudioLevelCodec.decode(code)
        val layout = Layout(BiomeTheme.valueOf(fields[0][0]), (1..StudioLevelCodec.SEGMENTS).map { row ->
            CustomStudioBlock(row - 1, PlatformKind.valueOf(fields[row][0]),
                fields[row][1].takeUnless { it == "-" }?.let { EnemyKind.valueOf(it) },
                fields[row][2].takeUnless { it == "-" }?.let { PowerUpType.valueOf(it) })
        })
        // Reject enum names outside the supported Studio palette, even with a valid checksum.
        require(encode(layout) == code)
        return layout
    }

    fun decodeOrNull(code: String): Layout? = try {
        decode(code)
    } catch (_: IllegalArgumentException) {
        null
    }

    fun stage(layout: Layout): StageConfig {
        encode(layout) // verify the exact snapshot before handing it to the stage builder
        return StageConfig(
            id = 99, worldNumber = 10, code = "STUDIO", title = "Custom Cartoon Course",
            subtitle = "Player-created stage in ${layout.biome.displayName}", biome = layout.biome,
            lengthWorldUnits = 4800f, parTimeSeconds = 45f,
            isGoldenRift = layout.biome == BiomeTheme.GOLDEN_WORLD_KINGDOM,
            recommendedHint = "Test your platforms and hazards!",
            customStudioBlocks = layout.blocks.toList()
        )
    }
}
