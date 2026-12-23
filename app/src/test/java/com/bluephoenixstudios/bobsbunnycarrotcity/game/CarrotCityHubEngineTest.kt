package com.bluephoenixstudios.bobsbunnycarrotcity.game

import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlayableHero
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarrotCityHubEngineTest {

    private fun advance(city: CarrotCityHubEngine, frames: Int, dt: Float = 1f / 60f) {
        repeat(frames) { city.step(dt) }
    }

    @Test
    fun rotateCameraWrapsYawAndClampsPitchAndResetRestoresDefaults() {
        val city = CarrotCityHubEngine()
        city.rotateCamera(400f, 100f)
        assertEquals(40f, city.cameraYawDeg, 1e-4f)
        assertEquals(52f, city.cameraPitchDeg, 1e-4f)

        city.rotateCamera(-40f, -100f)
        assertEquals(0f, city.cameraYawDeg, 1e-4f)
        assertEquals(8f, city.cameraPitchDeg, 1e-4f)

        city.rotateCamera(135f, 15f)
        city.resetCamera()
        assertEquals(0f, city.cameraYawDeg, 1e-4f)
        assertEquals(20f, city.cameraPitchDeg, 1e-4f)
    }

    @Test
    fun doubleJumpAndHelicopterGlideRespectJumpLimitAndSlowDescent() {
        val city = CarrotCityHubEngine()
        assertTrue(city.triggerJump())
        assertFalse(city.isGrounded)
        assertEquals(1, city.jumpCount)
        assertTrue(city.triggerJump())
        assertEquals(2, city.jumpCount)
        assertFalse(city.triggerJump())
        assertEquals("No jumps remaining", city.jumpEligibility().second)

        // Compare descent speed with and without holding jump for Helicopter Ears glide
        val fallingNormal = CarrotCityHubEngine()
        val fallingGlide = CarrotCityHubEngine()
        fallingNormal.triggerJump()
        fallingGlide.triggerJump()
        advance(fallingNormal, 35)
        advance(fallingGlide, 35)
        assertTrue(fallingNormal.playerVy < 0f)
        fallingGlide.inputJumpHeld = true
        advance(fallingNormal, 10)
        advance(fallingGlide, 10)
        assertTrue(fallingGlide.isHelicopterGliding)
        assertTrue(fallingGlide.playerY > fallingNormal.playerY)
    }

    @Test
    fun slideDodgeSetsVelocityAndRejectsWhileAirborneBurrowingOrCoolingDown() {
        val city = CarrotCityHubEngine()
        assertTrue(city.triggerSlide())
        assertTrue(city.isSliding)
        assertTrue(city.dodgeCooldown > 0f)
        assertFalse(city.triggerSlide())
        assertEquals("Dodge cooling down", city.dodgeEligibility().second)

        advance(city, 60)
        assertFalse(city.isSliding)
        assertEquals(0f, city.dodgeCooldown, 1e-4f)

        city.inputBurrowHeld = true
        city.step(1f / 60f)
        assertTrue(city.isBurrowing)
        assertFalse(city.triggerSlide())
        assertEquals("Release Burrow first", city.dodgeEligibility().second)

        city.inputBurrowHeld = false
        city.triggerJump()
        assertFalse(city.triggerSlide())
        assertEquals("Land before dodging", city.dodgeEligibility().second)
    }

    @Test
    fun burrowReducesMovementSpeedAndClearsOnJump() {
        val normal = CarrotCityHubEngine()
        val burrowing = CarrotCityHubEngine()
        normal.inputMoveX = 1f
        burrowing.inputMoveX = 1f
        burrowing.inputBurrowHeld = true
        advance(normal, 12)
        advance(burrowing, 12)
        assertTrue(burrowing.isBurrowing)
        assertTrue(burrowing.playerX > 0f)
        assertTrue(burrowing.playerX < normal.playerX)

        assertTrue(burrowing.triggerJump())
        assertFalse(burrowing.isBurrowing)
    }

    @Test
    fun preferredFinisherMapsEveryPartnerRole() {
        assertEquals(DuoFinisherType.BURROW_BREAKER, CarrotCityHubEngine(PlayableHero.BRICK_BADGER).preferredFinisher())
        assertEquals(DuoFinisherType.CARROT_CANNONBALL, CarrotCityHubEngine(PlayableHero.ROXY_SPARKS).preferredFinisher())
        assertEquals(DuoFinisherType.ROYAL_ROAST, CarrotCityHubEngine(PlayableHero.REFORMED_DON_FOXONE).preferredFinisher())
        assertEquals(DuoFinisherType.CARROT_CITY_CATACLYSM, CarrotCityHubEngine(PlayableHero.GOLDEN_BOBS_CHAMPION).preferredFinisher())
        assertEquals(DuoFinisherType.DOUBLE_TROUBLE, CarrotCityHubEngine(PlayableHero.COSMIC_EMPRESS_BUNZILLA).preferredFinisher())
    }

    @Test
    fun npcInteractionRewardsOnceAndRejectsOutOfRange() {
        val city = CarrotCityHubEngine()
        // Move far away from all NPCs
        city.playerX = -24f
        city.playerZ = 18f
        assertNull(city.interactWithNearestNpc())

        val dj = city.npcs.first { it.id == "npc_dj_turnip" }
        city.playerX = dj.x
        city.playerZ = dj.z
        val first = city.interactWithNearestNpc()
        assertNotNull(first)
        assertEquals(dj.id, first?.id)
        assertEquals(dj.questRewardCarrots, city.collectedCarrots)
        assertEquals(1, dj.talkedCount)
        assertTrue(dj.rewardClaimed)

        city.interactWithNearestNpc()
        assertEquals(dj.questRewardCarrots, city.collectedCarrots)
        assertEquals(2, dj.talkedCount)
    }

    @Test
    fun collectiblesAwardCarrotsAndGoldenShards() {
        val city = CarrotCityHubEngine()
        val carrot = city.collectibles.first { !it.isGoldenShard }
        city.playerX = carrot.x
        city.playerY = carrot.y
        city.playerZ = carrot.z
        city.step(1f / 60f)
        assertTrue(carrot.collected)
        assertEquals(1, city.collectedCarrots)
        assertEquals(0, city.collectedShards)

        val shard = city.collectibles.first { it.isGoldenShard }
        city.playerX = shard.x
        city.playerY = shard.y
        city.playerZ = shard.z
        city.step(1f / 60f)
        assertTrue(shard.collected)
        assertEquals(11, city.collectedCarrots)
        assertEquals(1, city.collectedShards)
    }

    @Test
    fun districtAndCourtPortalDetectionUpdateWithPlayerPosition() {
        val city = CarrotCityHubEngine()
        for (district in CityDistrict.entries) {
            city.playerX = district.centerX
            city.playerZ = district.centerZ
            city.step(1f / 60f)
            assertEquals(district, city.currentDistrict)
            assertEquals(district == CityDistrict.SPORTS_COMPLEX, city.isNearCourtPortal)
        }
    }

    @Test
    fun stepIgnoresInvalidDtAndRecoverReturnsFalseWhenAlive() {
        val city = CarrotCityHubEngine()
        val startTick = city.frameTick
        city.step(Float.NaN)
        city.step(Float.POSITIVE_INFINITY)
        city.step(Float.NEGATIVE_INFINITY)
        city.step(0f)
        city.step(-0.016f)
        assertEquals(startTick, city.frameTick)
        assertFalse(city.recoverAtPlaza())
    }

    @Test
    fun heavyAttackRejectsWhileAirborneAndCancelClearsBufferedOutcome() {
        val city = CarrotCityHubEngine()
        assertTrue(city.triggerJump())
        val outcome = city.triggerHeavyAttack()
        assertFalse(outcome.accepted)
        assertEquals("Land before Heavy", outcome.reason)
        city.cancelBufferedAttack()
        assertNull(city.consumeBufferedOutcome())
    }
}
