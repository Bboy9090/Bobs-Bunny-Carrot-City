package com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens

import org.junit.Assert.*
import org.junit.Test

class StageInputArbiterTest {
    @Test fun overlappingTouchAndKeyboardReleaseIndependently() {
        val a=StageInputArbiter()
        assertTrue(a.update(StageInputSource.KEYBOARD,StageInput.LEFT,true))
        assertFalse(a.update(StageInputSource.TOUCH,StageInput.LEFT,true))
        a.update(StageInputSource.KEYBOARD,StageInput.LEFT,false)
        assertTrue(a.active(StageInput.LEFT))
        a.update(StageInputSource.TOUCH,StageInput.LEFT,false)
        assertFalse(a.active(StageInput.LEFT))
    }

    @Test fun jumpAndSpecialFireOnAggregateRisingEdgeOnly() {
        val a=StageInputArbiter()
        for(action in listOf(StageInput.JUMP,StageInput.SPECIAL,StageInput.DRONE)) {
            assertTrue(a.update(StageInputSource.TOUCH,action,true))
            assertFalse(a.update(StageInputSource.TOUCH,action,true))
            assertFalse(a.update(StageInputSource.KEYBOARD,action,true))
            a.update(StageInputSource.TOUCH,action,false)
            assertTrue(a.active(action))
            a.update(StageInputSource.KEYBOARD,action,false)
            assertTrue(a.update(StageInputSource.KEYBOARD,action,true))
            a.update(StageInputSource.KEYBOARD,action,false)
        }
    }

    @Test fun lifecycleClearsEverySourceAndAction() {
        val a=StageInputArbiter()
        for(action in StageInput.entries) {
            a.update(StageInputSource.TOUCH,action,true)
            a.update(StageInputSource.KEYBOARD,action,true)
        }
        a.clear()
        assertTrue(StageInput.entries.none(a::active))
        assertFalse(a.update(StageInputSource.TOUCH,StageInput.JUMP,false))
        assertTrue(a.update(StageInputSource.TOUCH,StageInput.JUMP,true))
    }
}
