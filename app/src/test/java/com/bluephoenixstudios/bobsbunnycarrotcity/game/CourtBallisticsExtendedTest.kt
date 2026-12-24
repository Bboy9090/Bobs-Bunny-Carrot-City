package com.bluephoenixstudios.bobsbunnycarrotcity.game

import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Test

class CourtBallisticsExtendedTest {

    @Test fun arcBoostClampedAbove1Point3HasSameEffectAsExactly1Point3() {
        val clamped = courtShotArc(5f, 1f, 0f, 12.5f, 3.05f, 0f, 1.3f)
        val over = courtShotArc(5f, 1f, 0f, 12.5f, 3.05f, 0f, 2f)
        assertEquals(clamped.duration, over.duration, 0.0001f)
        assertEquals(clamped.vx, over.vx, 0.0001f)
        assertEquals(clamped.vy, over.vy, 0.0001f)
        assertEquals(clamped.vz, over.vz, 0.0001f)
    }

    @Test fun arcBoostBelow1HasSameEffectAsExactly1() {
        val base = courtShotArc(5f, 1f, 0f, 12.5f, 3.05f, 0f, 1f)
        val under = courtShotArc(5f, 1f, 0f, 12.5f, 3.05f, 0f, 0.5f)
        assertEquals(base.duration, under.duration, 0.0001f)
        assertEquals(base.vx, under.vx, 0.0001f)
    }

    @Test fun shotDirectlyUnderHoopStillProducesValidArc() {
        val arc = courtShotArc(12.5f, 1f, 0f, 12.5f, 3.05f, 0f, 1f)
        assertTrue("Duration must be positive", arc.duration > 0f)
        assertEquals(0f, arc.vx, 0.001f)
        assertEquals(0f, arc.vz, 0.001f)
        val landY = 1f + arc.vy * arc.duration - 0.5f * COURT_GRAVITY * arc.duration * arc.duration
        assertEquals(3.05f, landY, 0.01f)
    }

    @Test fun shotFromNegativeXReachesHoop() {
        val arc = courtShotArc(-5f, 0.5f, 2f, 12.5f, 3.05f, 0f, 1f)
        val t = arc.duration
        val landX = -5f + arc.vx * t
        val landY = 0.5f + arc.vy * t - 0.5f * COURT_GRAVITY * t * t
        val landZ = 2f + arc.vz * t
        assertEquals(12.5f, landX, 0.01f)
        assertEquals(3.05f, landY, 0.01f)
        assertEquals(0f, landZ, 0.01f)
    }

    @Test fun shotFromLargeZOffsetLandsAtHoop() {
        val arc = courtShotArc(10f, 1f, 6f, 12.5f, 3.05f, 0f, 1.15f)
        val t = arc.duration
        val landZ = 6f + arc.vz * t
        assertEquals(0f, landZ, 0.01f)
    }

    @Test fun allShotsDescendAtRim() {
        for (x in listOf(-10f, 0f, 5f, 11f, 12.5f, 15f)) {
            for (boost in listOf(1f, 1.15f, 1.3f)) {
                val arc = courtShotArc(x, 1f, 0f, 12.5f, 3.05f, 0f, boost)
                val vyAtRim = arc.vy - COURT_GRAVITY * arc.duration
                assertTrue("Shot from x=$x boost=$boost must descend at rim (vy=$vyAtRim)",
                    vyAtRim < 0f)
            }
        }
    }

    @Test fun higherArcBoostIncreasesFlightTime() {
        val low = courtShotArc(5f, 1f, 0f, 12.5f, 3.05f, 0f, 1f)
        val mid = courtShotArc(5f, 1f, 0f, 12.5f, 3.05f, 0f, 1.15f)
        val high = courtShotArc(5f, 1f, 0f, 12.5f, 3.05f, 0f, 1.3f)
        assertTrue(mid.duration > low.duration)
        assertTrue(high.duration > mid.duration)
    }

    @Test fun shotDurationIsAlwaysPositive() {
        for (x in listOf(-13f, 0f, 12.5f, 15f)) {
            for (z in listOf(-5f, 0f, 5f)) {
                val arc = courtShotArc(x, 0.5f, z, 12.5f, 3.05f, 0f, 1f)
                assertTrue("Duration must be positive for x=$x z=$z", arc.duration > 0f)
            }
        }
    }

    @Test fun courtGravityConstantIsStandard() {
        assertEquals(9.8f, COURT_GRAVITY, 0f)
    }

    @Test fun shotArcDataClassEquality() {
        val a = ShotArc(1f, 2f, 3f, 4f)
        val b = ShotArc(1f, 2f, 3f, 4f)
        assertEquals(a, b)
        assertNotEquals(a, ShotArc(1.1f, 2f, 3f, 4f))
    }
}
