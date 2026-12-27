package com.bluephoenixstudios.bobsbunnycarrotcity.ui.screens

import org.junit.Assert.*
import org.junit.Test

class VirtualJoystickTest {

    private val radius = 100f

    @Test fun deadZoneReturnsIdle() {
        val out = resolveJoystickOutput(5f, 5f, radius)
        assertFalse(out.left)
        assertFalse(out.right)
        assertFalse(out.burrow)
    }

    @Test fun dragRightActivatesRight() {
        val out = resolveJoystickOutput(60f, 0f, radius)
        assertTrue(out.right)
        assertFalse(out.left)
        assertFalse(out.burrow)
    }

    @Test fun dragLeftActivatesLeft() {
        val out = resolveJoystickOutput(-60f, 0f, radius)
        assertTrue(out.left)
        assertFalse(out.right)
        assertFalse(out.burrow)
    }

    @Test fun dragDownActivatesBurrow() {
        val out = resolveJoystickOutput(0f, 60f, radius)
        assertTrue(out.burrow)
        assertFalse(out.left)
        assertFalse(out.right)
    }

    @Test fun dragUpActivatesNothing() {
        val out = resolveJoystickOutput(0f, -60f, radius)
        assertFalse(out.left)
        assertFalse(out.right)
        assertFalse(out.burrow)
    }

    @Test fun diagonalDownRightActivatesRightAndBurrow() {
        val out = resolveJoystickOutput(50f, 50f, radius)
        assertTrue(out.right)
        assertTrue(out.burrow)
        assertFalse(out.left)
    }

    @Test fun diagonalDownLeftActivatesLeftAndBurrow() {
        val out = resolveJoystickOutput(-50f, 50f, radius)
        assertTrue(out.left)
        assertTrue(out.burrow)
        assertFalse(out.right)
    }

    @Test fun exactDeadZoneBoundaryReturnsIdle() {
        val out = resolveJoystickOutput(17f, 0f, radius)
        assertFalse(out.left)
        assertFalse(out.right)
        assertFalse(out.burrow)
    }

    @Test fun justOutsideDeadZoneActivates() {
        val out = resolveJoystickOutput(19f, 0f, radius)
        assertTrue(out.right)
    }

    @Test fun zeroInputReturnsIdle() {
        val out = resolveJoystickOutput(0f, 0f, radius)
        assertFalse(out.left)
        assertFalse(out.right)
        assertFalse(out.burrow)
    }
}
