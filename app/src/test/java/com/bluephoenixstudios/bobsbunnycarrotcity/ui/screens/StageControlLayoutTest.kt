package com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens

import org.junit.Assert.*
import org.junit.Test

class StageControlLayoutTest {
    @Test fun narrowAndWideControlsKeepRealHitboxAndClusterSpacing() {
        for (width in listOf(180f,280f,300f,312f,320f,360f,396f,600f,1000f)) {
            val m=stageControlLayout(width)
            assertTrue(m.buttonDp in 48f..58f)
            val needed = if (m.stack) 3*m.buttonDp+2*m.gapDp else 6*m.buttonDp+4*m.gapDp+8
            assertTrue("Controls overflow at $width: $needed", needed<=width+.001f)
        }
        assertTrue(stageControlLayout(300f).stack)
        assertFalse(stageControlLayout(360f).stack)
        assertEquals(58f,stageControlLayout(600f).buttonDp,0f)
    }
}
