package com.bluephoenixstudios.bobsbunnycarrotcity

import com.bluephoenixstudios.bobsbunnycarrotcity.game.CarrotCityHubEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CartoonChaosCombatEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CombatMoveKind
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CosmicCourtEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CosmicCourtSpecial
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CourtMatchState
import com.bluephoenixstudios.bobsbunnycarrotcity.game.DuoFinisherType
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlayableHero
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NextGenVerticalSliceTest {

    @Test
    fun combatEngine_enforcesComboGraphAntiSpamAndDuoFinishers() {
        val combat = CartoonChaosCombatEngine()

        // Aerial move rejected when grounded
        val illegalAir = combat.executeMove(CombatMoveKind.AIR_COMBO, isGrounded = true, hasTargetInRange = true)
        assertFalse(illegalAir.accepted)

        // Legal 3-hit combo
        val hit1 = combat.executeMove(CombatMoveKind.LIGHT_1, isGrounded = true, hasTargetInRange = true)
        assertTrue(hit1.accepted)
        assertEquals(1.0f, hit1.antiSpamFactor, 0.001f)

        // During recovery the next strike is rejected; simulated frames open the chain.
        val early = combat.executeMove(CombatMoveKind.LIGHT_2, isGrounded = true, hasTargetInRange = true)
        assertFalse(early.accepted)
        assertEquals(0, early.damageDealt)
        assertEquals(1, combat.comboCount)
        repeat(3) { combat.step(0.05f) }
        val hit2 = combat.executeMove(CombatMoveKind.LIGHT_2, isGrounded = true, hasTargetInRange = true)
        assertTrue(hit2.accepted)

        repeat(4) { combat.step(0.05f) }
        val hit3 = combat.executeMove(CombatMoveKind.LIGHT_3, isGrounded = true, hasTargetInRange = true)
        assertTrue(hit3.accepted)
        assertEquals(3, hit3.comboCount)

        // Repeated single move triggers diminishing returns
        repeat(6) { combat.step(0.05f) }
        val spam1 = combat.executeMove(CombatMoveKind.LIGHT_1, isGrounded = true, hasTargetInRange = true)
        assertTrue(spam1.accepted)
        // Wait for the light-chain window to expire using bounded frame deltas.
        repeat(20) { combat.step(0.05f) }
        val spam2 = combat.executeMove(CombatMoveKind.LIGHT_1, isGrounded = true, hasTargetInRange = true)
        assertTrue(spam2.accepted)
        assertEquals(0.75f, spam2.antiSpamFactor, 0.001f)
        assertTrue(spam2.antiSpamFactor < spam1.antiSpamFactor)
        assertTrue(spam2.damageDealt < spam1.damageDealt)
        repeat(3) { combat.step(0.05f) }

        // Duo Finisher enforces partner match and teamwork energy
        val wrongPartner = combat.executeDuoFinisher(
            DuoFinisherType.BURROW_BREAKER,
            activePartner = PlayableHero.ROXY_SPARKS,
            partnerDistanceMeters = 2.0f,
            enemiesInRange = 2
        )
        assertFalse(wrongPartner.executed)
        assertTrue(wrongPartner.reason.contains("Requires"))
        val energyBeforeFinisher = combat.teamworkEnergy

        val validFinisher = combat.executeDuoFinisher(
            DuoFinisherType.CARROT_CANNONBALL,
            activePartner = PlayableHero.ROXY_SPARKS,
            partnerDistanceMeters = 2.0f,
            enemiesInRange = 2
        )
        assertTrue(validFinisher.executed)
        assertEquals(116, validFinisher.totalDamage)
        assertEquals(10, validFinisher.bonusCarrots)
        assertEquals(energyBeforeFinisher - 0.55f, combat.teamworkEnergy, 0.001f)
    }

    @Test
    fun cityHubEngine_supportsCameraTraversalNpcPartnerAndCourtPortal() {
        val city = CarrotCityHubEngine()
        city.rotateCamera(35f, 10f)
        assertEquals(35f, city.cameraYawDeg, 0.01f)
        assertEquals(30f, city.cameraPitchDeg, 0.01f)
        city.resetCamera()
        assertEquals(0f, city.cameraYawDeg, 0.01f)

        // Walk to DJ Turnip-Beat and interact once (reward should not duplicate)
        city.playerX = -3.2f
        city.playerZ = -2.0f
        val npc = city.interactWithNearestNpc()
        assertNotNull(npc)
        val carrotsAfterFirstTalk = city.collectedCarrots
        assertTrue(carrotsAfterFirstTalk >= 25)
        city.interactWithNearestNpc()
        assertEquals(carrotsAfterFirstTalk, city.collectedCarrots)

        // Burrow, Slide, and Jump
        city.inputBurrowHeld = true
        city.step(0.03f)
        assertTrue(city.isBurrowing)
        city.inputBurrowHeld = false
        city.step(0.03f)
        city.triggerSlide()
        assertTrue(city.isSliding)
        city.triggerJump()
        assertFalse(city.isGrounded)

        // Partner switch & assist
        val origHero = city.activeHero
        city.switchActiveControl()
        assertTrue(city.activeHero != origHero)

        // Move to Street Court portal
        city.playerX = 14f
        city.playerZ = 8f
        city.step(0.03f)
        assertTrue(city.isNearCourtPortal)
    }

    @Test
    fun cosmicCourtEngine_resolvesPassCrossoverShotAndOvertime() {
        val court = CosmicCourtEngine(matchDurationSeconds = 5f)
        assertEquals("bob", court.ballOwnerId)

        // Pass to teammate and verify ball arrives in flight then transfers ownership
        assertTrue(court.triggerPassOrAlleyOop())
        assertTrue(court.isBallInFlight)
        repeat(30) { court.step(0.03f) }
        assertFalse(court.isBallInFlight)
        assertEquals("partner", court.ballOwnerId)

        // Special shot consumes teamwork energy and launches ball toward rim
        val prevEnergy = court.teamworkEnergy
        assertTrue(court.triggerShot(CosmicCourtSpecial.COSMIC_ALLEY_OOP))
        assertTrue(court.teamworkEnergy < prevEnergy)
        assertTrue(court.isBallInFlight)

        // Tied at 0s triggers Overtime
        val otCourt = CosmicCourtEngine(matchDurationSeconds = 0.05f)
        otCourt.homeScore = 4
        otCourt.awayScore = 4
        otCourt.step(0.06f)
        assertEquals(CourtMatchState.OVERTIME, otCourt.matchState)
        assertTrue(otCourt.timeRemainingSeconds > 0f)
    }
}
