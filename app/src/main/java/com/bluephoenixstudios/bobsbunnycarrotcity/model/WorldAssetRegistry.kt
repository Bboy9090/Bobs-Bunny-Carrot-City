package com.bluephoenixstudios.bobsbunnycarrotcity.model

internal const val NEW_CARROT_CITY_WORLD_PATH = "models/worlds/world_01_new_carrot_city.glb"
internal const val COSMIC_COURT_ARENA_PATH = "models/worlds/cosmic_court_arena.glb"
internal const val SKY_DOME_PATH = "models/sky/sky_dome.glb"
internal const val CLOUD_RING_PATH = "models/sky/cloud_ring.glb"

internal data class BiomeSkyRgb(val r: Float, val g: Float, val b: Float)

internal fun worldModelPath(worldNumber: Int): String = when {
    worldNumber <= 1 -> NEW_CARROT_CITY_WORLD_PATH
    worldNumber == 2 -> "models/worlds/world_02_san_francis_kale.glb"
    worldNumber == 3 -> "models/worlds/world_03_toky_oat.glb"
    worldNumber == 4 -> "models/worlds/world_04_rome_aine.glb"
    worldNumber == 5 -> "models/worlds/world_05_lond_onion.glb"
    worldNumber == 6 -> "models/worlds/world_06_mount_vesuvi_apple.glb"
    worldNumber == 7 -> "models/worlds/world_07_rio_de_jalapeno.glb"
    worldNumber == 8 -> "models/worlds/world_08_chicag_artichoke.glb"
    worldNumber == 9 -> "models/worlds/world_09_cosmic_hare_fortress.glb"
    else -> "models/worlds/world_10_golden_world.glb"
}

/** Exhaustive BiomeTheme -> world GLB routing so new biomes fail to compile until registered. */
internal fun biomeWorldModelPath(biome: BiomeTheme): String = when (biome) {
    BiomeTheme.FOREST_OUTSKIRTS,
    BiomeTheme.NEON_ROOFTOPS,
    BiomeTheme.METRO_BURROWS,
    BiomeTheme.SKY_HIGH_CRANES,
    BiomeTheme.BOSS_ARENA -> NEW_CARROT_CITY_WORLD_PATH
    BiomeTheme.SAN_FRANCIS_KALE -> "models/worlds/world_02_san_francis_kale.glb"
    BiomeTheme.TOKY_OAT -> "models/worlds/world_03_toky_oat.glb"
    BiomeTheme.ROME_AINE -> "models/worlds/world_04_rome_aine.glb"
    BiomeTheme.LOND_ONION -> "models/worlds/world_05_lond_onion.glb"
    BiomeTheme.VESUVI_APPLE -> "models/worlds/world_06_mount_vesuvi_apple.glb"
    BiomeTheme.RIO_DE_JALAPENO -> "models/worlds/world_07_rio_de_jalapeno.glb"
    BiomeTheme.CHICAG_ARTICHOKE -> "models/worlds/world_08_chicag_artichoke.glb"
    BiomeTheme.COSMIC_HARE_FORTRESS -> "models/worlds/world_09_cosmic_hare_fortress.glb"
    BiomeTheme.GOLDEN_RIFT,
    BiomeTheme.GOLDEN_WORLD_KINGDOM,
    BiomeTheme.LOONEY_MULTIVERSE -> "models/worlds/world_10_golden_world.glb"
}

internal fun stageBiomeSkyRgb(biome: BiomeTheme): BiomeSkyRgb = BiomeSkyRgb(
    r = biome.skyTop.red.coerceIn(0.04f, 0.92f),
    g = biome.skyTop.green.coerceIn(0.04f, 0.92f),
    b = biome.skyTop.blue.coerceIn(0.04f, 0.92f)
)
