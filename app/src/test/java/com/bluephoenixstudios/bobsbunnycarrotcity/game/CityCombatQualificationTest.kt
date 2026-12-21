package com.bluephoenixstudios.bobsbunnycarrotcity.game

import org.junit.Assert.*
import org.junit.Test

class CityCombatQualificationTest {
    private fun advance(city: CarrotCityHubEngine, frames: Int) {
        repeat(frames) { city.step(0.05f) }
    }

    private fun isolatedEnemy(city: CarrotCityHubEngine, x: Float, z: Float): CityEnemy {
        city.enemies.clear()
        return CityEnemy("qualification", "Qualification target", x, 0f, z, x, z, vx = 0f,
            hp = 200, maxHp = 200).also { city.enemies.add(it) }
    }

    @Test fun realComboRetainsSequenceAfterRecoveryAndDeniesSpam() {
        val combat = CartoonChaosCombatEngine()
        assertTrue(combat.executeMove(CombatMoveKind.LIGHT_1, true, true).accepted)
        assertFalse(combat.executeMove(CombatMoveKind.LIGHT_2, true, true).accepted)
        assertEquals(1, combat.comboCount)
        repeat(3) { combat.step(0.05f) }
        assertEquals(CombatMoveKind.LIGHT_2, combat.nextGroundComboMove())
        assertTrue(combat.executeMove(combat.nextGroundComboMove(), true, true).accepted)
        repeat(4) { combat.step(0.05f) }
        assertEquals(CombatMoveKind.LIGHT_3, combat.nextGroundComboMove())
        assertTrue(combat.executeMove(combat.nextGroundComboMove(), true, true).accepted)
        assertEquals(3, combat.comboCount)
    }

    @Test fun bufferedAttackHitsOnlyOnceAndAtActualExecution() {
        val city = CarrotCityHubEngine()
        val enemy = isolatedEnemy(city, 0f, 3f)
        enemy.hitStunTimer = 5f
        assertTrue(city.triggerComboAttack().accepted)
        val afterJab = enemy.hp
        advance(city, 1)
        repeat(5) { assertNull(city.requestComboAttack()) }
        assertEquals(afterJab, enemy.hp)
        advance(city, 3)
        val next = city.consumeBufferedOutcome()
        assertNotNull(next)
        assertEquals(CombatMoveKind.LIGHT_2, next!!.move)
        assertEquals(afterJab - next.damageDealt, enemy.hp)
        assertNull(city.consumeBufferedOutcome())
    }

    @Test fun assistApproachesAndOnlyAwardsOnContact() {
        val city = CarrotCityHubEngine()
        val enemy = isolatedEnemy(city, 2f, 2f)
        enemy.hitStunTimer = 5f
        val startX = city.partnerX
        val startEnergy = city.combat.teamworkEnergy
        assertTrue(city.triggerPartnerAssist())
        assertFalse(city.triggerPartnerAssist())
        assertEquals(startX, city.partnerX, .0001f)
        assertEquals(200, enemy.hp)
        assertEquals(startEnergy, city.combat.teamworkEnergy, .0001f)
        advance(city, 20)
        assertEquals(178, enemy.hp)
        assertEquals(1, city.assistImpactCount)
        assertEquals(startEnergy + .14f, city.combat.teamworkEnergy, .001f)
        assertFalse(city.triggerPartnerAssist())
    }

    @Test fun teamFinishRequiresActualTargetAndDebitsOnce() {
        val city = CarrotCityHubEngine()
        city.enemies.clear()
        assertFalse(city.finisherEligibility().first)
        val energy = city.combat.teamworkEnergy
        assertFalse(city.triggerDuoFinisher().executed)
        assertEquals(energy, city.combat.teamworkEnergy, .0001f)
        val enemy = isolatedEnemy(city, 1f, 2f)
        assertTrue(city.finisherEligibility().first)
        val result = city.triggerDuoFinisher()
        assertTrue(result.executed)
        assertEquals(200-58, enemy.hp)
        assertEquals(energy - .55f, city.combat.teamworkEnergy, .001f)
        assertFalse(city.triggerDuoFinisher().executed)
        assertEquals(200-58, enemy.hp)
    }

    @Test fun teamFinishLocksActorMovementAndActionsUntilAnimationCompletes() {
        val city = CarrotCityHubEngine()
        val enemy = isolatedEnemy(city, 1f, 2f)
        val hero = city.activeHero
        val startX = city.playerX
        val startZ = city.playerZ
        assertTrue(city.triggerDuoFinisher().executed)
        val hp = enemy.hp
        val energy = city.combat.teamworkEnergy
        city.inputMoveX = 1f
        city.inputBurrowHeld = true
        assertFalse(city.triggerJump())
        assertFalse(city.triggerSlide())
        assertFalse(city.switchActiveControl())
        assertFalse(city.triggerComboAttack().accepted)
        assertFalse(city.triggerHeavyAttack().accepted)
        advance(city, 5)
        assertEquals(startX, city.playerX, .0001f)
        assertEquals(startZ, city.playerZ, .0001f)
        assertEquals(hero, city.activeHero)
        assertEquals(hp, enemy.hp)
        assertEquals(energy, city.combat.teamworkEnergy, .0001f)
        assertFalse(city.isBurrowing)
        city.inputBurrowHeld = false
        advance(city, 15)
        assertTrue(city.playerX > startX)
        assertTrue(city.switchActiveControl())
        assertNotEquals(hero, city.activeHero)
    }

    @Test fun airborneTeamFinishCannotSpendEnergyOrDamageEnemy() {
        val city = CarrotCityHubEngine()
        val enemy = isolatedEnemy(city, 1f, 2f)
        assertTrue(city.triggerJump())
        val energy = city.combat.teamworkEnergy
        assertFalse(city.finisherEligibility().first)
        assertFalse(city.triggerDuoFinisher().executed)
        assertEquals(200, enemy.hp)
        assertEquals(energy, city.combat.teamworkEnergy, .0001f)
    }

    @Test fun activeAttackCannotBeTransferredToAnotherHero() {
        val city = CarrotCityHubEngine()
        val enemy = isolatedEnemy(city, 1f, 2f)
        val hero = city.activeHero
        assertTrue(city.triggerComboAttack().accepted)
        val hp = enemy.hp
        assertFalse(city.switchActiveControl())
        assertEquals(hero, city.activeHero)
        assertEquals(hp, enemy.hp)
        advance(city, 4)
        assertTrue(city.switchActiveControl())
        assertNotEquals(hero, city.activeHero)
    }

    @Test fun telegraphedEnemyContactAndWhiff() {
        val city = CarrotCityHubEngine()
        val enemy = isolatedEnemy(city, 1f, 2f)
        city.step(.05f)
        assertTrue(enemy.attackWindup > 0f)
        assertEquals(100, city.playerHealth)
        advance(city, 10)
        assertEquals(88, city.playerHealth)
        assertEquals(1, city.receivedHitCount)
        val evade = CarrotCityHubEngine()
        val attacker = isolatedEnemy(evade, 1f, 2f)
        evade.step(.05f)
        assertTrue(attacker.attackWindup > 0f)
        evade.playerX = -10f
        advance(evade, 10)
        assertEquals(100, evade.playerHealth)
    }

    @Test fun combatDoesNotCrossBuildingAndSwapPreservesAirVelocity() {
        assertFalse(CityWorldCollision.clearCombatSegment(
            CityWorldCollision.Point(3f,1f,6f), CityWorldCollision.Point(9f,1f,6f)))
        assertTrue(CityWorldCollision.clearCombatSegment(
            CityWorldCollision.Point(3f,1f,3f), CityWorldCollision.Point(9f,1f,3f)))
        val city = CarrotCityHubEngine()
        city.playerY = 2f; city.playerVy = 5f; city.isGrounded = false
        city.switchActiveControl()
        assertEquals(0f, city.playerVy, 0f)
        city.switchActiveControl()
        assertEquals(2f, city.playerY, 0f)
        assertEquals(5f, city.playerVy, 0f)
    }

    @Test fun defeatedPartyRecoversWithoutResettingEarnedProgress() {
        val city = CarrotCityHubEngine()
        val enemy = isolatedEnemy(city, 1f, 2f)
        city.collectedCarrots = 19
        advance(city, 400)
        assertTrue(city.isDefeated)
        assertEquals(0, city.playerHealth)
        assertFalse(city.triggerJump())
        assertTrue(city.recoverAtPlaza())
        assertEquals(100, city.playerHealth)
        assertEquals(19, city.collectedCarrots)
        assertEquals(200, enemy.hp)
        assertFalse(city.recoverAtPlaza())
    }

    @Test fun priorRewardedNpcDoesNotMintAgain() {
        val known = CarrotCityHubEngine(previouslyTalkedNpcIds = setOf("npc_dj_turnip"))
        known.playerX = -3.5f; known.playerZ = -2f
        assertNotNull(known.interactWithNearestNpc())
        assertEquals(0, known.collectedCarrots)
        val fresh = CarrotCityHubEngine()
        fresh.playerX = -3.5f; fresh.playerZ = -2f
        assertNotNull(fresh.interactWithNearestNpc())
        assertEquals(25, fresh.collectedCarrots)
        fresh.interactWithNearestNpc()
        assertEquals(25, fresh.collectedCarrots)
    }

    @Test fun finishedCourtRejectsActionsAndRematchResetsIdentityAndState() {
        val court = CosmicCourtEngine(matchDurationSeconds = .05f)
        val originalId = court.matchId
        court.homeScore = 2
        court.step(.05f)
        assertEquals(CourtMatchState.FINISHED, court.matchState)
        val energy = court.teamworkEnergy
        assertFalse(court.triggerCrossover())
        assertFalse(court.triggerPassOrAlleyOop())
        assertFalse(court.triggerShot())
        assertFalse(court.triggerStealOrBlock())
        assertFalse(court.switchControlledTeammate())
        assertEquals(0, court.controlledPlayerIndex)
        assertEquals(energy, court.teamworkEnergy, 0f)
        assertTrue(court.startRematch())
        assertNotEquals(originalId, court.matchId)
        assertEquals(CourtMatchState.ACTIVE, court.matchState)
        assertEquals(0, court.homeScore)
        assertEquals(0, court.awayScore)
        assertEquals("bob", court.ballOwnerId)
        assertEquals(.05f, court.timeRemainingSeconds, .0001f)
        assertFalse(court.startRematch())
    }
}
