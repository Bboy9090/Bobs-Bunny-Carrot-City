package com.bluephoenixstudios.bobsbunnycarrotcity.game

import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlayableHero
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class CosmicCourtAdvancedTest {

    private fun engine(shotRoll: () -> Float = { 0.0f }) =
        CosmicCourtEngine(
            partnerHero = PlayableHero.ROXY_SPARKS,
            matchDurationSeconds = 90f,
            shotRoll = shotRoll
        )

    private fun advanceUntilResolved(e: CosmicCourtEngine, maxSteps: Int = 200) {
        for (i in 0 until maxSteps) {
            e.step(0.02f)
            if (!e.isBallInFlight) return
        }
    }

    // ── Three-Point Shooting ───────────────────────────────────────────

    @Test fun threePointShotScoresThreeFromBeyondArc() {
        val e = engine(shotRoll = { 0.0f })
        val shooter = e.controlledPlayer
        shooter.x = CosmicCourtEngine.HOME_TARGET_HOOP_X - CosmicCourtEngine.THREE_PT_RADIUS - 1f
        shooter.z = 0f
        e.ballOwnerId = shooter.id
        assertTrue(e.triggerShot())
        advanceUntilResolved(e)
        assertEquals(3, e.homeScore)
    }

    @Test fun twoPointShotScoresTwoFromInsideArc() {
        val e = engine(shotRoll = { 0.0f })
        val shooter = e.controlledPlayer
        shooter.x = CosmicCourtEngine.HOME_TARGET_HOOP_X - 2f
        shooter.z = 0f
        e.ballOwnerId = shooter.id
        assertTrue(e.triggerShot())
        advanceUntilResolved(e)
        assertEquals(2, e.homeScore)
    }

    // ── Specials ───────────────────────────────────────────────────────

    @Test fun specialRejectedWhenInsufficientEnergy() {
        val e = engine()
        e.teamworkEnergy = 0.1f
        assertFalse(e.triggerShot(CosmicCourtSpecial.CHAOS_COURT_OVERDRIVE))
        assertTrue(e.lastPlayCallout.contains("Chaos Energy"))
    }

    @Test fun specialDeductsEnergy() {
        val e = engine(shotRoll = { 0.0f })
        e.teamworkEnergy = 1.0f
        val special = CosmicCourtSpecial.BURROW_BOUNCE
        assertTrue(e.triggerShot(special))
        assertEquals(1.0f - special.energyCost, e.teamworkEnergy, 0.01f)
    }

    @Test fun allSpecialsHavePositiveStats() {
        for (special in CosmicCourtSpecial.entries) {
            assertTrue("${special.name} energyCost", special.energyCost > 0f)
            assertTrue("${special.name} arcBoost", special.arcBoost > 0f)
            assertTrue("${special.name} accuracyBonus", special.accuracyBonus > 0f)
            assertTrue("${special.name} pointsIfDunk", special.pointsIfDunk >= 2)
        }
    }

    // ── Crossover Mechanics ────────────────────────────────────────────

    @Test fun crossoverRejectedAtCourtEdge() {
        val e = engine()
        val p = e.controlledPlayer
        p.x = CosmicCourtEngine.COURT_HALF_W - 0.5f
        e.ballOwnerId = p.id
        assertFalse(e.triggerCrossover())
        assertTrue(e.lastPlayCallout.contains("No space"))
    }

    @Test fun crossoverAnkleBreaksNearbyDefender() {
        val e = engine()
        val p = e.controlledPlayer
        p.x = 0f; p.z = 0f
        e.ballOwnerId = p.id
        val defender = e.players.first { it.team == CourtTeam.ZENITH_TITANS }
        defender.x = 1.8f; defender.z = 0f
        defender.ankleBrokenTimer = 0f
        assertTrue(e.triggerCrossover())
        assertTrue(defender.ankleBrokenTimer > 0f)
        assertTrue(e.lastPlayCallout.contains("ANKLE BREAKER"))
    }

    @Test fun crossoverCooldownPreventsRapidUse() {
        val e = engine()
        e.controlledPlayer.x = 0f
        e.ballOwnerId = e.controlledPlayer.id
        assertTrue(e.triggerCrossover())
        assertFalse(e.canCrossover())
        repeat(50) { e.step(0.02f) }
        assertTrue(e.canCrossover())
    }

    // ── Pass / Alley-Oop ───────────────────────────────────────────────

    @Test fun passCompletesOnProximity() {
        val e = engine()
        val passer = e.controlledPlayer
        val teammate = e.players.first { it.team == CourtTeam.RENEGADES && it.id != passer.id }
        teammate.x = passer.x + 3f; teammate.z = passer.z
        assertTrue(e.triggerPassOrAlleyOop())
        assertTrue(e.isBallInFlight)
        advanceUntilResolved(e, 300)
        assertEquals(teammate.id, e.ballOwnerId)
    }

    @Test fun passChangesControlledPlayerToReceiver() {
        val e = engine()
        assertEquals(0, e.controlledPlayerIndex)
        val teammate = e.players.first { it.team == CourtTeam.RENEGADES && it.id != e.controlledPlayer.id }
        teammate.x = e.controlledPlayer.x + 3f
        e.triggerPassOrAlleyOop()
        assertEquals(e.players.indexOf(teammate), e.controlledPlayerIndex)
    }

    // ── Steal / Block ──────────────────────────────────────────────────

    @Test fun stealRequiresProximityToCarrier() {
        val e = engine()
        e.controlledPlayerIndex = 0
        e.ballOwnerId = "gravox"
        val defender = e.controlledPlayer
        val carrier = e.players.first { it.id == "gravox" }
        defender.x = carrier.x + 10f
        assertFalse(e.triggerStealOrBlock())
    }

    @Test fun blockRejectsWhenBallNotInRange() {
        val e = engine()
        val shooter = e.players.first { it.team == CourtTeam.ZENITH_TITANS }
        shooter.x = CosmicCourtEngine.AWAY_TARGET_HOOP_X + 3f
        e.ballOwnerId = shooter.id
        e.controlledPlayerIndex = 0
        e.controlledPlayer.x = 10f
        assertFalse(e.triggerStealOrBlock())
    }

    // ── Overtime ───────────────────────────────────────────────────────

    @Test fun tiedGameEntersOvertimeWith25Seconds() {
        val e = engine(shotRoll = { 0.99f })
        e.homeScore = 4; e.awayScore = 4
        e.timeRemainingSeconds = 0.01f
        e.step(0.02f)
        assertEquals(CourtMatchState.OVERTIME, e.matchState)
        assertEquals(25f, e.timeRemainingSeconds, 0.5f)
    }

    @Test fun untiedGameEndsFinished() {
        val e = engine(shotRoll = { 0.99f })
        e.homeScore = 6; e.awayScore = 4
        e.timeRemainingSeconds = 0.01f
        e.step(0.02f)
        assertEquals(CourtMatchState.FINISHED, e.matchState)
        assertTrue(e.lastPlayCallout.contains("VICTORY"))
    }

    @Test fun defeatShowsCorrectCallout() {
        val e = engine(shotRoll = { 0.99f })
        e.homeScore = 2; e.awayScore = 8
        e.timeRemainingSeconds = 0.01f
        e.step(0.02f)
        assertEquals(CourtMatchState.FINISHED, e.matchState)
        assertTrue(e.lastPlayCallout.contains("DEFEAT"))
    }

    // ── Rematch ────────────────────────────────────────────────────────

    @Test fun rematchRejectedWhenNotFinished() {
        val e = engine()
        assertEquals(CourtMatchState.ACTIVE, e.matchState)
        assertFalse(e.startRematch())
    }

    @Test fun rematchResetsAllState() {
        val e = engine(shotRoll = { 0.99f })
        e.homeScore = 2; e.awayScore = 8
        e.timeRemainingSeconds = 0.01f
        e.step(0.02f)
        assertEquals(CourtMatchState.FINISHED, e.matchState)
        val oldMatchId = e.matchId
        assertTrue(e.startRematch())
        assertEquals(CourtMatchState.ACTIVE, e.matchState)
        assertEquals(0, e.homeScore)
        assertEquals(0, e.awayScore)
        assertEquals(90f, e.timeRemainingSeconds, 0.01f)
        assertNotEquals(oldMatchId, e.matchId)
    }

    // ── Ball Physics ───────────────────────────────────────────────────

    @Test fun ballBouncesOffCourtWalls() {
        val e = engine()
        e.ballOwnerId = null
        e.isBallInFlight = true
        e.ballX = CosmicCourtEngine.COURT_HALF_W - 0.1f
        e.ballY = 1.0f
        e.ballVx = 10f; e.ballVy = 0f; e.ballVz = 0f
        e.step(0.02f)
        assertTrue(e.ballVx < 0f)
    }

    @Test fun ballBouncesOffFloor() {
        val e = engine()
        e.ballOwnerId = null
        e.isBallInFlight = true
        e.ballX = 0f; e.ballY = 0.36f; e.ballZ = 0f
        e.ballVx = 0f; e.ballVy = -5f; e.ballVz = 0f
        e.step(0.02f)
        assertTrue(e.ballY >= 0.35f)
    }

    // ── canUseBall ─────────────────────────────────────────────────────

    @Test fun canUseBallFalseWhenBallInFlight() {
        val e = engine()
        assertTrue(e.canUseBall())
        e.triggerShot()
        assertFalse(e.canUseBall())
    }

    @Test fun canUseBallFalseWhenGameFinished() {
        val e = engine(shotRoll = { 0.99f })
        e.homeScore = 10; e.awayScore = 2; e.timeRemainingSeconds = 0.01f
        e.step(0.02f)
        assertFalse(e.canUseBall())
    }

    // ── Team switching ─────────────────────────────────────────────────

    @Test fun switchTeammateUpdatesCallout() {
        val e = engine()
        assertTrue(e.switchControlledTeammate())
        assertEquals(1, e.controlledPlayerIndex)
        assertTrue(e.lastPlayCallout.contains("Switched"))
    }

    @Test fun switchTeammateRejectedWhenFinished() {
        val e = engine(shotRoll = { 0.99f })
        e.homeScore = 10; e.awayScore = 0; e.timeRemainingSeconds = 0.01f
        e.step(0.02f)
        assertFalse(e.switchControlledTeammate())
    }

    // ── Court Enums ────────────────────────────────────────────────────

    @Test fun courtPoseActionsHavePositiveDurations() {
        for (action in CourtPoseAction.entries) {
            assertTrue("${action.name} duration", action.duration > 0f)
        }
    }

    @Test fun allPartnerHeroesProduceValidEngine() {
        for (hero in PlayableHero.entries) {
            val e = CosmicCourtEngine(partnerHero = hero)
            assertEquals(4, e.players.size)
            assertEquals(CourtMatchState.ACTIVE, e.matchState)
        }
    }
}
