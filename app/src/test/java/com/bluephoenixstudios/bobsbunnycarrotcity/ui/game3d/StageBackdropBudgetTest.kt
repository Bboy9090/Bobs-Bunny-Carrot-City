package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class StageBackdropBudgetTest {
    private data class Stats(val bytes:Int,val primitives:Int,val vertices:Int)
    private fun inspect(detailed:Boolean):Stats {
        val b=FilamentProceduralGlb.createStageBackdropGlb(detailed).order(ByteOrder.LITTLE_ENDIAN)
        val size=b.remaining()
        assertEquals(0x46546C67,b.int)
        assertEquals(2,b.int)
        assertEquals(size,b.int)
        val n=b.int
        assertEquals(0x4E4F534A,b.int)
        val json=ByteArray(n);b.get(json)
        val s=json.toString(Charsets.UTF_8)
        assertFalse(s.contains("NaN"));assertFalse(s.contains("Infinity"))
        val bin=b.int;assertEquals(0x004E4942,b.int);assertEquals(bin,b.remaining())
        val primitives=Regex(""""POSITION"""").findAll(s).count()
        val vertices=Regex(""""count":(\d+),"type":"VEC3"""").findAll(s)
            .sumOf{it.groupValues[1].toInt()}/2
        return Stats(size,primitives,vertices)
    }
    @Test fun detailedBackdropAddsGeometryWithoutAddingDrawGroups() {
        val low=inspect(false);val detailed=inspect(true)
        assertEquals(7,low.primitives)
        assertEquals(low.primitives,detailed.primitives)
        assertTrue(low.vertices>0)
        assertTrue(detailed.vertices>low.vertices)
        assertTrue(detailed.bytes>low.bytes)
        assertTrue(detailed.vertices<20000)
        assertTrue(detailed.bytes<1024*1024)
        println("Backdrop GLB budget: low=$low detailed=$detailed")
    }
}
