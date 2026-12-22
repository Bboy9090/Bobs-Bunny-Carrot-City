package com.bluephoenixstudios.bobsbunnycarrotcity.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class EffectMixTest {
    @Test fun currentVoiceMixRespondsToSliderAndFocusDucking() {
        assertEquals(.6f,effectiveSfxGain(.75f,.8f,1f),.0001f)
        assertEquals(.15f,effectiveSfxGain(.75f,.8f,.25f),.0001f)
        assertEquals(.2f,effectiveSfxGain(.25f,.8f,1f),.0001f)
        assertEquals(0f,effectiveSfxGain(Float.NaN,.8f,1f),0f)
        assertEquals(0f,effectiveSfxGain(.5f,.8f,Float.NaN),0f)
        assertEquals(1f,effectiveSfxGain(4f,2f,2f),0f)
    }
}
