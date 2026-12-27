package com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens

import org.junit.Assert.*
import org.junit.Test

class StageControlLayoutTest {
    @Test fun narrowAndWideControlsKeepRealHitboxAndClusterSpacing() {
        for (width in listOf(180f,280f,300f,312f,320f,360f,396f,600f,1000f)) {
            val m=stageControlLayout(width)
            assertTrue(m.buttonDp in 48f..58f)
            // joystick ~2.2×button (clamped 96–140) + 3 action buttons + 2 action gaps + cluster gap
            val joystick = (m.buttonDp * 2.2f).coerceIn(96f, 140f)
            val needed = if (m.stack) 3*m.buttonDp+2*m.gapDp else joystick+3*m.buttonDp+2*m.gapDp+8
            assertTrue("Controls overflow at $width: $needed", needed<=width+.001f)
        }
        assertTrue(stageControlLayout(280f).stack)
        assertFalse(stageControlLayout(396f).stack)
        assertEquals(58f,stageControlLayout(600f).buttonDp,0f)
    }
}
