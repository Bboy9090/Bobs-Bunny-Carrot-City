package com.bluephoenixstudios.bobsbunnycarrotcity.model

import org.junit.Assert.*
import org.junit.Test

class BobLodResolverTest {

    private val gib = 1024L * 1024L * 1024L

    @Test fun autoQualitySelectsLodFromRamBudget() {
        assertEquals(BobLod.LOW, resolveBobLod(BobGraphicsQuality.AUTO, 2L * gib, false))
        assertEquals(BobLod.LOW, resolveBobLod(BobGraphicsQuality.AUTO, 3L * gib, false))
        assertEquals(BobLod.MEDIUM, resolveBobLod(BobGraphicsQuality.AUTO, 4L * gib, false))
        assertEquals(BobLod.MEDIUM, resolveBobLod(BobGraphicsQuality.AUTO, 5L * gib, false))
        assertEquals(BobLod.HIGH, resolveBobLod(BobGraphicsQuality.AUTO, 6L * gib, false))
        assertEquals(BobLod.HIGH, resolveBobLod(BobGraphicsQuality.AUTO, 8L * gib, false))
    }

    @Test fun lowRamForcesLowRegardlessOfTotalRam() {
        assertEquals(BobLod.LOW, resolveBobLod(BobGraphicsQuality.AUTO, 8L * gib, true))
        assertEquals(BobLod.LOW, resolveBobLod(BobGraphicsQuality.HIGH, 8L * gib, true))
        assertEquals(BobLod.LOW, resolveBobLod(BobGraphicsQuality.MEDIUM, 8L * gib, true))
    }

    @Test fun zeroAndNegativeRamDefaultToLow() {
        assertEquals(BobLod.LOW, resolveBobLod(BobGraphicsQuality.AUTO, 0L, false))
        assertEquals(BobLod.LOW, resolveBobLod(BobGraphicsQuality.AUTO, -1L, false))
        assertEquals(BobLod.LOW, resolveBobLod(BobGraphicsQuality.HIGH, 0L, false))
    }

    @Test fun explicitQualityCannotExceedRamCeiling() {
        assertEquals(BobLod.LOW, resolveBobLod(BobGraphicsQuality.HIGH, 2L * gib, false))
        assertEquals(BobLod.MEDIUM, resolveBobLod(BobGraphicsQuality.HIGH, 5L * gib, false))
        assertEquals(BobLod.HIGH, resolveBobLod(BobGraphicsQuality.HIGH, 8L * gib, false))
    }

    @Test fun explicitQualityCanDropBelowCeiling() {
        assertEquals(BobLod.LOW, resolveBobLod(BobGraphicsQuality.LOW, 8L * gib, false))
        assertEquals(BobLod.MEDIUM, resolveBobLod(BobGraphicsQuality.MEDIUM, 8L * gib, false))
    }

    @Test fun ramBoundaryExactlyAt4GibAndExactlyAt6Gib() {
        assertEquals(BobLod.MEDIUM, resolveBobLod(BobGraphicsQuality.AUTO, 4L * gib, false))
        assertEquals(BobLod.LOW, resolveBobLod(BobGraphicsQuality.AUTO, 4L * gib - 1, false))
        assertEquals(BobLod.HIGH, resolveBobLod(BobGraphicsQuality.AUTO, 6L * gib, false))
        assertEquals(BobLod.MEDIUM, resolveBobLod(BobGraphicsQuality.AUTO, 6L * gib - 1, false))
    }

    @Test fun bobSkinModelPathInsertsLodSuffix() {
        assertEquals("models/characters/bobs_bunny_classic.glb", BobSkin.CLASSIC.modelPath(BobLod.HIGH))
        assertEquals("models/characters/bobs_bunny_classic_lod1.glb", BobSkin.CLASSIC.modelPath(BobLod.MEDIUM))
        assertEquals("models/characters/bobs_bunny_classic_lod2.glb", BobSkin.CLASSIC.modelPath(BobLod.LOW))
        assertEquals("models/characters/bobs_bunny_adventure.glb", BobSkin.ADVENTURE.modelPath(BobLod.HIGH))
        assertEquals("models/characters/bobs_bunny_adventure_lod1.glb", BobSkin.ADVENTURE.modelPath(BobLod.MEDIUM))
        assertEquals("models/characters/bobs_bunny_adventure_lod2.glb", BobSkin.ADVENTURE.modelPath(BobLod.LOW))
    }

    @Test fun bobSkinFromSavedValueHandlesNullInvalidAndValid() {
        assertEquals(BobSkin.CLASSIC, BobSkin.fromSavedValue(null))
        assertEquals(BobSkin.CLASSIC, BobSkin.fromSavedValue(""))
        assertEquals(BobSkin.CLASSIC, BobSkin.fromSavedValue("NONEXISTENT"))
        assertEquals(BobSkin.CLASSIC, BobSkin.fromSavedValue("CLASSIC"))
        assertEquals(BobSkin.ADVENTURE, BobSkin.fromSavedValue("ADVENTURE"))
    }

    @Test fun bobGraphicsQualityFromSavedValueHandlesNullInvalidAndValid() {
        assertEquals(BobGraphicsQuality.AUTO, BobGraphicsQuality.fromSavedValue(null))
        assertEquals(BobGraphicsQuality.AUTO, BobGraphicsQuality.fromSavedValue(""))
        assertEquals(BobGraphicsQuality.AUTO, BobGraphicsQuality.fromSavedValue("ULTRA"))
        assertEquals(BobGraphicsQuality.AUTO, BobGraphicsQuality.fromSavedValue("AUTO"))
        assertEquals(BobGraphicsQuality.HIGH, BobGraphicsQuality.fromSavedValue("HIGH"))
        assertEquals(BobGraphicsQuality.MEDIUM, BobGraphicsQuality.fromSavedValue("MEDIUM"))
        assertEquals(BobGraphicsQuality.LOW, BobGraphicsQuality.fromSavedValue("LOW"))
    }

    @Test fun bobLodSuffixAndDisplayNameAreConsistent() {
        assertEquals("", BobLod.HIGH.suffix)
        assertEquals("_lod1", BobLod.MEDIUM.suffix)
        assertEquals("_lod2", BobLod.LOW.suffix)
        assertEquals(3, BobLod.entries.size)
        assertEquals(BobLod.entries.size, BobLod.entries.map { it.suffix }.toSet().size)
    }

    @Test fun graphicsQualityMapsToExpectedLod() {
        assertNull(BobGraphicsQuality.AUTO.requestedLod)
        assertEquals(BobLod.HIGH, BobGraphicsQuality.HIGH.requestedLod)
        assertEquals(BobLod.MEDIUM, BobGraphicsQuality.MEDIUM.requestedLod)
        assertEquals(BobLod.LOW, BobGraphicsQuality.LOW.requestedLod)
    }
}
