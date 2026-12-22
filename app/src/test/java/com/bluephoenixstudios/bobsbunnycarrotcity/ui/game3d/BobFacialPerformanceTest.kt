package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import org.junit.Assert.*
import org.junit.Test

class BobFacialPerformanceTest {
    @Test fun exactNamedContractDoesNotDependOnOrdinal() {
        val names = listOf("Determined","Angry","Smile","Surprise","Smirk","Frown")
        assertTrue(isBobFaceContract(names,6))
        assertFalse(isBobFaceContract(names.dropLast(1),5))
        assertFalse(isBobFaceContract(names.dropLast(1)+"Smile",6))
        assertFalse(isBobFaceContract(names,5))
        assertFalse(isBobFaceContract(listOf("blink","snarl","roar","pain","focus","extra"),6))
    }
    @Test fun everyApprovedExpressionHasAnActualStateAndNeutralIsPreserved() {
        val clips = listOf("idle","run","jump","fall","attack_1","heavy_strike","dodge","defeat","victory","hit_stagger","ability_cast","parry")
        assertTrue(bobFaceNames.all { name -> clips.any { bobFaceWeight(it,name)>0f } })
        assertTrue(bobFaceNames.all { bobFaceWeight("idle",it)==0f })
        for(clip in clips) {
            val weights = bobFaceNames.map { bobFaceWeight(clip,it) }
            assertTrue(weights.all { it in 0f..1f })
            assertTrue(weights.sum()<=1f)
        }
        assertEquals(.55f,bobFaceWeight("heavy_strike","Angry"),.0001f)
        assertEquals(.7f,bobFaceWeight("victory","Smile"),.0001f)
    }
    @Test fun smoothedFaceRecoversRatherThanStickingToOldAction() {
        val first=smoothFaceWeight(0f,.6f,1f/60f)
        assertTrue(first>0f && first<.6f)
        val next=smoothFaceWeight(first,.6f,1f/60f)
        assertTrue(next>first && next<.6f)
        assertTrue(smoothFaceWeight(next,0f,.1f)<next)
        assertEquals(next,smoothFaceWeight(next,0f,Float.NaN),0f)
    }
}
