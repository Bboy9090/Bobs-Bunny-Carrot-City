package com.bluephoenixstudios.bobsbunnycarrotcity.audio

import org.junit.Assert.*
import org.junit.Test

class ScoreFadeCurveTest {
    @Test fun clampedSmoothFadeStartsEndsAndReversesAtCurrentGain() {
        assertEquals(1f,ScoreFadeCurve.gain(1f,0f,-1f),0f)
        assertEquals(0f,ScoreFadeCurve.gain(1f,0f,2f),0f)
        assertEquals(.5f,ScoreFadeCurve.gain(1f,0f,.5f),.00001f)
        val interrupted=ScoreFadeCurve.gain(1f,0f,.3f)
        assertEquals(interrupted,ScoreFadeCurve.gain(interrupted,1f,0f),0f)
        assertEquals(1f,ScoreFadeCurve.gain(interrupted,1f,1f),0f)
        assertEquals(interrupted,ScoreFadeCurve.gain(interrupted,1f,Float.NaN),0f)
        var p=1f
        for(i in 0..100){
            val next=ScoreFadeCurve.gain(1f,0f,i/100f)
            assertTrue(next<=p);p=next
        }
    }
}
