package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import org.junit.Assert.*
import org.junit.Test

class TransformChangeGateTest {
    @Test fun staticTransformsOnlySubmitOnceAndNewInstanceSubmits() {
        val a=TransformChangeGate()
        assertTrue(a.changed(0f,0f,0f,0f,1f,1f,90f))
        repeat(120) { assertFalse(a.changed(0f,0f,0f,0f,1f,1f,90f)) }
        assertTrue(TransformChangeGate().changed(0f,0f,0f,0f,1f,1f,90f))
    }
    @Test fun exactSmallMovementAndAllShapeParametersInvalidate() {
        val a=TransformChangeGate()
        var p=floatArrayOf(1f,2f,3f,4f,5f,6f,7f)
        fun update()=a.changed(p[0],p[1],p[2],p[3],p[4],p[5],p[6])
        assertTrue(update())
        for(i in p.indices) { p[i]+=0.0001f;assertTrue(update());assertFalse(update()) }
    }
}
