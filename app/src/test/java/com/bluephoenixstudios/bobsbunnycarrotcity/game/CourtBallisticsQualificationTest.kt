package com.bluephoenixstudios.bobsbunnycarrotcity.game

import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Test

class CourtBallisticsQualificationTest {
    private fun runShot(c:CosmicCourtEngine) {
        repeat(160) {
            if(c.pendingShotTeam==null)return
            c.step(1f/60f)
        }
        fail("Actual shot never resolved")
    }

    @Test fun independentTrajectoryEndpointsDescendForCloseAndLongShots() {
        for(x in listOf(12.4f,11.5f,0f,-13f)) for(boost in listOf(1f,1.25f,1.3f)) {
            val y=.65f;val z=2f;val rim=CosmicCourtEngine.HOME_TARGET_HOOP_X
            val arc=courtShotArc(x,y,z,rim,3.05f,0f,boost)
            val t=arc.duration
            assertEquals(rim,x+arc.vx*t,.0001f)
            assertEquals(3.05f,y+arc.vy*t-4.9f*t*t,.0001f)
            assertEquals(0f,z+arc.vz*t,.0001f)
            assertTrue("must descend at rim",arc.vy-9.8f*t<0f)
        }
        assertTrue(courtShotArc(3f,1f,0f,12.5f,3.05f,0f,1.25f).duration>
            courtShotArc(3f,1f,0f,12.5f,3.05f,0f,1f).duration)
    }

    @Test fun nearBasketShotActuallyScoresOnceAndHandsOffPossession() {
        var rolls=0
        val court=CosmicCourtEngine(shotRoll={rolls++;0f})
        court.controlledPlayer.x=12f;court.controlledPlayer.z=0f
        assertTrue(court.triggerShot())
        assertEquals(CourtPoseAction.SHOOT,court.controlledPlayer.poseAction)
        assertEquals(12.45f,court.ballX,.001f)
        runShot(court)
        assertEquals(2,court.homeScore)
        assertEquals(1,rolls)
        assertEquals("gravox",court.ballOwnerId)
        assertEquals(CourtBallEvent.SCORE,court.lastBallEvent)
        assertFalse(court.isBallInFlight)
        repeat(10){court.step(1f/60f)}
        assertEquals(2,court.homeScore)
        assertEquals(1,rolls)
    }

    @Test fun specialBoostChangesActualShotArcAndDebitsOnce() {
        val normal=CosmicCourtEngine(shotRoll={0f})
        val special=CosmicCourtEngine(shotRoll={0f})
        normal.controlledPlayer.x=11f;special.controlledPlayer.x=11f
        assertTrue(normal.triggerShot())
        assertTrue(special.triggerShot(CosmicCourtSpecial.COSMIC_ALLEY_OOP))
        val energy=special.teamworkEnergy
        assertTrue(special.ballVy>normal.ballVy)
        assertEquals(.05f,energy,.0001f)
        assertFalse(special.triggerShot(CosmicCourtSpecial.COSMIC_ALLEY_OOP))
        assertEquals(energy,special.teamworkEnergy,0f)
        runShot(special)
        assertEquals(2,special.homeScore)
    }

    @Test fun missedShotIsLooseBallWithoutFakeScoreOrReroll() {
        var rolls=0
        val court=CosmicCourtEngine(shotRoll={rolls++; .999f})
        court.controlledPlayer.x=12f
        assertTrue(court.triggerShot())
        runShot(court)
        assertEquals(0,court.homeScore)
        assertEquals(1,rolls)
        assertNull(court.ballOwnerId)
        assertTrue(court.isBallInFlight)
        assertEquals(CourtBallEvent.RIM_MISS,court.lastBallEvent)
        repeat(15){court.step(1f/60f)}
        assertEquals(1,rolls)
    }

    @Test fun passEnergyOnlyAfterActualCatchAndImmediateReleaseOrigin() {
        val court=CosmicCourtEngine()
        court.controlledPlayer.x=-5f
        court.players[1].x=-1f;court.players[1].z=1f
        val oldEnergy=court.teamworkEnergy
        assertTrue(court.triggerPassOrAlleyOop())
        assertEquals(-4.55f,court.ballX,.001f)
        assertEquals(oldEnergy,court.teamworkEnergy,0f)
        assertEquals(CourtPoseAction.PASS,court.players[0].poseAction)
        repeat(60){if(court.passTargetId!=null)court.step(1f/60f)}
        assertEquals("partner",court.ballOwnerId)
        assertEquals(oldEnergy+.12f,court.teamworkEnergy,.0001f)
        assertEquals(CourtBallEvent.PASS_CAUGHT,court.lastBallEvent)
        repeat(5){court.step(1f/60f)}
        assertEquals(oldEnergy+.12f,court.teamworkEnergy,.0001f)
    }

    @Test fun actualDefensiveBlockRequiresReachAndCancelsShotWithoutScore() {
        val court=CosmicCourtEngine()
        court.ballOwnerId=null;court.pendingShotTeam=CourtTeam.ZENITH_TITANS;court.isBallInFlight=true
        court.ballX=10f;court.ballZ=5f;court.ballY=2f
        assertFalse(court.triggerStealOrBlock())
        assertNotNull(court.pendingShotTeam)
        court.ballX=court.controlledPlayer.x+.4f;court.ballZ=court.controlledPlayer.z
        court.ballY=4f
        assertFalse(court.triggerStealOrBlock())
        court.ballY=2f
        assertTrue(court.triggerStealOrBlock())
        assertEquals(CourtPoseAction.BLOCK,court.controlledPlayer.poseAction)
        assertNull(court.pendingShotTeam)
        assertTrue(court.isBallInFlight)
        assertEquals(0,court.homeScore+court.awayScore)
        assertFalse(court.triggerStealOrBlock())
    }

    @Test fun looseBounceDoesNotTeleportToDistantPlayerAndDoesNotHoldClockOpen() {
        val court=CosmicCourtEngine(matchDurationSeconds=.1f)
        court.homeScore=2;court.ballOwnerId=null;court.isBallInFlight=true
        court.ballX=13.5f;court.ballZ=7f;court.ballY=.36f;court.ballVy=-.1f
        court.step(.03f)
        assertNull(court.ballOwnerId)
        assertTrue(court.isBallInFlight)
        assertTrue(abs(court.ballX-13.5f)<.1f)
        repeat(5){court.step(.03f)}
        assertEquals(CourtMatchState.FINISHED,court.matchState)
    }

    @Test fun boundaryVelocityIsActualAndBadInputsDoNotAdvanceOrCorrupt() {
        val court=CosmicCourtEngine()
        court.controlledPlayer.x=CosmicCourtEngine.COURT_HALF_W-.5f
        court.inputMoveX=1f;court.step(.016f)
        assertEquals(0f,court.controlledPlayer.vx,0f)
        val before=court.timeRemainingSeconds
        court.step(Float.NaN);court.step(-1f);court.step(0f)
        assertEquals(before,court.timeRemainingSeconds,0f)
        court.inputMoveX=Float.NaN;court.inputMoveZ=Float.POSITIVE_INFINITY
        court.step(.016f)
        assertTrue(court.controlledPlayer.x.isFinite())
        assertTrue(court.controlledPlayer.z.isFinite())
        assertEquals(0f,court.controlledPlayer.vx,0f)
        assertEquals(0f,court.controlledPlayer.vz,0f)
    }
}
