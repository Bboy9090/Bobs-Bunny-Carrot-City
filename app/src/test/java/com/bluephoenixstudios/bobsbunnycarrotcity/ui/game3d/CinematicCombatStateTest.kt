package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteOrder

class CinematicCombatStateTest {
    @Test fun impactRequiresActualHealthLossAndExpiresEvenOnDefeat() {
        val tracker=CinematicCombatState.ImpactTracker()
        tracker.observe(100,0f,3f,1f,-2f)
        assertNull(tracker.sample(.1f))
        tracker.observe(100,.2f,4f,1f,-2f)
        assertNull(tracker.sample(.2f))
        tracker.observe(76,.3f,4f,1.3f,-2f)
        val pulse=checkNotNull(tracker.sample(.39f))
        assertEquals(4f,pulse.x,0f);assertEquals(1.3f,pulse.y,0f)
        assertTrue(pulse.scale>1f)
        tracker.observe(0,.45f,5f,1.4f,-3f)
        assertNotNull(tracker.sample(.5f))
        tracker.observe(0,1f,5f,1.4f,-3f)
        assertNull(tracker.sample(1f))
        tracker.reset(100);assertNull(tracker.sample(1f))
    }

    @Test fun cameraLeadIsBoundedFrameRateIndependentAndReturnsToCenter() {
        val a=CinematicCombatState.CameraLead()
        val b=CinematicCombatState.CameraLead()
        repeat(60){a.update(6f,6f,1f/60)}
        repeat(10){b.update(6f,6f,.1f)}
        assertEquals(a.x,b.x,.0001f);assertEquals(a.z,b.z,.0001f)
        assertTrue(kotlin.math.hypot(a.x,a.z)<=.6001f)
        repeat(10){a.update(0f,0f,.1f)}
        assertTrue(kotlin.math.hypot(a.x,a.z)<.001f)
        a.reset();assertEquals(0f,a.x,0f)
    }

    @Test fun impactMeshFitsBudgetAndUsesTwoMaterialBatches() {
        val b=FilamentProceduralGlb.createCombatImpactGlb().order(ByteOrder.LITTLE_ENDIAN)
        val size=b.remaining()
        assertTrue(size in 1..65536)
        assertEquals(0x46546C67,b.int);assertEquals(2,b.int);assertEquals(size,b.int)
        val n=b.int;assertEquals(0x4E4F534A,b.int)
        val raw=ByteArray(n);b.get(raw)
        val json=raw.toString(Charsets.UTF_8)
        assertEquals(2,Regex("POSITION").findAll(json).count())
        assertTrue(json.contains("impact_gold")&&json.contains("impact_core"))
        assertFalse(json.contains("NaN"));assertFalse(json.contains("Infinity"))
        val bin=b.int;assertEquals(0x004E4942,b.int);assertEquals(bin,b.remaining())
    }
}
