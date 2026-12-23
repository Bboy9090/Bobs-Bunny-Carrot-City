package com.bluephoenixstudios.bobsbunnycarrotcity.game

import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlayableHero
import org.junit.Assert.*
import org.junit.Test

class CosmicCourtEngineTest {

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

    // ── Initial state ───────────────────────────────────────────────────

    @Test fun initialStateIsConsistent() {
        val e = engine()
        assertEquals(4, e.players.size)
        assertEquals(0, e.homeScore)
        assertEquals(0, e.awayScore)
        assertEquals(90f, e.timeRemainingSeconds, 0.01f)
        assertEquals(CourtMatchState.ACTIVE, e.matchState)
        assertEquals("bob", e.ballOwnerId)
        assertFalse(e.isBallInFlight)
    }

    @Test fun renegadesAndTitansHaveTwoPlayersEach() {
        val e = engine()
        assertEquals(2, e.players.count { it.team == CourtTeam.RENEGADES })
        assertEquals(2, e.players.count { it.team == CourtTeam.ZENITH_TITANS })
    }

    @Test fun controlledPlayerDefaultsToBob() {
        val e = engine()
        assertEquals(0, e.controlledPlayerIndex)
        assertEquals("bob", e.controlledPlayer.id)
    }

    // ── Shooting ────────────────────────────────────────────────────────

    @Test fun shotScoresWhenRollBelow() {
        val e = engine(shotRoll = { 0.1f })
        assertTrue(e.triggerShot())
        advanceUntilResolved(e)
        assertTrue(e.homeScore >= 2)
    }

    @Test fun shotMissesWhenRollAbove() {
        val e = engine(shotRoll = { 0.99f })
        assertTrue(e.triggerShot())
        advanceUntilResolved(e)
        assertEquals(0, e.homeScore)
    }

    @Test fun cannotShootWithoutBall() {
        val e = engine()
        e.triggerPassOrAlleyOop()
        assertFalse(e.triggerShot())
    }

    @Test fun threePointerAwards3Points() {
        val e = engine(shotRoll = { 0.0f })
        // Move Bob far from hoop to force 3-pointer
        e.players[0].x = -8f
        e.players[0].z = 0f
        assertTrue(e.triggerShot())
        advanceUntilResolved(e)
        assertTrue(e.homeScore >= 3)
    }

    // ── Passing ─────────────────────────────────────────────────────────

    @Test fun passTransfersBallToTeammate() {
        val e = engine()
        assertEquals("bob", e.ballOwnerId)
        assertTrue(e.triggerPassOrAlleyOop())
        assertTrue(e.isBallInFlight)
        assertNull(e.ballOwnerId)
        assertEquals("partner", e.passTargetId)
    }

    @Test fun passCaughtByProximity() {
        val e = engine()
        // Place teammate near Bob so catch happens fast
        e.players[1].x = e.players[0].x + 2f
        e.players[1].z = e.players[0].z
        assertTrue(e.triggerPassOrAlleyOop())
        advanceUntilResolved(e)
        assertEquals("partner", e.ballOwnerId)
        assertFalse(e.isBallInFlight)
    }

    // ── Crossover ───────────────────────────────────────────────────────

    @Test fun crossoverMovesPlayerForward() {
        val e = engine()
        val before = e.players[0].x
        assertTrue(e.triggerCrossover())
        assertTrue(e.players[0].x > before)
    }

    @Test fun crossoverCooldownPreventsSpam() {
        val e = engine()
        assertTrue(e.triggerCrossover())
        assertFalse(e.canCrossover())
    }

    @Test fun crossoverCooldownExpires() {
        val e = engine()
        e.triggerCrossover()
        for (i in 0 until 20) e.step(0.05f) // 1.0s > 0.75s cooldown
        assertTrue(e.canCrossover())
    }

    @Test fun crossoverNearEdgeRefused() {
        val e = engine()
        e.players[0].x = CosmicCourtEngine.COURT_HALF_W - 0.5f
        assertFalse(e.triggerCrossover())
    }

    @Test fun crossoverAnkleBreaker() {
        val e = engine()
        // Place defender right next to Bob
        e.players[2].x = e.players[0].x + 1.6f
        e.players[2].z = e.players[0].z
        assertTrue(e.triggerCrossover())
        assertTrue(e.players[2].ankleBrokenTimer > 0f)
        assertTrue(e.lastPlayCallout.contains("ANKLE BREAKER"))
    }

    @Test fun crossoverGivesTeamworkEnergy() {
        val e = engine()
        val before = e.teamworkEnergy
        e.triggerCrossover()
        assertTrue(e.teamworkEnergy > before)
    }

    // ── Steal & Block ───────────────────────────────────────────────────

    @Test fun stealTransfersPossession() {
        val e = engine()
        // Give ball to Zenith player
        e.players[2].x = 0f; e.players[2].z = 0f
        e.players[0].x = 1f; e.players[0].z = 0f
        e.ballOwnerId = "gravox"
        assertTrue(e.triggerStealOrBlock())
        assertEquals("bob", e.ballOwnerId)
        assertTrue(e.lastPlayCallout.contains("STEAL"))
    }

    @Test fun stealFailsWhenTooFar() {
        val e = engine()
        e.players[2].x = 10f; e.players[2].z = 0f
        e.players[0].x = 0f; e.players[0].z = 0f
        e.ballOwnerId = "gravox"
        assertFalse(e.triggerStealOrBlock())
    }

    @Test fun cannotStealFromTeammate() {
        val e = engine()
        e.ballOwnerId = "partner"
        e.players[1].x = e.players[0].x + 1f
        e.players[1].z = e.players[0].z
        assertFalse(e.triggerStealOrBlock())
    }

    @Test fun blockStopsInFlightShot() {
        val e = engine(shotRoll = { 0.0f })
        // Give ball to AI and trigger shot
        e.ballOwnerId = "gravox"
        e.controlledPlayerIndex = 0
        // Can't block own team's shot; manually set up flight
        e.ballOwnerId = null
        e.isBallInFlight = true
        e.pendingShotTeam = CourtTeam.ZENITH_TITANS
        e.ballX = e.players[0].x + 0.5f
        e.ballZ = e.players[0].z
        e.ballY = 1.5f
        assertTrue(e.triggerStealOrBlock())
        assertNull(e.pendingShotTeam)
        assertTrue(e.lastPlayCallout.contains("BLOCK"))
    }

    // ── Specials ────────────────────────────────────────────────────────

    @Test fun specialShotCostsEnergy() {
        val e = engine(shotRoll = { 0.0f })
        e.teamworkEnergy = 0.70f
        val before = e.teamworkEnergy
        assertTrue(e.triggerShot(CosmicCourtSpecial.BURROW_BOUNCE))
        assertTrue(e.teamworkEnergy < before)
    }

    @Test fun specialShotRejectedWithoutEnergy() {
        val e = engine()
        e.teamworkEnergy = 0.1f
        assertFalse(e.triggerShot(CosmicCourtSpecial.CHAOS_COURT_OVERDRIVE))
        assertTrue(e.lastPlayCallout.contains("Chaos Energy"))
    }

    @Test fun allSpecialsHavePositiveStats() {
        for (s in CosmicCourtSpecial.entries) {
            assertTrue("${s.name} energyCost", s.energyCost in 0.01f..1f)
            assertTrue("${s.name} accuracyBonus", s.accuracyBonus >= 0f)
            assertTrue("${s.name} pointsIfDunk", s.pointsIfDunk >= 2)
        }
    }

    // ── Switch teammate ─────────────────────────────────────────────────

    @Test fun switchControlledTeammate() {
        val e = engine()
        assertEquals(0, e.controlledPlayerIndex)
        assertTrue(e.switchControlledTeammate())
        assertEquals(1, e.controlledPlayerIndex)
        assertTrue(e.switchControlledTeammate())
        assertEquals(0, e.controlledPlayerIndex)
    }

    // ── Clock, overtime & game end ──────────────────────────────────────

    @Test fun clockDrainsOverTime() {
        val e = engine()
        val start = e.timeRemainingSeconds
        e.step(0.05f)
        assertTrue(e.timeRemainingSeconds < start)
    }

    @Test fun tiedScoreTriggersOvertime() {
        val e = engine()
        e.homeScore = 10
        e.awayScore = 10
        e.timeRemainingSeconds = 0.01f
        e.step(0.02f)
        assertEquals(CourtMatchState.OVERTIME, e.matchState)
        assertEquals(25f, e.timeRemainingSeconds, 0.5f)
    }

    @Test fun leadAtEndFinishesGame() {
        val e = engine()
        e.homeScore = 12
        e.awayScore = 8
        e.timeRemainingSeconds = 0.01f
        e.step(0.02f)
        assertEquals(CourtMatchState.FINISHED, e.matchState)
        assertTrue(e.lastPlayCallout.contains("VICTORY"))
    }

    @Test fun defeatCalloutWhenTitansWin() {
        val e = engine()
        e.homeScore = 4
        e.awayScore = 10
        e.timeRemainingSeconds = 0.01f
        e.step(0.02f)
        assertEquals(CourtMatchState.FINISHED, e.matchState)
        assertTrue(e.lastPlayCallout.contains("DEFEAT"))
    }

    @Test fun finishedGameRejectsActions() {
        val e = engine()
        e.matchState = CourtMatchState.FINISHED
        assertFalse(e.triggerShot())
        assertFalse(e.switchControlledTeammate())
        assertFalse(e.triggerStealOrBlock())
    }

    @Test fun stepDoesNothingOnceFinished() {
        val e = engine()
        e.homeScore = 12; e.awayScore = 8; e.timeRemainingSeconds = 0.01f
        e.step(0.02f) // finishes the game
        val state = e.matchState
        val score = e.homeScore
        e.step(0.05f)
        assertEquals(state, e.matchState)
        assertEquals(score, e.homeScore)
    }

    // ── Rematch ─────────────────────────────────────────────────────────

    @Test fun rematchResetsEverything() {
        val e = engine()
        e.homeScore = 20; e.awayScore = 15
        e.matchState = CourtMatchState.FINISHED
        assertTrue(e.startRematch())
        assertEquals(0, e.homeScore)
        assertEquals(0, e.awayScore)
        assertEquals(CourtMatchState.ACTIVE, e.matchState)
        assertEquals(90f, e.timeRemainingSeconds, 0.01f)
        assertEquals("bob", e.ballOwnerId)
        assertFalse(e.isBallInFlight)
    }

    @Test fun rematchRejectedWhileActive() {
        assertFalse(engine().startRematch())
    }

    // ── Movement & bounds ───────────────────────────────────────────────

    @Test fun playerStaysInsideCourt() {
        val e = engine()
        e.inputMoveX = 1f; e.inputMoveZ = 0f
        for (i in 0 until 500) e.step(0.05f)
        assertTrue(e.controlledPlayer.x <= CosmicCourtEngine.COURT_HALF_W)
        assertTrue(e.controlledPlayer.x >= -CosmicCourtEngine.COURT_HALF_W)
    }

    @Test fun ballBoundsStayInsideCourt() {
        val e = engine()
        e.triggerPassOrAlleyOop()
        for (i in 0 until 300) e.step(0.02f)
        assertTrue(kotlin.math.abs(e.ballX) <= CosmicCourtEngine.COURT_HALF_W + 1f)
        assertTrue(kotlin.math.abs(e.ballZ) <= CosmicCourtEngine.COURT_HALF_D + 1f)
    }

    // ── Edge cases / NaN safety ─────────────────────────────────────────

    @Test fun stepHandlesNanAndNegativeDt() {
        val e = engine()
        val time = e.timeRemainingSeconds
        e.step(Float.NaN)
        assertEquals(time, e.timeRemainingSeconds, 0.001f)
        e.step(-1f)
        assertEquals(time, e.timeRemainingSeconds, 0.001f)
    }

    @Test fun stepClampsLargeDt() {
        val e = engine()
        val time = e.timeRemainingSeconds
        e.step(10f) // clamped to 0.05f
        assertEquals(time - 0.05f, e.timeRemainingSeconds, 0.001f)
    }

    @Test fun nanInputIgnored() {
        val e = engine()
        e.inputMoveX = Float.NaN
        e.inputMoveZ = Float.NaN
        val x = e.controlledPlayer.x
        val z = e.controlledPlayer.z
        e.step(0.05f)
        assertEquals(x, e.controlledPlayer.x, 0.001f)
        assertEquals(z, e.controlledPlayer.z, 0.001f)
    }

    // ── Ball events ─────────────────────────────────────────────────────

    @Test fun scoringEmitsBallEvent() {
        val e = engine(shotRoll = { 0.0f })
        val before = e.ballEventSequence
        e.triggerShot()
        advanceUntilResolved(e)
        assertTrue(e.ballEventSequence > before)
        assertEquals(CourtBallEvent.SCORE, e.lastBallEvent)
    }

    @Test fun missEmitsRimMissEvent() {
        val e = engine(shotRoll = { 0.99f })
        val seqBefore = e.ballEventSequence
        e.triggerShot()
        for (i in 0 until 400) {
            e.step(0.02f)
            if (e.ballEventSequence > seqBefore) break
        }
        assertEquals(CourtBallEvent.RIM_MISS, e.lastBallEvent)
    }

    // ── Court constants ─────────────────────────────────────────────────

    @Test fun courtConstantsAreReasonable() {
        assertTrue(CosmicCourtEngine.COURT_HALF_W > 0f)
        assertTrue(CosmicCourtEngine.COURT_HALF_D > 0f)
        assertTrue(CosmicCourtEngine.HOOP_Y > 2f)
        assertTrue(CosmicCourtEngine.THREE_PT_RADIUS > 5f)
    }
}
