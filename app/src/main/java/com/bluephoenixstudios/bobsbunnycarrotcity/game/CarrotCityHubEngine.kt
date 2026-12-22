package com.bluephoenixstudios.bobsbunnycarrotcity.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlayableHero
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class CityDistrict(val title: String, val centerX: Float, val centerZ: Float) {
    DOWNTOWN_PLAZA("Downtown Carrot City", 0f, 0f),
    BURROW_BOROUGH("Burrow Borough", -12f, -4f),
    NEON_RABBIT_DISTRICT("Neon Rabbit District", 12f, -10f),
    SPORTS_COMPLEX("Carrot City Street Court", 14f, 8f),
    COMPASS_OBSERVATORY("Golden Compass Observatory", -12f, 10f)
}

data class CityNpcEntity(
    val id: String,
    val name: String,
    val role: String,
    val x: Float,
    val z: Float,
    val greeting: String,
    val questRewardCarrots: Int,
    var talkedCount: Int = 0,
    var rewardClaimed: Boolean = false
)

data class CityCollectible(
    val id: String,
    val x: Float,
    val y: Float,
    val z: Float,
    val isGoldenShard: Boolean = false,
    var collected: Boolean = false
)

data class CityEnemy(
    val id: String,
    val name: String,
    var x: Float,
    var y: Float,
    var z: Float,
    val homeX: Float,
    val homeZ: Float,
    var vx: Float = 2.2f,
    var hp: Int = 45,
    val maxHp: Int = 45,
    var hitStunTimer: Float = 0f,
    var flattenedTimer: Float = 0f,
    var defeated: Boolean = false,
    var attackWindup: Float = 0f,
    var attackCooldown: Float = 0f,
    var attackFollowThrough: Float = 0f,
    var actualVx: Float = 0f
)

/**
 * Open-zone 3D Carrot City controller supporting camera rotation,
 * run/jump/burrow/slide traversal, NPC dialogue/quests, collectibles,
 * Chaos Chaos combo combat, Chaos Link partner AI/switching, Duo Finishers,
 * and entry into the Street Basketball Court.
 */
class CarrotCityHubEngine(
    initialPartner: PlayableHero = PlayableHero.ROXY_SPARKS,
    previouslyTalkedNpcIds: Set<String> = emptySet()
) {
    // Active character state (meters in 3D world space)
    var activeHero by mutableStateOf(PlayableHero.BOBS_BUNNY)
    var activePartner by mutableStateOf(initialPartner)
    var isControllingPartner by mutableStateOf(false)

    var playerX by mutableFloatStateOf(0f)
    var playerY by mutableFloatStateOf(0f)
    var playerZ by mutableFloatStateOf(2f)
    var playerVx by mutableFloatStateOf(0f)
    var playerVy by mutableFloatStateOf(0f)
    var playerVz by mutableFloatStateOf(0f)
    var facingYawDeg by mutableFloatStateOf(0f)

    // Partner 3D state
    var partnerX by mutableFloatStateOf(-2.2f)
    var partnerY by mutableFloatStateOf(0f)
    var partnerZ by mutableFloatStateOf(2.8f)
    var partnerVx = 0f
        private set
    private var partnerVy = 0f
    var partnerVz = 0f
        private set
    var partnerAssistTimer by mutableFloatStateOf(0f)
        private set
    var partnerAttackTimer by mutableFloatStateOf(0f)
        private set
    var duoAnimationTimer by mutableFloatStateOf(0f)
        private set
    private var bufferedAttack = false
    private var bufferedOutcome: CombatHitOutcome? = null
    private var assistTarget: CityEnemy? = null
    private var assistApproachRemaining = 0f
    var assistImpactCount by mutableIntStateOf(0)
        private set
    var partnerMoving by mutableStateOf(false)
        private set

    // Camera orbit controls
    var cameraYawDeg by mutableFloatStateOf(0f)
    var cameraPitchDeg by mutableFloatStateOf(20f)

    // Movement & traversal states
    var isGrounded by mutableStateOf(true)
    var jumpCount by mutableIntStateOf(0)
    var isBurrowing by mutableStateOf(false)
    var isSliding by mutableStateOf(false)
    var slideTimer by mutableFloatStateOf(0f)
    var isHelicopterGliding by mutableStateOf(false)

    // Directional input (-1f..1f)
    var inputMoveX by mutableFloatStateOf(0f)
    var inputMoveZ by mutableFloatStateOf(0f)
    var inputBurrowHeld by mutableStateOf(false)
    var inputJumpHeld by mutableStateOf(false)

    // Combat, Teamwork & Economy
    val combat = CartoonChaosCombatEngine()
    private val vitality = CityVitality()
    var playerHealth by mutableIntStateOf(CityVitality.MAX_HEALTH)
        private set
    val isDefeated: Boolean get() = playerHealth <= 0
    var hitReactionTimer by mutableFloatStateOf(0f)
        private set
    var receivedHitCount by mutableIntStateOf(0)
        private set
    var dodgeCooldown by mutableFloatStateOf(0f)
        private set
    var collectedCarrots by mutableIntStateOf(0)
    var collectedShards by mutableIntStateOf(0)
    var activeDialog by mutableStateOf<String?>(null)
    var statusBanner by mutableStateOf("Explore New Carrot City • Talk to NPCs • Enter the Street Court!")
    var currentDistrict by mutableStateOf(CityDistrict.DOWNTOWN_PLAZA)
    var isNearCourtPortal by mutableStateOf(false)
    var frameTick by mutableIntStateOf(0)

    val npcs = mutableStateListOf(
        CityNpcEntity(
            id = "npc_dj_turnip",
            name = "DJ Turnip-Beat",
            role = "Carrot City Radio",
            x = -3.5f,
            z = -2.0f,
            greeting = "Yo Bob! The Golden Compass is pulsing near the Street Court—show 'em that Chaos Link!",
            questRewardCarrots = 25
        ),
        CityNpcEntity(
            id = "npc_mayor_marrow",
            name = "Mayor Marrow",
            role = "Plaza Mayor",
            x = 3.8f,
            z = -3.2f,
            greeting = "Syndicate Scouts are prowling Burrow Borough! Clear 'em out and hit the Court Championship!",
            questRewardCarrots = 30
        ),
        CityNpcEntity(
            id = "npc_diggs_mole",
            name = "Diggs the Mole",
            role = "Burrow Chief",
            x = -11.5f,
            z = -3.5f,
            greeting = "Hold BURROW to tunnel under hazards, then pop up into a Burrow Breaker!",
            questRewardCarrots = 20
        ),
        CityNpcEntity(
            id = "npc_coach_parsnip",
            name = "Professor Parsnip",
            role = "Compass & Court Coach",
            x = 12.2f,
            z = 6.5f,
            greeting = "Step onto the Carrot City Street Court anytime for 2v2 Cosmic Court Chaos!",
            questRewardCarrots = 25
        )
    )

    init {
        // Existing saves already record rewarded conversations under these IDs.
        npcs.forEach { if (it.id in previouslyTalkedNpcIds) it.rewardClaimed = true }
    }

    val collectibles = mutableStateListOf(
        CityCollectible("c1", 2.5f, 0.5f, 0f),
        CityCollectible("c2", 5.0f, 0.5f, 1.5f),
        CityCollectible("c3", -6.0f, 0.5f, -1.5f),
        CityCollectible("c4", -10.5f, 0.5f, -4.5f),
        CityCollectible("c5", 10.0f, 0.5f, 4.0f),
        CityCollectible("c6", 13.5f, 0.5f, 7.5f),
        CityCollectible("s1", 0f, 1.8f, -6.5f, isGoldenShard = true),
        CityCollectible("s2", -12f, 1.2f, 10f, isGoldenShard = true)
    )

    val enemies = mutableStateListOf(
        CityEnemy("e1", "Sly Scout Fox", 6.5f, 0f, -2.5f, 6.5f, -2.5f),
        CityEnemy("e2", "Syndicate Sweeper", -8.0f, 0f, -3.0f, -8.0f, -3.0f),
        CityEnemy("e3", "Wrench Lookout", 10.5f, 0f, 4.5f, 10.5f, 4.5f)
    )

    fun rotateCamera(deltaYawDeg: Float, deltaPitchDeg: Float = 0f) {
        cameraYawDeg = (cameraYawDeg + deltaYawDeg) % 360f
        cameraPitchDeg = (cameraPitchDeg + deltaPitchDeg).coerceIn(8f, 52f)
    }

    fun resetCamera() {
        cameraYawDeg = 0f
        cameraPitchDeg = 20f
    }

    private fun actionLockReason(): String? = when {
        isDefeated -> "Recover at Plaza"
        duoAnimationTimer > 0f -> "Team Finish in progress"
        hitReactionTimer > 0f -> "Recover from hit"
        else -> null
    }

    fun jumpEligibility(): Pair<Boolean, String> {
        actionLockReason()?.let { return false to it }
        return if (isGrounded || jumpCount < 2) true to "Ready" else false to "No jumps remaining"
    }

    fun triggerJump(): Boolean {
        val (allowed, reason) = jumpEligibility()
        if (!allowed) { statusBanner = reason; return false }
        isBurrowing = false
        isSliding = false
        slideTimer = 0f
        if (isGrounded || jumpCount < 2) {
            playerVy = if (jumpCount == 0) 9.8f else 8.6f
            isGrounded = false
            jumpCount += 1
            statusBanner = if (jumpCount == 1) "HOP!" else "DOUBLE HOP!"
            return true
        }
        return false
    }

    fun dodgeEligibility(): Pair<Boolean, String> {
        actionLockReason()?.let { return false to it }
        return when {
            !isGrounded -> false to "Land before dodging"
            isBurrowing -> false to "Release Burrow first"
            dodgeCooldown > 0f -> false to "Dodge cooling down"
            combat.recoveryTimer > 0f -> false to "Finish the current attack"
            else -> true to "Ready"
        }
    }

    fun triggerSlide(): Boolean {
        val (allowed, reason) = dodgeEligibility()
        if (!allowed) { statusBanner = reason; return false }
        if (allowed) {
            isSliding = true
            slideTimer = 0.45f
            dodgeCooldown = 0.9f
            combat.triggerDodge()
            val rad = Math.toRadians(facingYawDeg.toDouble())
            playerVx = sin(rad).toFloat() * 11.5f
            playerVz = cos(rad).toFloat() * 11.5f
            statusBanner = "SLIDE / DODGE!"
            return true
        }
        return false
    }

    fun triggerComboAttack(): CombatHitOutcome =
        executeAttack(if (!isGrounded) CombatMoveKind.AIR_COMBO else combat.nextGroundComboMove())

    fun triggerHeavyAttack(): CombatHitOutcome = executeAttack(CombatMoveKind.HEAVY_STRIKE)

    private fun executeAttack(move: CombatMoveKind): CombatHitOutcome {
        val blocked = actionLockReason() ?: when {
            isSliding -> "Finish dodging"
            move == CombatMoveKind.HEAVY_STRIKE && !isGrounded -> "Land before Heavy"
            else -> null
        }
        if (blocked != null) {
            statusBanner = blocked
            return CombatHitOutcome(false, move, 0, combat.comboCount, combat.chaosMultiplier(), 1f, blocked)
        }
        val nearest = nearestCombatTarget()
        val outcome = combat.executeMove(move, isGrounded, nearest != null)
        if (outcome.accepted && nearest != null) {
            facingYawDeg = Math.toDegrees(kotlin.math.atan2((nearest.x-playerX).toDouble(), (nearest.z-playerZ).toDouble())).toFloat()
            applyHitToEnemy(nearest, outcome.damageDealt, move.launchVy)
            statusBanner = "${move.label}! ${outcome.comboCount}x CHAOS (${outcome.damageDealt} DMG)"
        } else if (outcome.accepted) {
            statusBanner = "${move.label} • Out of range"
        }
        return outcome
    }

    /** One action may be buffered near the end of recovery; spam cannot queue a string of hits. */
    fun requestComboAttack(): CombatHitOutcome? {
        if (!isDefeated && hitReactionTimer <= 0f && combat.recoveryTimer in 0.000001f..0.12f && duoAnimationTimer <= 0f) {
            bufferedAttack = true
            statusBanner = "Attack buffered"
            return null
        }
        return triggerComboAttack()
    }

    fun consumeBufferedOutcome(): CombatHitOutcome? = bufferedOutcome.also { bufferedOutcome = null }

    fun cancelBufferedAttack() {
        bufferedAttack = false
        bufferedOutcome = null
    }

    fun assistEligibility(): Pair<Boolean, String> {
        if (isDefeated) return false to "Recover at Plaza"
        if (duoAnimationTimer > 0f) return false to "Team Finish in progress"
        if (assistTarget != null) return false to "Assist approaching"
        if (partnerAssistTimer > 0f) return false to "Assist cooldown"
        if (findAssistTarget() == null) return false to "No reachable enemy in assist range"
        return true to "Ready"
    }

    private fun clearContact(x:Float,y:Float,z:Float, enemy:CityEnemy): Boolean =
        CityWorldCollision.clearCombatSegment(
            CityWorldCollision.Point(x,y+1f,z), CityWorldCollision.Point(enemy.x,enemy.y+1f,enemy.z)
        )

    private fun findAssistTarget(): CityEnemy? = enemies.filter {
        !it.defeated && hypot(it.x - playerX, it.z - playerZ) <= 7f &&
            hypot(it.x - partnerX, it.z - partnerZ) <= 9f && abs(it.y - partnerY) <= 2f &&
            clearContact(partnerX,partnerY,partnerZ,it)
    }.minByOrNull { hypot(it.x - partnerX, it.z - partnerZ) }

    fun triggerPartnerAssist(): Boolean {
        val (allowed, reason) = assistEligibility()
        if (!allowed) {
            statusBanner = reason
            return false
        }
        val target = findAssistTarget() ?: return false
        assistTarget = target
        assistApproachRemaining = 1.35f
        partnerAssistTimer = 2.2f
        statusBanner = "Assist incoming!"
        // Damage and energy are granted only when the real follower reaches the enemy.
        return true
    }

    fun switchEligibility(): Pair<Boolean, String> {
        actionLockReason()?.let { return false to it }
        if (combat.recoveryTimer > 0f && combat.currentMove != CombatMoveKind.DODGE_STRIKE) {
            return false to "Finish the current attack"
        }
        return true to "Ready"
    }

    fun switchActiveControl(): Boolean {
        val (allowed, reason) = switchEligibility()
        if (!allowed) { statusBanner = reason; return false }
        cancelBufferedAttack()
        assistTarget = null
        partnerAttackTimer = 0f
        isControllingPartner = !isControllingPartner
        // Swapping while airborne previously moved the player horizontal coordinates but not the vertical state.
        val tmpX = playerX; val tmpZ = playerZ; val tmpY = playerY
        val tmpVx = playerVx; val tmpVy = playerVy; val tmpVz = playerVz
        playerX = partnerX; playerZ = partnerZ; playerY = partnerY
        playerVx = partnerVx; playerVy = partnerVy; playerVz = partnerVz
        partnerX = tmpX; partnerZ = tmpZ; partnerY = tmpY
        partnerVx = tmpVx; partnerVy = tmpVy; partnerVz = tmpVz
        isGrounded = playerY <= 0f; jumpCount = if (isGrounded) 0 else 1
        isBurrowing = false; isSliding = false; slideTimer = 0f; isHelicopterGliding = false
        activeHero = if (isControllingPartner) activePartner else PlayableHero.BOBS_BUNNY
        statusBanner = "Switched to ${activeHero.displayName}!"
        return true
    }

    fun preferredFinisher(): DuoFinisherType = when (activePartner) {
            PlayableHero.BRICK_BADGER -> DuoFinisherType.BURROW_BREAKER
            PlayableHero.ROXY_SPARKS -> DuoFinisherType.CARROT_CANNONBALL
            PlayableHero.REFORMED_DON_FOXONE -> DuoFinisherType.ROYAL_ROAST
            PlayableHero.GOLDEN_BOBS_CHAMPION -> DuoFinisherType.CARROT_CITY_CATACLYSM
            else -> DuoFinisherType.DOUBLE_TROUBLE
        }

    private fun finisherTargets(finisher: DuoFinisherType) = enemies.filter {
        !it.defeated && hypot(it.x - playerX, it.z - playerZ) <= finisher.radiusMeters &&
            abs(it.y - playerY) <= 3.5f && clearContact(playerX,playerY,playerZ,it)
    }

    fun finisherEligibility(finisher: DuoFinisherType = preferredFinisher()): Pair<Boolean, String> {
        actionLockReason()?.let { return false to it }
        if (!isGrounded) return false to "Land before Team Finish"
        if (isBurrowing || isSliding) return false to "Finish the current movement"
        if (assistTarget != null || partnerAttackTimer > 0f) return false to "Wait for partner assist"
        return combat.canExecuteFinisher(finisher, activePartner,
            hypot(partnerX - playerX, partnerZ - playerZ), finisherTargets(finisher).size)
    }

    fun triggerDuoFinisher(preferred: DuoFinisherType? = null): DuoFinisherOutcome {
        val finisher = preferred ?: preferredFinisher()
        val (allowed, reason) = finisherEligibility(finisher)
        if (!allowed) {
            statusBanner = reason
            return DuoFinisherOutcome(false, finisher, 0, 0, 0, reason)
        }
        val inRange = finisherTargets(finisher)
        val partnerDist = hypot(partnerX - playerX, partnerZ - playerZ)
        val outcome = combat.executeDuoFinisher(finisher, activePartner, partnerDist, inRange.size)
        if (outcome.executed) {
            cancelBufferedAttack()
            duoAnimationTimer = 0.8f
            playerVx = 0f; playerVz = 0f
            collectedCarrots += outcome.bonusCarrots
            for (e in inRange) {
                applyHitToEnemy(e, finisher.baseDamage, finisher.launchVy, flatten = finisher.flattensArmor)
            }
            statusBanner = "DUO FINISHER: ${finisher.displayName}! (${inRange.size} hit, +${outcome.bonusCarrots} 🥕)"
        } else {
            statusBanner = outcome.reason
        }
        return outcome
    }

    fun interactWithNearestNpc(): CityNpcEntity? {
        if (isDefeated) return null
        val npc = npcs.minByOrNull { hypot(it.x - playerX, it.z - playerZ) } ?: return null
        if (hypot(npc.x - playerX, npc.z - playerZ) > 4.2f) {
            statusBanner = "Move closer to an NPC to talk!"
            return null
        }
        npc.talkedCount += 1
        if (!npc.rewardClaimed) {
            npc.rewardClaimed = true
            collectedCarrots += npc.questRewardCarrots
            combat.addTeamworkEnergy(0.20f)
            activeDialog = "${npc.name} (${npc.role}): \"${npc.greeting}\" (+${npc.questRewardCarrots} 🥕)"
        } else {
            activeDialog = "${npc.name}: \"${npc.greeting}\""
        }
        return npc
    }

    fun nearestCombatTarget(): CityEnemy? = enemies.filter {
        !it.defeated && abs(it.y - playerY) <= 2f && hypot(it.x - playerX, it.z - playerZ) <= 3.6f &&
            clearContact(playerX,playerY,playerZ,it)
    }.minByOrNull { hypot(it.x - playerX, it.z - playerZ) }

    private fun applyHitToEnemy(enemy: CityEnemy, damage: Int, launchVy: Float, flatten: Boolean = false) {
        enemy.hp = (enemy.hp - damage).coerceAtLeast(0)
        enemy.hitStunTimer = 0.75f
        enemy.attackWindup = 0f
        enemy.attackFollowThrough = 0f
        enemy.attackCooldown = maxOf(enemy.attackCooldown, 0.6f)
        if (flatten) enemy.flattenedTimer = 2.0f
        if (launchVy > 0f) enemy.y = (enemy.y + launchVy * 0.15f).coerceAtMost(3.5f)
        if (enemy.hp <= 0) {
            enemy.defeated = true
            collectedCarrots += 10
        }
    }

    /** Checkpoint recovery keeps previously collected items, defeated enemies and claimed NPC rewards. */
    fun recoverAtPlaza(): Boolean {
        if (!isDefeated) return false
        vitality.recoverAtCheckpoint()
        playerHealth = vitality.health
        playerX = 0f; playerY = 0f; playerZ = 2f
        partnerX = -2.2f; partnerY = 0f; partnerZ = 2.8f
        partnerVx = 0f; partnerVy = 0f; partnerVz = 0f
        playerVx = 0f; playerVy = 0f; playerVz = 0f
        inputMoveX = 0f; inputMoveZ = 0f
        inputJumpHeld = false; inputBurrowHeld = false
        isGrounded = true; jumpCount = 0; isSliding = false; slideTimer = 0f
        isBurrowing = false; isHelicopterGliding = false
        hitReactionTimer = 0f; dodgeCooldown = 0f
        combat.interruptCombo()
        cancelBufferedAttack()
        assistTarget = null; partnerAttackTimer = 0f; duoAnimationTimer = 0f
        resetCamera()
        enemies.forEach { it.attackWindup = 0f; it.attackFollowThrough = 0f; it.attackCooldown = 1f }
        statusBanner = "Recovered at the Plaza"
        return true
    }

    fun step(rawDt: Float) {
        if (!rawDt.isFinite() || rawDt <= 0f || isDefeated) return
        val dt = rawDt.coerceIn(0.001f, 0.05f)
        frameTick += 1
        vitality.step(dt)
        hitReactionTimer = (hitReactionTimer - dt).coerceAtLeast(0f)
        dodgeCooldown = (dodgeCooldown - dt).coerceAtLeast(0f)
        combat.step(dt)
        if (bufferedAttack && combat.recoveryTimer <= 0f) {
            bufferedAttack = false
            bufferedOutcome = triggerComboAttack()
        }

        if (partnerAssistTimer > 0f) partnerAssistTimer = (partnerAssistTimer - dt).coerceAtLeast(0f)
        if (partnerAttackTimer > 0f) partnerAttackTimer = (partnerAttackTimer - dt).coerceAtLeast(0f)
        if (duoAnimationTimer > 0f) duoAnimationTimer = (duoAnimationTimer - dt).coerceAtLeast(0f)
        assistApproachRemaining = (assistApproachRemaining - dt).coerceAtLeast(0f)
        if (assistTarget?.defeated == true || (assistTarget != null && assistApproachRemaining <= 0f)) {
            assistTarget = null
            statusBanner = "Assist ended: no contact"
        }

        // Transform directional input by camera yaw so controls match camera view
        val yawRad = Math.toRadians(cameraYawDeg.toDouble())
        val inputLength = hypot(inputMoveX, inputMoveZ).coerceAtLeast(1f)
        val inputX = inputMoveX / inputLength
        val inputZ = inputMoveZ / inputLength
        val worldInX = inputX * cos(yawRad).toFloat() - inputZ * sin(yawRad).toFloat()
        val worldInZ = inputX * sin(yawRad).toFloat() + inputZ * cos(yawRad).toFloat()

        val movementLocked = duoAnimationTimer > 0f || hitReactionTimer > 0f
        isBurrowing = !movementLocked && inputBurrowHeld && isGrounded
        if (movementLocked) {
            playerVx = 0f; playerVz = 0f
            isSliding = false; slideTimer = 0f
        }
        if (slideTimer > 0f) {
            slideTimer = (slideTimer - dt).coerceAtLeast(0f)
            if (slideTimer == 0f) isSliding = false
        }

        if (!movementLocked && !isSliding) {
            val speed = if (isBurrowing) 6.2f else 8.4f
            playerVx = worldInX * speed
            playerVz = worldInZ * speed
        }

        if (abs(playerVx) > 0.2f || abs(playerVz) > 0.2f) {
            facingYawDeg = Math.toDegrees(kotlin.math.atan2(playerVx.toDouble(), playerVz.toDouble())).toFloat()
        }

        val (nextX,nextZ)=CityWorldCollision.slide(playerX,playerZ,
            (playerX + playerVx * dt).coerceIn(-24f,24f),
            (playerZ + playerVz * dt).coerceIn(-18f,18f),playerY)
        if(nextX==playerX && playerVx!=0f)playerVx=0f
        if(nextZ==playerZ && playerVz!=0f)playerVz=0f
        playerX=nextX;playerZ=nextZ

        // Vertical jump / Helicopter Ears glide physics
        if (!isGrounded) {
            isHelicopterGliding = !movementLocked && inputJumpHeld && playerVy < 0f
            val gravity = if (isHelicopterGliding) 6.5f else 24.0f
            playerVy -= gravity * dt
            playerY += playerVy * dt
            if (playerY <= 0f) {
                playerY = 0f
                playerVy = 0f
                isGrounded = true
                jumpCount = 0
                isHelicopterGliding = false
            }
        }

        // Real Partner AI follow & hazard spacing (no teleportation)
        val target = assistTarget
        val desiredPartnerX = (target?.x ?: (playerX - 1.8f)).coerceIn(-24f, 24f)
        val desiredPartnerZ = (target?.z ?: (playerZ + 1.4f)).coerceIn(-18f, 18f)
        val pdx = desiredPartnerX - partnerX
        val pdz = desiredPartnerZ - partnerZ
        val pDist = hypot(pdx, pdz)
        partnerVx = 0f; partnerVz = 0f
        partnerMoving = pDist > (if (target != null) 1.4f else 0.4f) &&
            partnerAttackTimer <= 0f && duoAnimationTimer <= 0f
        if (partnerMoving) {
            val stepSpeed = ((if (target != null) 10f else 7.2f) * dt).coerceAtMost(pDist)
            val (nextPartnerX,nextPartnerZ)=CityWorldCollision.slide(partnerX,partnerZ,
                partnerX+(pdx/pDist)*stepSpeed,partnerZ+(pdz/pDist)*stepSpeed,partnerY)
            partnerMoving=nextPartnerX!=partnerX||nextPartnerZ!=partnerZ
            partnerVx=(nextPartnerX-partnerX)/dt; partnerVz=(nextPartnerZ-partnerZ)/dt
            partnerX=nextPartnerX;partnerZ=nextPartnerZ
        }

        if (partnerY > 0f || partnerVy > 0f) {
            partnerVy -= 24f * dt
            partnerY = (partnerY + partnerVy * dt).coerceAtLeast(0f)
            if(partnerY == 0f) partnerVy = 0f
        }
        if (target != null && !target.defeated &&
            hypot(target.x - partnerX, target.z - partnerZ) <= 1.8f &&
            abs(target.y - partnerY) <= 1.5f && clearContact(partnerX,partnerY,partnerZ,target)) {
            assistTarget = null
            partnerAttackTimer = 0.45f
            partnerMoving = false
            applyHitToEnemy(target, 22, 4.2f)
            combat.addTeamworkEnergy(0.14f)
            assistImpactCount += 1
            statusBanner = "ASSIST HIT! +14% Teamwork"
        }

        // Collectibles pickup
        for (c in collectibles) {
            if (!c.collected && hypot(c.x - playerX, c.z - playerZ) < 1.6f && abs(c.y - playerY) < 2.2f) {
                c.collected = true
                if (c.isGoldenShard) {
                    collectedShards += 1
                    collectedCarrots += 10
                    statusBanner = "GOLDEN SHARD FOUND! 🌟"
                } else {
                    collectedCarrots += 1
                }
                combat.addTeamworkEnergy(0.06f)
            }
        }

        // Patrol, readable windup, actual contact, then a bounded cooldown. A
        // hit interrupts windup. A slide/airborne miss cannot generate damage.
        for (e in enemies) {
            e.actualVx=0f
            if (e.defeated || isDefeated) continue
            if (e.y > 0f) e.y = (e.y - 6.0f * dt).coerceAtLeast(0f)
            e.attackCooldown = (e.attackCooldown - dt).coerceAtLeast(0f)
            e.attackFollowThrough = (e.attackFollowThrough - dt).coerceAtLeast(0f)
            if (e.flattenedTimer > 0f) e.flattenedTimer = (e.flattenedTimer - dt).coerceAtLeast(0f)
            if (e.hitStunTimer > 0f || e.flattenedTimer > 0f) {
                e.hitStunTimer = (e.hitStunTimer - dt).coerceAtLeast(0f)
                e.attackWindup = 0f
                continue
            }
            val distance = hypot(e.x - playerX, e.z - playerZ)
            val vertical = abs(e.y - playerY)
            if (e.attackWindup > 0f) {
                e.attackWindup = (e.attackWindup - dt).coerceAtLeast(0f)
                if (e.attackWindup == 0f) {
                    e.attackCooldown = 1.25f
                    e.attackFollowThrough = 0.25f
                    val damage = if (clearContact(playerX,playerY,playerZ,e))
                        vitality.hit(12, distance, vertical, combat.dodgeInvulnTimer > 0f) else 0
                    if (damage > 0) {
                        playerHealth = vitality.health
                        receivedHitCount += 1
                        hitReactionTimer = 0.22f
                        combat.interruptCombo()
                        cancelBufferedAttack()
                        statusBanner = if (isDefeated) "Team down — Recover at Plaza" else "${e.name} hit • -$damage HP"
                        if (isDefeated) {
                            inputMoveX = 0f; inputMoveZ = 0f
                            inputBurrowHeld = false; inputJumpHeld = false
                            assistTarget = null
                        }
                    }
                }
            } else if (e.attackCooldown <= 0f && distance <= 2.6f && vertical <= 1.35f && clearContact(playerX,playerY,playerZ,e)) {
                e.attackWindup = 0.40f
                statusBanner = "${e.name} winding up — Dodge!"
            } else if (distance > 2.6f && e.attackFollowThrough <= 0f) {
                val nextX = CityWorldCollision.slide(e.x,e.z,e.x+e.vx*dt,e.z,e.y).first
                if(nextX == e.x) e.vx = -e.vx
                e.actualVx=(nextX-e.x)/dt
                e.x = nextX
                if (e.x > e.homeX + 3.2f) e.vx = -abs(e.vx)
                if (e.x < e.homeX - 3.2f) e.vx = abs(e.vx)
            }
        }

        // District & Street Basketball Court portal detection
        currentDistrict = CityDistrict.entries.minByOrNull { hypot(it.centerX - playerX, it.centerZ - playerZ) }
            ?: CityDistrict.DOWNTOWN_PLAZA
        isNearCourtPortal = hypot(
            CityDistrict.SPORTS_COMPLEX.centerX - playerX,
            CityDistrict.SPORTS_COMPLEX.centerZ - playerZ
        ) < 4.5f
    }
}
