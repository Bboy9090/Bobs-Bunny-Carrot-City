package com.bluephoenixstudios.bobsbunnycarrotcity.game

import org.junit.Assert.*
import org.junit.Test

class CityWorldCollisionTest {
    @Test fun stopsAtWallAndKeepsTangentialMovement() {
        val (x,z)=CityWorldCollision.slide(2.99f,6f,3.4f,6.3f,0f)
        assertEquals(2.99f,x,0f);assertEquals(6.3f,z,0f)
        assertFalse(CityWorldCollision.blocks(x,z))
        assertTrue(CityWorldCollision.blocks(6f,6f))
    }
    @Test fun cameraRayDoesNotEnterTower() {
        val t=CityWorldCollision.Point(6f,1.2f,2f)
        val desired=CityWorldCollision.Point(6f,5.6f,10f)
        val e=CityWorldCollision.cameraEye(t,desired)
        assertFalse(CityWorldCollision.blocks(e.x,e.z,e.y))
        assertNotEquals(desired,e)
    }
    @Test fun unoccludedCameraKeepsDesiredPose() {
        val t=CityWorldCollision.Point(0f,1.2f,2f)
        val e=CityWorldCollision.Point(0f,5.6f,10f)
        assertEquals(e,CityWorldCollision.cameraEye(t,e))
    }
}
