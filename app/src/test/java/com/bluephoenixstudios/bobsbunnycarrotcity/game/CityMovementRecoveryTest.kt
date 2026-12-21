package com.bluephoenixstudios.bobsbunnycarrotcity.game

import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.stageWorldY
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class CityMovementRecoveryTest {
    @Test fun diagonalDoesNotExceedCardinalSpeed() {
        val a=CarrotCityHubEngine(); val b=CarrotCityHubEngine()
        a.inputMoveX=1f
        b.inputMoveX=1f; b.inputMoveZ=1f
        a.step(1f/60f); b.step(1f/60f)
        assertEquals(8.4f,hypot(a.playerVx,a.playerVz),.001f)
        assertEquals(hypot(a.playerVx,a.playerVz),hypot(b.playerVx,b.playerVz),.001f)
    }

    @Test fun cameraYawRotatesDirection() {
        val city=CarrotCityHubEngine()
        city.rotateCamera(90f); city.inputMoveZ=-1f
        city.step(1f/60f)
        assertEquals(8.4f,city.playerVx,.001f)
        assertEquals(0f,city.playerVz,.001f)
    }

    @Test fun whiffAndReadyAssistDoNotAwardDamageOrEnergy() {
        val city=CarrotCityHubEngine()
        city.playerX=-24f;city.playerZ=-18f
        val energy=city.combat.teamworkEnergy
        val hp=city.enemies.map { it.hp }
        assertNull(city.nearestCombatTarget())
        assertEquals(0,city.triggerComboAttack().damageDealt)
        assertTrue(city.statusBanner.contains("Out of range"))
        assertFalse(city.triggerPartnerAssist())
        assertEquals(energy,city.combat.teamworkEnergy,0f)
        assertEquals(hp,city.enemies.map { it.hp })
    }

    @Test fun validComboTargetsRealEnemyAndAppliesDamage() {
        val city=CarrotCityHubEngine();val enemy=city.enemies.first()
        city.playerX=enemy.x-1f;city.playerZ=enemy.z
        assertSame(enemy,city.nearestCombatTarget())
        val hp=enemy.hp; val hit=city.triggerComboAttack()
        assertTrue(hit.accepted);assertTrue(hit.damageDealt>0)
        assertEquals((hp-hit.damageDealt).coerceAtLeast(0),enemy.hp)
        assertEquals(90f,city.facingYawDeg,.001f)
    }

    @Test fun airborneSwitchRetainsBothActorsPositions() {
        val city=CarrotCityHubEngine()
        city.playerY=2f;city.isGrounded=false;city.playerVy=5f
        city.partnerY=0f
        city.switchActiveControl()
        assertEquals(0f,city.playerY,0f)
        assertEquals(2f,city.partnerY,0f)
        assertTrue(city.isGrounded)
        assertEquals(0f,city.playerVy,0f)
    }

    @Test fun stagePhysicsCoordinatesMatchGroundAndElevatedPlatforms() {
        assertEquals(0f,stageWorldY(LevelBuilder.GROUND_Y),0f)
        assertEquals(1.25f, stageWorldY(LevelBuilder.GROUND_Y-125f),.0001f)
        assertEquals(-.8f,stageWorldY(LevelBuilder.GROUND_Y+80f),.0001f)
    }
}
