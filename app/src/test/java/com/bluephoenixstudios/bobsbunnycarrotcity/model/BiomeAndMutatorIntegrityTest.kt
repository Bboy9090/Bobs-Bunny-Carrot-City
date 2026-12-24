package com.bluephoenixstudios.bobsbunnycarrotcity.model

import org.junit.Assert.*
import org.junit.Test

class BiomeAndMutatorIntegrityTest {

    @Test fun allBiomesHavePositiveWorldNumbersAndValidGravity() {
        for (biome in BiomeTheme.entries) {
            assertTrue("${biome.name} worldNumber must be positive", biome.worldNumber > 0)
            assertTrue("${biome.name} gravityMultiplier must be positive", biome.gravityMultiplier > 0f)
            assertTrue("${biome.name} gravityMultiplier must not exceed 2", biome.gravityMultiplier <= 2f)
        }
    }

    @Test fun biomeDisplayNamesAreUniqueAndNonBlank() {
        val names = BiomeTheme.entries.map { it.displayName }
        assertEquals("Duplicate biome display names", names.size, names.toSet().size)
        for (biome in BiomeTheme.entries) {
            assertTrue("${biome.name} displayName must not be blank", biome.displayName.isNotBlank())
        }
    }

    @Test fun biomesCoverAllElevenWorldNumbers() {
        val covered = BiomeTheme.entries.map { it.worldNumber }.toSet()
        for (w in 1..11) {
            assertTrue("No biome covers world $w", w in covered)
        }
    }

    @Test fun risingSalsaOnlyOnVolcanicBiome() {
        val salsa = BiomeTheme.entries.filter { it.hasRisingSalsa }
        assertEquals(1, salsa.size)
        assertEquals(BiomeTheme.VESUVI_APPLE, salsa.single())
    }

    @Test fun reducedGravityBiomesAreCosmic() {
        val reduced = BiomeTheme.entries.filter { it.gravityMultiplier < 1f }
        assertTrue("At least one biome should have reduced gravity", reduced.isNotEmpty())
        for (biome in reduced) {
            assertTrue("${biome.name} reduced-gravity biome should be in a high world",
                biome.worldNumber >= 9 || biome.name.contains("GOLDEN") || biome.name.contains("COSMIC"))
        }
    }

    @Test fun mutatorIdsAreUniqueAndPropertiesValid() {
        val ids = DailyWeatherMutator.entries.map { it.id }
        assertEquals("Duplicate mutator IDs", ids.size, ids.toSet().size)
        for (m in DailyWeatherMutator.entries) {
            assertTrue("${m.name} id must not be blank", m.id.isNotBlank())
            assertTrue("${m.name} title must not be blank", m.title.isNotBlank())
            assertTrue("${m.name} gravityScale must be positive", m.gravityScale > 0f)
            assertTrue("${m.name} speedScale must be positive", m.speedScale > 0f)
            assertTrue("${m.name} carrotMultiplierBonus must be non-negative", m.carrotMultiplierBonus >= 0)
        }
    }

    @Test fun clearSkiesMutatorIsNeutralBaseline() {
        val clear = DailyWeatherMutator.CLEAR_SKIES
        assertEquals(1f, clear.gravityScale, 0f)
        assertEquals(1f, clear.speedScale, 0f)
        assertEquals(0, clear.carrotMultiplierBonus)
    }

    @Test fun powerUpTypesHavePositiveDurationsAndUniqueEmojis() {
        for (p in PowerUpType.entries) {
            assertTrue("${p.name} duration must be positive", p.durationSeconds > 0f)
            assertTrue("${p.name} title must not be blank", p.title.isNotBlank())
            assertTrue("${p.name} subtitle must not be blank", p.subtitle.isNotBlank())
            assertTrue("${p.name} emoji must not be blank", p.emoji.isNotBlank())
        }
        val emojis = PowerUpType.entries.map { it.emoji }
        assertEquals("Duplicate power-up emojis", emojis.size, emojis.toSet().size)
    }

    @Test fun cartoonHealthStatesHavePositiveHits() {
        for (s in CartoonHealthState.entries) {
            assertTrue("${s.name} hitsRemaining must be positive", s.hitsRemaining > 0)
            assertTrue("${s.name} displayName must not be blank", s.displayName.isNotBlank())
        }
        assertEquals(3, CartoonHealthState.entries.size)
    }

    @Test fun platformKindsHaveNonBlankLabels() {
        for (pk in PlatformKind.entries) {
            assertTrue("${pk.name} studioLabel must not be blank", pk.studioLabel.isNotBlank())
        }
        assertEquals(PlatformKind.entries.size, PlatformKind.entries.map { it.studioLabel }.toSet().size)
    }

    @Test fun enemyKindsHaveSixMinionsAndSixBosses() {
        val minions = EnemyKind.entries.filter { !it.isBoss }
        val bosses = EnemyKind.entries.filter { it.isBoss }
        assertEquals(6, minions.size)
        assertEquals(6, bosses.size)
        for (e in EnemyKind.entries) {
            assertTrue("${e.name} title must not be blank", e.title.isNotBlank())
        }
    }
}
