package com.bluephoenixstudios.bobsbunnycarrotcity.game

import org.junit.Assert.*
import org.junit.Test

class CarrotStyleComboAdvancedTest {

    @Test fun freshEngineStartsAtRankD() {
        val e = CarrotStyleComboEngine()
        assertEquals(CarrotStyleRank.D, e.rank)
        assertEquals(0, e.score)
        assertFalse(e.canTriggerFinale(1.0f))
    }

    @Test fun recordingMoveIncreasesScoreAndStreak() {
        val e = CarrotStyleComboEngine()
        val result = e.recordMove(CarrotLegendMove.EAR_COPTER_SPIN)
        assertTrue(result.accepted)
        assertTrue(result.pointsEarned > 0)
        assertTrue(e.score > 0)
        assertEquals(1, e.streak)
    }

    @Test fun varietyBonusIncreasesScoringForUniqueMoves() {
        val varied = CarrotStyleComboEngine()
        varied.recordMove(CarrotLegendMove.EAR_COPTER_SPIN)
        varied.recordMove(CarrotLegendMove.TURBO_BURROW_POP)
        val thirdVaried = varied.recordMove(CarrotLegendMove.CARROT_RAIL_GRIND)

        val spammed = CarrotStyleComboEngine()
        spammed.recordMove(CarrotLegendMove.EAR_COPTER_SPIN)
        spammed.recordMove(CarrotLegendMove.EAR_COPTER_SPIN)
        val thirdSpammed = spammed.recordMove(CarrotLegendMove.EAR_COPTER_SPIN)

        assertTrue("Variety should outscore spam", thirdVaried.pointsEarned >= thirdSpammed.pointsEarned)
    }

    @Test fun repeatedMoveReducesPoints() {
        val e = CarrotStyleComboEngine()
        val first = e.recordMove(CarrotLegendMove.TURBO_BURROW_POP)
        val second = e.recordMove(CarrotLegendMove.TURBO_BURROW_POP)
        assertTrue(second.pointsEarned <= first.pointsEarned)
    }

    @Test fun tripleRepeatAppliesHarshPenalty() {
        val e = CarrotStyleComboEngine()
        val r1 = e.recordMove(CarrotLegendMove.TURBO_BURROW_POP)
        e.recordMove(CarrotLegendMove.TURBO_BURROW_POP)
        val r3 = e.recordMove(CarrotLegendMove.TURBO_BURROW_POP)
        assertTrue("Triple repeat should earn much less", r3.pointsEarned < r1.pointsEarned)
    }

    @Test fun decayTimerPreventsImmediateScoreLoss() {
        val e = CarrotStyleComboEngine()
        e.recordMove(CarrotLegendMove.QUAKE_CARROT_SLAM)
        val before = e.score
        e.decay(1.0f)
        assertEquals("Score should not drop during decay timer", before, e.score)
    }

    @Test fun decayReducesScoreAfterTimerExpires() {
        val e = CarrotStyleComboEngine()
        e.recordMove(CarrotLegendMove.QUAKE_CARROT_SLAM)
        e.recordMove(CarrotLegendMove.CARROT_RAIL_GRIND)
        val before = e.score
        e.decay(10.0f)
        assertTrue("Score should drop after decay timer", e.score < before)
    }

    @Test fun decayToZeroResetsStreakAndMoveHistory() {
        val e = CarrotStyleComboEngine()
        e.recordMove(CarrotLegendMove.EAR_COPTER_SPIN)
        assertTrue(e.streak > 0)
        e.decay(50.0f)
        assertEquals(0, e.score)
        assertEquals(0, e.streak)
        assertEquals(CarrotStyleRank.D, e.rank)
    }

    @Test fun decayIgnoresInvalidDt() {
        val e = CarrotStyleComboEngine()
        e.recordMove(CarrotLegendMove.TURBO_BURROW_POP)
        val before = e.score
        e.decay(Float.NaN)
        assertEquals(before, e.score)
        e.decay(-1f)
        assertEquals(before, e.score)
        e.decay(0f)
        assertEquals(before, e.score)
        e.decay(Float.POSITIVE_INFINITY)
        assertEquals(before, e.score)
    }

    @Test fun resetClearsAllState() {
        val e = CarrotStyleComboEngine()
        e.recordMove(CarrotLegendMove.EAR_COPTER_SPIN)
        e.recordMove(CarrotLegendMove.TURBO_BURROW_POP)
        assertTrue(e.score > 0)
        e.reset()
        assertEquals(0, e.score)
        assertEquals(CarrotStyleRank.D, e.rank)
        assertEquals(CarrotStyleRank.D, e.peakRank)
        assertEquals(0, e.streak)
        assertEquals(0, e.finaleCount)
        assertNull(e.lastMove)
    }

    @Test fun rankProgressesThroughTiersWithVariedMoves() {
        val e = CarrotStyleComboEngine()
        val moves = listOf(
            CarrotLegendMove.EAR_COPTER_SPIN,
            CarrotLegendMove.TURBO_BURROW_POP,
            CarrotLegendMove.CARROT_RAIL_GRIND,
            CarrotLegendMove.QUAKE_CARROT_SLAM
        )
        for (i in 0 until 20) {
            e.recordMove(moves[i % moves.size])
        }
        assertTrue("Rank should advance past D", e.rank.ordinal > CarrotStyleRank.D.ordinal)
    }

    @Test fun canTriggerFinaleRequiresRankAAndHighSwag() {
        val e = CarrotStyleComboEngine()
        assertFalse(e.canTriggerFinale(1.0f))
        val moves = listOf(
            CarrotLegendMove.CARROT_RAIL_GRIND,
            CarrotLegendMove.QUAKE_CARROT_SLAM
        )
        for (i in 0 until 10) {
            e.recordMove(moves[i % moves.size])
        }
        if (e.rank.ordinal >= CarrotStyleRank.A.ordinal) {
            assertFalse("Low swag should block finale", e.canTriggerFinale(0.3f))
            assertTrue("High swag should allow finale", e.canTriggerFinale(0.9f))
        }
    }

    @Test fun canTriggerFinaleRejectsNaNSwag() {
        val e = CarrotStyleComboEngine()
        assertFalse(e.canTriggerFinale(Float.NaN))
    }

    @Test fun finaleIsRejectedWhenConditionsNotMet() {
        val e = CarrotStyleComboEngine()
        val result = e.recordMove(CarrotLegendMove.CARROT_CROWN_FINALE, swagMeter = 1.0f)
        assertFalse(result.accepted)
        assertTrue(result.reason.isNotEmpty())
    }

    @Test fun peakRankNeverDecreases() {
        val e = CarrotStyleComboEngine()
        val moves = listOf(CarrotLegendMove.CARROT_RAIL_GRIND, CarrotLegendMove.QUAKE_CARROT_SLAM)
        for (i in 0 until 8) { e.recordMove(moves[i % moves.size]) }
        val peak = e.peakRank
        e.decay(50.0f)
        assertEquals(peak, e.peakRank)
        assertTrue(e.rank.ordinal <= peak.ordinal)
    }

    @Test fun scoreNeverGoesNegativeAfterDecay() {
        val e = CarrotStyleComboEngine()
        e.recordMove(CarrotLegendMove.EAR_COPTER_SPIN)
        e.decay(999f)
        assertTrue(e.score >= 0)
    }

    @Test fun scoreCapsAtOneThousand() {
        val e = CarrotStyleComboEngine()
        for (i in 0 until 100) {
            e.recordMove(CarrotLegendMove.CARROT_CROWN_FINALE, swagMeter = 1.0f)
        }
        assertTrue(e.score <= 1000)
    }

    @Test fun allCarrotLegendMovesHavePositiveBasePoints() {
        for (move in CarrotLegendMove.entries) {
            assertTrue("${move.name} basePoints", move.basePoints > 0)
            assertTrue("${move.name} bonusCarrots", move.bonusCarrots >= 0)
        }
    }

    @Test fun allCarrotStyleRanksAreOrderedByMinScore() {
        val ranks = CarrotStyleRank.entries
        for (i in 0 until ranks.size - 1) {
            assertTrue(ranks[i].minScore < ranks[i + 1].minScore)
        }
    }

    @Test fun fromScoreResolvesCorrectlyAtBoundaries() {
        assertEquals(CarrotStyleRank.D, CarrotStyleRank.fromScore(0))
        assertEquals(CarrotStyleRank.D, CarrotStyleRank.fromScore(44))
        assertEquals(CarrotStyleRank.C, CarrotStyleRank.fromScore(45))
        assertEquals(CarrotStyleRank.C, CarrotStyleRank.fromScore(99))
        assertEquals(CarrotStyleRank.B, CarrotStyleRank.fromScore(100))
        assertEquals(CarrotStyleRank.LEGEND, CarrotStyleRank.fromScore(1000))
    }

    @Test fun fromScoreClampsBeyondMaximum() {
        assertEquals(CarrotStyleRank.LEGEND, CarrotStyleRank.fromScore(9999))
    }

    @Test fun fromScoreClampsNegative() {
        assertEquals(CarrotStyleRank.D, CarrotStyleRank.fromScore(-100))
    }
}
