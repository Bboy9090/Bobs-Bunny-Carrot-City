package com.bluephoenixstudios.bobsbunnycarrotcity.game

import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlayableHero

enum class CombatMoveKind(
    val label: String,
    val baseDamage: Int,
    val hitStunSec: Float,
    val recoverySec: Float,
    val launchVy: Float = 0f,
    val knockbackVx: Float = 4.5f,
    val swagGain: Float = 0.08f,
    val teamworkGain: Float = 0.10f,
    val isAerial: Boolean = false
) {
    LIGHT_1("Jab Hop", 12, 0.35f, 0.14f, 0f, 3.0f, 0.06f, 0.08f),
    LIGHT_2("Spin Kick", 16, 0.40f, 0.16f, 0f, 4.0f, 0.08f, 0.10f),
    LIGHT_3("Carrot Uppercut", 24, 0.65f, 0.24f, 7.2f, 5.5f, 0.14f, 0.14f),
    LAUNCHER("Ears Sky-Flip", 20, 0.70f, 0.22f, 8.5f, 2.5f, 0.12f, 0.14f),
    HEAVY_STRIKE("Mallet Bonk", 32, 0.80f, 0.34f, 2.0f, 8.5f, 0.16f, 0.16f),
    AIR_COMBO("Aerial Spin-Kick", 18, 0.45f, 0.18f, 2.5f, 5.0f, 0.12f, 0.12f, isAerial = true),
    GROUND_FINISHER("Meteor Slam", 36, 0.85f, 0.32f, 0f, 9.0f, 0.18f, 0.18f),
    BURROW_UPPERCUT("Burrow Blitz Launch", 28, 0.75f, 0.22f, 9.2f, 4.0f, 0.18f, 0.16f),
    TROLL_COUNTER("Troll Counter", 34, 0.90f, 0.20f, 4.5f, 9.5f, 0.24f, 0.22f),
    DODGE_STRIKE("Slide Counter", 20, 0.50f, 0.16f, 2.0f, 6.0f, 0.14f, 0.12f)
}

enum class DuoFinisherType(
    val id: String,
    val displayName: String,
    val requiredPartner: PlayableHero?,
    val teamworkCost: Float,
    val cooldownSec: Float,
    val baseDamage: Int,
    val radiusMeters: Float,
    val launchVy: Float,
    val flattensArmor: Boolean,
    val grantsInvulnSec: Float,
    val bonusCarrots: Int,
    val description: String
) {
    BURROW_BREAKER(
        id = "finisher_burrow_breaker",
        displayName = "Burrow Breaker",
        requiredPartner = PlayableHero.BRICK_BADGER,
        teamworkCost = 0.60f,
        cooldownSec = 6.0f,
        baseDamage = 65,
        radiusMeters = 6.5f,
        launchVy = 10.5f,
        flattensArmor = true,
        grantsInvulnSec = 1.6f,
        bonusCarrots = 8,
        description = "Bob burrows underneath while Brick triggers a seismic armor-crushing eruption."
    ),
    CARROT_CANNONBALL(
        id = "finisher_carrot_cannonball",
        displayName = "Carrot Cannonball",
        requiredPartner = PlayableHero.ROXY_SPARKS,
        teamworkCost = 0.55f,
        cooldownSec = 5.5f,
        baseDamage = 58,
        radiusMeters = 7.5f,
        launchVy = 6.5f,
        flattensArmor = false,
        grantsInvulnSec = 1.4f,
        bonusCarrots = 10,
        description = "Roxy slingshots Bob via holo-grapple into a high-velocity ricochet blitz."
    ),
    DOUBLE_TROUBLE(
        id = "finisher_double_trouble",
        displayName = "Double Trouble",
        requiredPartner = null,
        teamworkCost = 0.50f,
        cooldownSec = 5.0f,
        baseDamage = 52,
        radiusMeters = 5.5f,
        launchVy = 5.5f,
        flattensArmor = false,
        grantsInvulnSec = 1.2f,
        bonusCarrots = 6,
        description = "Synchronized pincer barrage from opposite sides that extends Chaos Chain."
    ),
    ULTIMATE_TROLL(
        id = "finisher_ultimate_troll",
        displayName = "Ultimate Troll",
        requiredPartner = null,
        teamworkCost = 0.70f,
        cooldownSec = 7.0f,
        baseDamage = 62,
        radiusMeters = 6.0f,
        launchVy = 8.0f,
        flattensArmor = true,
        grantsInvulnSec = 2.0f,
        bonusCarrots = 12,
        description = "Painted fake-tunnel trap + giant anvil drop that flattens enemies into accordions."
    ),
    CHAOS_CYCLONE(
        id = "finisher_chaos_cyclone",
        displayName = "Chaos Cyclone",
        requiredPartner = PlayableHero.ROXY_SPARKS,
        teamworkCost = 0.65f,
        cooldownSec = 6.5f,
        baseDamage = 64,
        radiusMeters = 7.0f,
        launchVy = 9.0f,
        flattensArmor = false,
        grantsInvulnSec = 1.6f,
        bonusCarrots = 9,
        description = "Dual-spin Helicopter Ears + Gadget Vortex pulls enemies inward and launches them."
    ),
    ROYAL_ROAST(
        id = "finisher_royal_roast",
        displayName = "Royal Roast",
        requiredPartner = PlayableHero.REFORMED_DON_FOXONE,
        teamworkCost = 0.75f,
        cooldownSec = 7.5f,
        baseDamage = 74,
        radiusMeters = 7.5f,
        launchVy = 7.0f,
        flattensArmor = true,
        grantsInvulnSec = 1.8f,
        bonusCarrots = 14,
        description = "Don Foxone's golden steamroller horn blasts foes into Bob's aerial alley-oop bonk."
    ),
    CARROT_CITY_CATACLYSM(
        id = "finisher_carrot_city_cataclysm",
        displayName = "Carrot City Cataclysm",
        requiredPartner = PlayableHero.GOLDEN_BOBS_CHAMPION,
        teamworkCost = 0.90f,
        cooldownSec = 9.0f,
        baseDamage = 95,
        radiusMeters = 9.0f,
        launchVy = 11.5f,
        flattensArmor = true,
        grantsInvulnSec = 2.5f,
        bonusCarrots = 20,
        description = "24K Golden Crown overdrive beam + synchronized shockwave across the arena."
    )
}

data class CombatHitOutcome(
    val accepted: Boolean,
    val move: CombatMoveKind,
    val damageDealt: Int,
    val comboCount: Int,
    val chaosMultiplier: Int,
    val antiSpamFactor: Float,
    val reason: String = ""
)

data class DuoFinisherOutcome(
    val executed: Boolean,
    val finisher: DuoFinisherType,
    val enemiesHit: Int,
    val totalDamage: Int,
    val bonusCarrots: Int,
    val reason: String = ""
)

/**
 * Deterministic combo-graph combat engine with legal transitions, anti-spam
 * diminishing returns, Chaos Chain scaling, and synchronized Duo Finishers.
 */
class CartoonChaosCombatEngine {
    var comboCount: Int = 0
        private set
    var comboResetTimer: Float = 0f
        private set
    var recoveryTimer: Float = 0f
        private set
    var currentMove: CombatMoveKind? = null
        private set
    var dodgeInvulnTimer: Float = 0f
        private set
    var parryWindowTimer: Float = 0f
        private set
    var teamworkEnergy: Float = 0.55f // 0f..1f
        private set

    private val actionWindow = CombatActionWindow()
    private val recentMoves = ArrayDeque<CombatMoveKind>(4)
    private val finisherCooldowns = HashMap<DuoFinisherType, Float>()

    fun step(dt: Float) {
        val safeDt = if (dt.isFinite()) dt.coerceIn(0f, 0.1f) else 0f
        actionWindow.step(safeDt)
        if (recoveryTimer > 0f) {
            recoveryTimer = (recoveryTimer - safeDt).coerceAtLeast(0f)
            if (recoveryTimer == 0f) currentMove = null
        }
        if (dodgeInvulnTimer > 0f) dodgeInvulnTimer = (dodgeInvulnTimer - safeDt).coerceAtLeast(0f)
        if (parryWindowTimer > 0f) parryWindowTimer = (parryWindowTimer - safeDt).coerceAtLeast(0f)
        if (comboResetTimer > 0f) {
            comboResetTimer = (comboResetTimer - safeDt).coerceAtLeast(0f)
            if (comboResetTimer == 0f) comboCount = 0
        }
        val keys = finisherCooldowns.keys.toList()
        for (k in keys) {
            val rem = (finisherCooldowns[k] ?: 0f) - safeDt
            if (rem <= 0f) finisherCooldowns.remove(k) else finisherCooldowns[k] = rem
        }
    }

    fun interruptCombo() {
        currentMove = null
        recoveryTimer = 0f
        comboCount = 0
        comboResetTimer = 0f
        actionWindow.reset()
        recentMoves.clear()
    }

    fun triggerDodge() {
        actionWindow.reset()
        dodgeInvulnTimer = 0.35f
        recoveryTimer = 0.12f
        currentMove = CombatMoveKind.DODGE_STRIKE
    }

    fun triggerParry() {
        parryWindowTimer = 0.30f
        recoveryTimer = 0.15f
    }

    fun addTeamworkEnergy(amount: Float) {
        if (amount.isFinite() && amount > 0f) {
            teamworkEnergy = (teamworkEnergy + amount).coerceIn(0f, 1f)
        }
    }

    private fun lightIndex(move: CombatMoveKind): Int = when (move) {
        CombatMoveKind.LIGHT_1 -> 1
        CombatMoveKind.LIGHT_2 -> 2
        CombatMoveKind.LIGHT_3 -> 3
        else -> 0
    }

    fun nextGroundComboMove(): CombatMoveKind = when (actionWindow.nextLight()) {
        2 -> CombatMoveKind.LIGHT_2
        3 -> CombatMoveKind.LIGHT_3
        else -> CombatMoveKind.LIGHT_1
    }

    fun isLegalTransition(next: CombatMoveKind, isGrounded: Boolean): Boolean =
        actionWindow.permits(lightIndex(next), recoveryTimer, next.isAerial, isGrounded)


    fun executeMove(
        requestedMove: CombatMoveKind,
        isGrounded: Boolean,
        hasTargetInRange: Boolean
    ): CombatHitOutcome {
        if (!isLegalTransition(requestedMove, isGrounded)) {
            return CombatHitOutcome(
                accepted = false,
                move = requestedMove,
                damageDealt = 0,
                comboCount = comboCount,
                chaosMultiplier = chaosMultiplier(),
                antiSpamFactor = 1f,
                reason = "Illegal combo transition or recovery active"
            )
        }

        currentMove = requestedMove
        recoveryTimer = requestedMove.recoverySec
        actionWindow.accepted(lightIndex(requestedMove), recoveryTimer)

        if (!hasTargetInRange) {
            return CombatHitOutcome(
                accepted = true,
                move = requestedMove,
                damageDealt = 0,
                comboCount = comboCount,
                chaosMultiplier = chaosMultiplier(),
                antiSpamFactor = 1f,
                reason = "Whiffed attack"
            )
        }

        var repeats = 0
        for (i in recentMoves.indices.reversed()) {
            if (recentMoves[i] == requestedMove) repeats++ else break
        }
        if (recentMoves.size >= 4) recentMoves.removeFirst()
        recentMoves.addLast(requestedMove)

        // Prevent single-move spam abuse via diminishing returns
        val antiSpamFactor = when (repeats) {
            0 -> 1.0f
            1 -> 0.75f
            2 -> 0.50f
            else -> 0.30f
        }

        comboCount += 1
        comboResetTimer = 2.6f
        val mult = chaosMultiplier()
        val dmg = ((requestedMove.baseDamage * antiSpamFactor) * (1f + (mult - 1) * 0.15f))
            .toInt()
            .coerceAtLeast(1)

        addTeamworkEnergy(requestedMove.teamworkGain * antiSpamFactor)

        return CombatHitOutcome(
            accepted = true,
            move = requestedMove,
            damageDealt = dmg,
            comboCount = comboCount,
            chaosMultiplier = mult,
            antiSpamFactor = antiSpamFactor
        )
    }

    fun canExecuteFinisher(
        finisher: DuoFinisherType,
        activePartner: PlayableHero,
        partnerDistanceMeters: Float,
        enemiesInRange: Int
    ): Pair<Boolean, String> {
        if (recoveryTimer > 0f) return false to "Finish the current attack"
        if (!partnerDistanceMeters.isFinite()) return false to "Partner unavailable"
        val cd = finisherCooldowns[finisher] ?: 0f
        if (cd > 0f) return false to "Finisher on cooldown (${"%.1f".format(cd)}s)"
        if (teamworkEnergy < finisher.teamworkCost) return false to "Need ${(finisher.teamworkCost * 100).toInt()}% Teamwork Energy"
        if (finisher.requiredPartner != null && finisher.requiredPartner != activePartner) {
            return false to "Requires ${finisher.requiredPartner.displayName} as active partner"
        }
        if (partnerDistanceMeters > 8.0f) return false to "Partner too far (${"%.1f".format(partnerDistanceMeters)}m)"
        if (enemiesInRange <= 0) return false to "No enemies in finisher radius"
        return true to "Ready"
    }

    fun executeDuoFinisher(
        finisher: DuoFinisherType,
        activePartner: PlayableHero,
        partnerDistanceMeters: Float,
        enemiesInRange: Int
    ): DuoFinisherOutcome {
        val (ok, reason) = canExecuteFinisher(finisher, activePartner, partnerDistanceMeters, enemiesInRange)
        if (!ok) {
            return DuoFinisherOutcome(false, finisher, 0, 0, 0, reason)
        }
        teamworkEnergy = (teamworkEnergy - finisher.teamworkCost).coerceIn(0f, 1f)
        finisherCooldowns[finisher] = finisher.cooldownSec
        dodgeInvulnTimer = maxOf(dodgeInvulnTimer, finisher.grantsInvulnSec)
        // Both actors play available cast/strike clips for this bounded recovery window.
        currentMove = CombatMoveKind.HEAVY_STRIKE
        recoveryTimer = 0.8f
        actionWindow.reset()
        comboCount += enemiesInRange * 2
        comboResetTimer = 3.2f
        val totalDamage = finisher.baseDamage * enemiesInRange
        return DuoFinisherOutcome(
            executed = true,
            finisher = finisher,
            enemiesHit = enemiesInRange,
            totalDamage = totalDamage,
            bonusCarrots = finisher.bonusCarrots
        )
    }

    fun chaosMultiplier(): Int = when {
        comboCount >= 12 -> 4
        comboCount >= 7 -> 3
        comboCount >= 3 -> 2
        else -> 1
    }
}
