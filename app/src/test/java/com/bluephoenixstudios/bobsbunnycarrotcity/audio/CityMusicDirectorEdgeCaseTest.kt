package com.bluephoenixstudios.bobsbunnycarrotcity.audio

import org.junit.Assert.*
import org.junit.Test

class CityMusicDirectorEdgeCaseTest {

    @Test fun exactThresholdTriggersThreatTransition() {
        val d = CityMusicDirector()
        assertNull(d.step(true, 1.19f))
        assertFalse(d.battle)
        assertEquals(MusicScene.CHASE, d.step(true, 0.01f))
        assertTrue(d.battle)
    }

    @Test fun justBelowThresholdDoesNotTrigger() {
        val d = CityMusicDirector()
        assertNull(d.step(true, 1.19f))
        assertFalse(d.battle)
    }

    @Test fun exactSafeThresholdReturnsToCity() {
        val d = CityMusicDirector()
        d.step(true, 1.2f)
        assertTrue(d.battle)
        assertNull(d.step(false, 4.99f))
        assertTrue(d.battle)
        assertEquals(MusicScene.CITY, d.step(false, 0.01f))
        assertFalse(d.battle)
    }

    @Test fun repeatedTransitionsAlternateChaseCityCorrectly() {
        val d = CityMusicDirector()
        assertEquals(MusicScene.CHASE, d.step(true, 1.2f))
        assertEquals(MusicScene.CITY, d.step(false, 5f))
        assertEquals(MusicScene.CHASE, d.step(true, 1.2f))
        assertEquals(MusicScene.CITY, d.step(false, 5f))
    }

    @Test fun zeroDtDoesNotAdvanceState() {
        val d = CityMusicDirector()
        assertNull(d.step(true, 0f))
        assertNull(d.step(true, 0f))
        assertFalse(d.battle)
    }

    @Test fun negativeDtDoesNotAdvanceState() {
        val d = CityMusicDirector()
        assertNull(d.step(true, -1f))
        assertFalse(d.battle)
    }

    @Test fun singleLargeThreatStepTriggers() {
        val d = CityMusicDirector()
        assertEquals(MusicScene.CHASE, d.step(true, 100f))
        assertTrue(d.battle)
    }

    @Test fun singleLargeSafeStepReturnsFromBattle() {
        val d = CityMusicDirector()
        d.step(true, 1.2f)
        assertEquals(MusicScene.CITY, d.step(false, 100f))
        assertFalse(d.battle)
    }

    @Test fun threatResetsSafeAccumulator() {
        val d = CityMusicDirector()
        d.step(true, 1.2f)
        assertTrue(d.battle)
        d.step(false, 4.5f)
        d.step(true, 0.1f)
        d.step(false, 4.5f)
        assertTrue("Safe timer should have reset after threat blip", d.battle)
    }

    @Test fun strideCueConstructorRejectsNonPositiveStride() {
        try {
            StrideCue(0f, 0.5f)
            fail("Expected IllegalArgumentException for zero stride")
        } catch (_: IllegalArgumentException) {}
        try {
            StrideCue(-1f, 0.5f)
            fail("Expected IllegalArgumentException for negative stride")
        } catch (_: IllegalArgumentException) {}
    }

    @Test fun strideCueConstructorRejectsNonPositiveMaxStep() {
        try {
            StrideCue(1f, 0f)
            fail("Expected IllegalArgumentException for zero maxStep")
        } catch (_: IllegalArgumentException) {}
        try {
            StrideCue(1f, -1f)
            fail("Expected IllegalArgumentException for negative maxStep")
        } catch (_: IllegalArgumentException) {}
    }

    @Test fun strideCueTriggersAtExactStrideBoundary() {
        val cue = StrideCue(1f, 0.5f)
        assertFalse(cue.update(true, 0.49f))
        assertFalse(cue.update(true, 0.49f))
        assertTrue(cue.update(true, 0.02f))
    }

    @Test fun strideCueTriggersMultipleTimesOnLongWalk() {
        val cue = StrideCue(1f, 0.5f)
        var triggers = 0
        repeat(20) {
            if (cue.update(true, 0.3f)) triggers++
        }
        assertTrue("Should trigger multiple footsteps on 6m walk", triggers >= 2)
    }

    @Test fun strideCueResetsOnAirborne() {
        val cue = StrideCue(1f, 0.5f)
        cue.update(true, 0.49f)
        cue.update(false, 0.5f)
        assertFalse(cue.update(true, 0.49f))
        assertFalse(cue.update(true, 0.49f))
        assertTrue(cue.update(true, 0.02f))
    }

    @Test fun strideCueRejectsStepsExceedingMaxStep() {
        val cue = StrideCue(1f, 0.5f)
        cue.update(true, 0.4f)
        assertFalse(cue.update(true, 0.6f))
        assertFalse(cue.update(true, 0.4f))
        assertFalse(cue.update(true, 0.4f))
        assertTrue("Accumulator should have reset after maxStep exceeded", cue.update(true, 0.2f))
    }
}
