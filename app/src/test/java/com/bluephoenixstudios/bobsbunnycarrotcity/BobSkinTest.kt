package com.bluephoenixstudios.bobsbunnycarrotcity

import com.bluephoenixstudios.bobsbunnycarrotcity.data.PlayerProfileState
import com.bluephoenixstudios.bobsbunnycarrotcity.model.BobSkin
import com.bluephoenixstudios.bobsbunnycarrotcity.model.BobLod
import com.bluephoenixstudios.bobsbunnycarrotcity.model.BobGraphicsQuality
import com.bluephoenixstudios.bobsbunnycarrotcity.model.resolveBobLod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class BobSkinTest {
    @Test fun oldAndUnknownSaveValuesDefaultToClassic() {
        assertEquals(BobSkin.CLASSIC, BobSkin.fromSavedValue(null))
        assertEquals(BobSkin.CLASSIC, BobSkin.fromSavedValue("unknown"))
    }
    @Test fun stableVariantNamesAndDistinctPaths() {
        BobSkin.entries.forEach { assertEquals(it, BobSkin.fromSavedValue(it.name)) }
        assertNotEquals(BobSkin.CLASSIC.modelPath, BobSkin.ADVENTURE.modelPath)
    }
    @Test fun changingSkinOnlyChangesCosmeticField() {
        val start = PlayerProfileState(totalCarrots = 412, goldenShards = 7)
        val updated = start.copy(bobSkin = BobSkin.ADVENTURE)
        assertEquals(start, updated.copy(bobSkin = start.bobSkin))
    }

    @Test fun sixDistinctLodPathsAreStable() {
        val paths = BobSkin.entries.flatMap { skin -> BobLod.entries.map { skin.modelPath(it) } }
        assertEquals(6, paths.toSet().size)
        assertEquals("models/characters/bobs_bunny_classic_lod2.glb", BobSkin.CLASSIC.modelPath(BobLod.LOW))
        assertEquals("models/characters/bobs_bunny_adventure_lod1.glb", BobSkin.ADVENTURE.modelPath(BobLod.MEDIUM))
        assertEquals(BobSkin.ADVENTURE.modelPath, BobSkin.ADVENTURE.modelPath(BobLod.HIGH))
    }

    @Test fun ramBudgetAndPreferenceChooseActualLod() {
        val gib = 1024L * 1024L * 1024L
        assertEquals(BobLod.LOW, resolveBobLod(BobGraphicsQuality.AUTO, 3L * gib, false))
        assertEquals(BobLod.MEDIUM, resolveBobLod(BobGraphicsQuality.AUTO, 4L * gib, false))
        assertEquals(BobLod.HIGH, resolveBobLod(BobGraphicsQuality.AUTO, 6L * gib, false))
        assertEquals(BobLod.LOW, resolveBobLod(BobGraphicsQuality.HIGH, 8L * gib, true))
        assertEquals(BobLod.MEDIUM, resolveBobLod(BobGraphicsQuality.HIGH, 4L * gib, false))
        assertEquals(BobLod.LOW, resolveBobLod(BobGraphicsQuality.LOW, 8L * gib, false))
        assertEquals(BobLod.LOW, resolveBobLod(BobGraphicsQuality.AUTO, 0L, false))
        assertEquals(BobGraphicsQuality.AUTO, BobGraphicsQuality.fromSavedValue("future"))
    }
}
