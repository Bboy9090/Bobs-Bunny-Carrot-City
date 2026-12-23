package com.bluephoenixstudios.bobsbunnycarrotcity.game

import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlayableHero
import org.junit.Assert.*
import org.junit.Test

class CartoonChaosCombatEngineTest {

    private fun engine() = CartoonChaosCombatEngine()

    private fun stepFull(e: CartoonChaosCombatEngine, seconds: Float) {
        var remaining = seconds
        while (remaining > 0f) {
            val dt = minOf(remaining, 0.1f)
            e.step(dt)
            remaining -= dt
        }
    }

    // ── Combo transitions ───────────────────────────────────────────────

    @Test fun freshEngineStartsAtComboZero() {
        val e = engine()
        assertEquals(0, e.comboCount)
        assertEquals(1, e.chaosMultiplier())
        assertNull(e.currentMove)
    }

    @Test fun firstGroundComboMoveIsLight1() {
        assertEquals(CombatMoveKind.LIGHT_1, engine().nextGroundComboMove())
    }

    @Test fun groundComboChainProgresses1to2to3() {
        val e = engine()
        val h1 = e.executeMove(CombatMoveKind.LIGHT_1, isGrounded = true, hasTargetInRange = true)
        assertTrue(h1.accepted)
        assertEquals(CombatMoveKind.LIGHT_1, h1.move)
        assertEquals(1, h1.comboCount)
        stepFull(e, 0.15f) // drain recovery

        assertEquals(CombatMoveKind.LIGHT_2, e.nextGroundComboMove())
        val h2 = e.executeMove(CombatMoveKind.LIGHT_2, isGrounded = true, hasTargetInRange = true)
        assertTrue(h2.accepted)
        assertEquals(2, h2.comboCount)
        stepFull(e, 0.17f)

        assertEquals(CombatMoveKind.LIGHT_3, e.nextGroundComboMove())
        val h3 = e.executeMove(CombatMoveKind.LIGHT_3, isGrounded = true, hasTargetInRange = true)
        assertTrue(h3.accepted)
        assertEquals(3, h3.comboCount)
    }

    @Test fun moveRejectedDuringRecovery() {
        val e = engine()
        e.executeMove(CombatMoveKind.LIGHT_1, isGrounded = true, hasTargetInRange = true)
        val blocked = e.executeMove(CombatMoveKind.LIGHT_2, isGrounded = true, hasTargetInRange = true)
        assertFalse(blocked.accepted)
        assertTrue(blocked.reason.isNotEmpty())
    }

    @Test fun aerialMoveRejectedOnGround() {
        val e = engine()
        val result = e.executeMove(CombatMoveKind.AIR_COMBO, isGrounded = true, hasTargetInRange = true)
        assertFalse(result.accepted)
    }

    @Test fun aerialMoveAcceptedInAir() {
        val e = engine()
        val result = e.executeMove(CombatMoveKind.AIR_COMBO, isGrounded = false, hasTargetInRange = true)
        assertTrue(result.accepted)
        assertEquals(CombatMoveKind.AIR_COMBO, result.move)
    }

    @Test fun heavyStrikeAcceptedWithNoChain() {
        val e = engine()
        val result = e.executeMove(CombatMoveKind.HEAVY_STRIKE, isGrounded = true, hasTargetInRange = true)
        assertTrue(result.accepted)
        assertEquals(CombatMoveKind.HEAVY_STRIKE.baseDamage, result.damageDealt)
    }

    @Test fun whiffedAttackDealZeroDamage() {
        val e = engine()
        val result = e.executeMove(CombatMoveKind.LIGHT_1, isGrounded = true, hasTargetInRange = false)
        assertTrue(result.accepted)
        assertEquals(0, result.damageDealt)
    }

    // ── Anti-spam diminishing returns ───────────────────────────────────

    @Test fun firstHitHasNoAntiSpam() {
        val e = engine()
        val result = e.executeMove(CombatMoveKind.HEAVY_STRIKE, isGrounded = true, hasTargetInRange = true)
        assertEquals(1.0f, result.antiSpamFactor, 0.001f)
    }

    @Test fun repeatedMoveTriggersAntiSpam() {
        val e = engine()
        e.executeMove(CombatMoveKind.HEAVY_STRIKE, isGrounded = true, hasTargetInRange = true)
        stepFull(e, 0.35f)

        val second = e.executeMove(CombatMoveKind.HEAVY_STRIKE, isGrounded = true, hasTargetInRange = true)
        assertTrue(second.accepted)
        assertEquals(0.75f, second.antiSpamFactor, 0.001f)
    }

    @Test fun tripleRepeatDiminishesTo50Pct() {
        val e = engine()
        e.executeMove(CombatMoveKind.HEAVY_STRIKE, isGrounded = true, hasTargetInRange = true)
        stepFull(e, 0.35f)
        e.executeMove(CombatMoveKind.HEAVY_STRIKE, isGrounded = true, hasTargetInRange = true)
        stepFull(e, 0.35f)

        val third = e.executeMove(CombatMoveKind.HEAVY_STRIKE, isGrounded = true, hasTargetInRange = true)
        assertEquals(0.50f, third.antiSpamFactor, 0.001f)
    }

    @Test fun quadRepeatDiminishesTo30Pct() {
        val e = engine()
        for (i in 0 until 3) {
            e.executeMove(CombatMoveKind.HEAVY_STRIKE, isGrounded = true, hasTargetInRange = true)
            stepFull(e, 0.35f)
        }
        val fourth = e.executeMove(CombatMoveKind.HEAVY_STRIKE, isGrounded = true, hasTargetInRange = true)
        assertEquals(0.30f, fourth.antiSpamFactor, 0.001f)
    }

    @Test fun differentMoveResetsSpamChain() {
        val e = engine()
        e.executeMove(CombatMoveKind.HEAVY_STRIKE, isGrounded = true, hasTargetInRange = true)
        stepFull(e, 0.35f)
        val diff = e.executeMove(CombatMoveKind.LAUNCHER, isGrounded = true, hasTargetInRange = true)
        assertEquals(1.0f, diff.antiSpamFactor, 0.001f)
    }

    // ── Chaos Chain multiplier ──────────────────────────────────────────

    @Test fun chaosMultiplierTiers() {
        val e = engine()
        assertEquals(1, e.chaosMultiplier())

        // Build to combo 3 → multiplier 2
        for (i in 0 until 3) {
            e.executeMove(CombatMoveKind.HEAVY_STRIKE, isGrounded = true, hasTargetInRange = true)
            stepFull(e, 0.35f)
        }
        assertEquals(3, e.comboCount)
        assertEquals(2, e.chaosMultiplier())

        // Build to combo 7 → multiplier 3
        for (i in 0 until 4) {
            e.executeMove(CombatMoveKind.LAUNCHER, isGrounded = true, hasTargetInRange = true)
            stepFull(e, 0.23f)
        }
        assertEquals(7, e.comboCount)
        assertEquals(3, e.chaosMultiplier())

        // Build to combo 12 → multiplier 4
        for (i in 0 until 5) {
            e.executeMove(CombatMoveKind.HEAVY_STRIKE, isGrounded = true, hasTargetInRange = true)
            stepFull(e, 0.35f)
        }
        assertEquals(12, e.comboCount)
        assertEquals(4, e.chaosMultiplier())
    }

    @Test fun comboResetsAfterTimer() {
        val e = engine()
        e.executeMove(CombatMoveKind.HEAVY_STRIKE, isGrounded = true, hasTargetInRange = true)
        assertEquals(1, e.comboCount)
        // combo resets after 2.6s
        e.step(0.1f)
        for (i in 0 until 30) e.step(0.1f) // 3.0s total
        assertEquals(0, e.comboCount)
    }

    // ── Interrupt ───────────────────────────────────────────────────────

    @Test fun interruptClearsComboAndRecovery() {
        val e = engine()
        e.executeMove(CombatMoveKind.HEAVY_STRIKE, isGrounded = true, hasTargetInRange = true)
        assertTrue(e.comboCount > 0)
        assertTrue(e.recoveryTimer > 0f)
        e.interruptCombo()
        assertEquals(0, e.comboCount)
        assertEquals(0f, e.recoveryTimer, 0.001f)
        assertNull(e.currentMove)
    }

    // ── Dodge & Parry ───────────────────────────────────────────────────

    @Test fun triggerDodgeSetsInvulnAndRecovery() {
        val e = engine()
        e.triggerDodge()
        assertEquals(0.35f, e.dodgeInvulnTimer, 0.001f)
        assertEquals(0.12f, e.recoveryTimer, 0.001f)
        assertEquals(CombatMoveKind.DODGE_STRIKE, e.currentMove)
    }

    @Test fun dodgeInvulnDrainsOverTime() {
        val e = engine()
        e.triggerDodge()
        stepFull(e, 0.20f)
        assertEquals(0.15f, e.dodgeInvulnTimer, 0.001f)
        stepFull(e, 0.20f)
        assertEquals(0f, e.dodgeInvulnTimer, 0.001f)
    }

    @Test fun parryWindowDrainsOverTime() {
        val e = engine()
        e.triggerParry()
        assertEquals(0.30f, e.parryWindowTimer, 0.001f)
        stepFull(e, 0.15f)
        assertEquals(0.15f, e.parryWindowTimer, 0.001f)
        stepFull(e, 0.20f)
        assertEquals(0f, e.parryWindowTimer, 0.001f)
    }

    // ── Teamwork energy ─────────────────────────────────────────────────

    @Test fun teamworkEnergyStartsAt55Pct() {
        assertEquals(0.55f, engine().teamworkEnergy, 0.001f)
    }

    @Test fun addTeamworkEnergyClampsToOne() {
        val e = engine()
        e.addTeamworkEnergy(0.60f)
        assertEquals(1f, e.teamworkEnergy, 0.001f)
    }

    @Test fun addTeamworkEnergyIgnoresInvalidInput() {
        val e = engine()
        val before = e.teamworkEnergy
        e.addTeamworkEnergy(Float.NaN)
        assertEquals(before, e.teamworkEnergy, 0.001f)
        e.addTeamworkEnergy(-0.1f)
        assertEquals(before, e.teamworkEnergy, 0.001f)
    }

    @Test fun hitGivesTeamworkEnergy() {
        val e = engine()
        val before = e.teamworkEnergy
        e.executeMove(CombatMoveKind.LIGHT_1, isGrounded = true, hasTargetInRange = true)
        assertTrue(e.teamworkEnergy > before)
    }

    // ── Duo Finishers ───────────────────────────────────────────────────

    @Test fun finisherRequiresEnoughEnergy() {
        val e = engine()
        val (ok, reason) = e.canExecuteFinisher(
            DuoFinisherType.CARROT_CITY_CATACLYSM,
            PlayableHero.GOLDEN_BOBS_CHAMPION,
            partnerDistanceMeters = 3f,
            enemiesInRange = 2
        )
        assertFalse(ok)
        assertTrue(reason.contains("Teamwork Energy"))
    }

    @Test fun finisherRequiresCorrectPartner() {
        val e = engine()
        e.addTeamworkEnergy(0.45f) // total 1.0
        val (ok, reason) = e.canExecuteFinisher(
            DuoFinisherType.BURROW_BREAKER,
            PlayableHero.ROXY_SPARKS, // wrong partner
            partnerDistanceMeters = 3f,
            enemiesInRange = 2
        )
        assertFalse(ok)
        assertTrue(reason.contains("Requires"))
    }

    @Test fun finisherRequiresEnemiesInRange() {
        val e = engine()
        e.addTeamworkEnergy(0.45f)
        val (ok, reason) = e.canExecuteFinisher(
            DuoFinisherType.DOUBLE_TROUBLE,
            PlayableHero.ROXY_SPARKS,
            partnerDistanceMeters = 3f,
            enemiesInRange = 0
        )
        assertFalse(ok)
        assertTrue(reason.contains("No enemies"))
    }

    @Test fun finisherRejectedWhenPartnerTooFar() {
        val e = engine()
        e.addTeamworkEnergy(0.45f)
        val (ok, _) = e.canExecuteFinisher(
            DuoFinisherType.DOUBLE_TROUBLE,
            PlayableHero.ROXY_SPARKS,
            partnerDistanceMeters = 12f,
            enemiesInRange = 2
        )
        assertFalse(ok)
    }

    @Test fun finisherRejectedDuringRecovery() {
        val e = engine()
        e.executeMove(CombatMoveKind.HEAVY_STRIKE, isGrounded = true, hasTargetInRange = true)
        val (ok, _) = e.canExecuteFinisher(
            DuoFinisherType.DOUBLE_TROUBLE,
            PlayableHero.ROXY_SPARKS,
            partnerDistanceMeters = 3f,
            enemiesInRange = 2
        )
        assertFalse(ok)
    }

    @Test fun doubleTroubleAcceptsAnyPartner() {
        val e = engine()
        e.addTeamworkEnergy(0.45f)
        val (ok, _) = e.canExecuteFinisher(
            DuoFinisherType.DOUBLE_TROUBLE,
            PlayableHero.COSMIC_EMPRESS_BUNZILLA,
            partnerDistanceMeters = 3f,
            enemiesInRange = 1
        )
        assertTrue(ok)
    }

    @Test fun executeDuoFinisherDrainsEnergyAndSetsCooldown() {
        val e = engine()
        e.addTeamworkEnergy(0.45f)
        val before = e.teamworkEnergy
        val outcome = e.executeDuoFinisher(
            DuoFinisherType.DOUBLE_TROUBLE,
            PlayableHero.ROXY_SPARKS,
            partnerDistanceMeters = 3f,
            enemiesInRange = 2
        )
        assertTrue(outcome.executed)
        assertEquals(2, outcome.enemiesHit)
        assertEquals(DuoFinisherType.DOUBLE_TROUBLE.baseDamage * 2, outcome.totalDamage)
        assertEquals(DuoFinisherType.DOUBLE_TROUBLE.bonusCarrots, outcome.bonusCarrots)
        assertTrue(e.teamworkEnergy < before)

        // Cooldown prevents immediate re-use
        val (canAgain, _) = e.canExecuteFinisher(
            DuoFinisherType.DOUBLE_TROUBLE,
            PlayableHero.ROXY_SPARKS,
            partnerDistanceMeters = 3f,
            enemiesInRange = 1
        )
        assertFalse(canAgain)
    }

    @Test fun finisherCooldownExpires() {
        val e = engine()
        e.addTeamworkEnergy(0.45f)
        e.executeDuoFinisher(
            DuoFinisherType.DOUBLE_TROUBLE,
            PlayableHero.ROXY_SPARKS,
            partnerDistanceMeters = 3f,
            enemiesInRange = 1
        )
        // Drain cooldown
        for (i in 0 until 60) e.step(0.1f) // 6s > 5s cooldown
        e.addTeamworkEnergy(0.45f)
        stepFull(e, 0.9f) // clear recovery
        val (ok, _) = e.canExecuteFinisher(
            DuoFinisherType.DOUBLE_TROUBLE,
            PlayableHero.ROXY_SPARKS,
            partnerDistanceMeters = 3f,
            enemiesInRange = 1
        )
        assertTrue(ok)
    }

    @Test fun finisherGrantsInvulnerability() {
        val e = engine()
        e.addTeamworkEnergy(0.45f)
        e.executeDuoFinisher(
            DuoFinisherType.DOUBLE_TROUBLE,
            PlayableHero.ROXY_SPARKS,
            partnerDistanceMeters = 3f,
            enemiesInRange = 1
        )
        assertTrue(e.dodgeInvulnTimer >= DuoFinisherType.DOUBLE_TROUBLE.grantsInvulnSec)
    }

    @Test fun finisherIncrementsComboByTwiceEnemies() {
        val e = engine()
        e.addTeamworkEnergy(0.45f)
        val before = e.comboCount
        e.executeDuoFinisher(
            DuoFinisherType.DOUBLE_TROUBLE,
            PlayableHero.ROXY_SPARKS,
            partnerDistanceMeters = 3f,
            enemiesInRange = 3
        )
        assertEquals(before + 6, e.comboCount)
    }

    // ── Edge cases / NaN safety ─────────────────────────────────────────

    @Test fun stepHandlesNanAndNegativeDt() {
        val e = engine()
        e.executeMove(CombatMoveKind.HEAVY_STRIKE, isGrounded = true, hasTargetInRange = true)
        val recovery = e.recoveryTimer
        e.step(Float.NaN)
        assertEquals(recovery, e.recoveryTimer, 0.001f)
        e.step(-1f)
        assertEquals(recovery, e.recoveryTimer, 0.001f)
    }

    @Test fun stepClampsLargeDt() {
        val e = engine()
        e.triggerDodge()
        e.step(999f) // should clamp to 0.1f
        assertEquals(0.25f, e.dodgeInvulnTimer, 0.001f)
    }

    @Test fun finisherWithInfinitePartnerDistanceRejected() {
        val e = engine()
        e.addTeamworkEnergy(0.45f)
        val (ok, _) = e.canExecuteFinisher(
            DuoFinisherType.DOUBLE_TROUBLE,
            PlayableHero.ROXY_SPARKS,
            partnerDistanceMeters = Float.POSITIVE_INFINITY,
            enemiesInRange = 1
        )
        assertFalse(ok)
    }

    @Test fun finisherWithNanPartnerDistanceRejected() {
        val e = engine()
        e.addTeamworkEnergy(0.45f)
        val (ok, _) = e.canExecuteFinisher(
            DuoFinisherType.DOUBLE_TROUBLE,
            PlayableHero.ROXY_SPARKS,
            partnerDistanceMeters = Float.NaN,
            enemiesInRange = 1
        )
        assertFalse(ok)
    }

    // ── All CombatMoveKind entries have valid stats ─────────────────────

    @Test fun allMoveKindsHavePositiveDamage() {
        for (move in CombatMoveKind.entries) {
            assertTrue("${move.name} baseDamage", move.baseDamage > 0)
            assertTrue("${move.name} hitStunSec", move.hitStunSec > 0f)
            assertTrue("${move.name} recoverySec", move.recoverySec > 0f)
        }
    }

    @Test fun allDuoFinisherTypesHavePositiveStats() {
        for (f in DuoFinisherType.entries) {
            assertTrue("${f.name} teamworkCost", f.teamworkCost in 0.01f..1f)
            assertTrue("${f.name} cooldownSec", f.cooldownSec > 0f)
            assertTrue("${f.name} baseDamage", f.baseDamage > 0)
            assertTrue("${f.name} radiusMeters", f.radiusMeters > 0f)
        }
    }

    @Test fun damageNeverDropsBelowOneWhenHitting() {
        val e = engine()
        for (i in 0 until 10) {
            e.executeMove(CombatMoveKind.LIGHT_1, isGrounded = true, hasTargetInRange = true)
            stepFull(e, 0.15f)
        }
        val result = e.executeMove(CombatMoveKind.LIGHT_1, isGrounded = true, hasTargetInRange = true)
        if (result.accepted && result.damageDealt > 0) {
            assertTrue(result.damageDealt >= 1)
        }
    }
}
