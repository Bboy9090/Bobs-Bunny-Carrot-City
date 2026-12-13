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
    var defeated: Boolean = false
)

/**
 * Open-zone 3D Carrot City controller supporting camera rotation,
 * run/jump/burrow/slide traversal, NPC dialogue/quests, collectibles,
 * Chaos Chaos combo combat, Chaos Link partner AI/switching, Duo Finishers,
 * and entry into the Street Basketball Court.
 */
class CarrotCityHubEngine(
    initialPartner: PlayableHero = PlayableHero.ROXY_SPARKS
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
    var partnerAssistTimer by mutableFloatStateOf(0f)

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
        CityEnemy("e3", "Wrench Lookout", 8.5f, 0f, 4.5f, 8.5f, 4.5f)
    )

    fun rotateCamera(deltaYawDeg: Float, deltaPitchDeg: Float = 0f) {
        cameraYawDeg = (cameraYawDeg + deltaYawDeg) % 360f
        cameraPitchDeg = (cameraPitchDeg + deltaPitchDeg).coerceIn(8f, 52f)
    }

    fun resetCamera() {
        cameraYawDeg = 0f
        cameraPitchDeg = 20f
    }

    fun triggerJump() {
        isBurrowing = false
        isSliding = false
        if (isGrounded || jumpCount < 2) {
            playerVy = if (jumpCount == 0) 9.8f else 8.6f
            isGrounded = false
            jumpCount += 1
            statusBanner = if (jumpCount == 1) "HOP!" else "DOUBLE HOP!"
        }
    }

    fun triggerSlide() {
        if (isGrounded && !isBurrowing) {
            isSliding = true
            slideTimer = 0.45f
            val rad = Math.toRadians(facingYawDeg.toDouble())
            playerVx = sin(rad).toFloat() * 11.5f
            playerVz = cos(rad).toFloat() * 11.5f
            statusBanner = "CARTOON SLIDE!"
        }
    }

    fun triggerComboAttack(): CombatHitOutcome {
        val move = if (!isGrounded) CombatMoveKind.AIR_COMBO else combat.nextGroundComboMove()
        val nearest = findNearestEnemy(3.6f)
        val outcome = combat.executeMove(move, isGrounded, nearest != null)
        if (outcome.accepted && nearest != null) {
            applyHitToEnemy(nearest, outcome.damageDealt, move.launchVy)
            statusBanner = "${move.label}! ${outcome.comboCount}x CHAOS (${outcome.damageDealt} DMG)"
        } else if (outcome.accepted) {
            statusBanner = "${move.label}!"
        }
        return outcome
    }

    fun triggerPartnerAssist(): Boolean {
        val nearest = findNearestEnemy(7.0f)
        partnerAssistTimer = 0.8f
        combat.addTeamworkEnergy(0.14f)
        if (nearest != null) {
            // Partner dashes in from their real position toward enemy
            partnerX = (nearest.x - 1.2f).coerceIn(-24f, 24f)
            partnerZ = nearest.z
            applyHitToEnemy(nearest, 22, 4.2f)
            statusBanner = "${activePartner.displayName} ASSIST! +14% Teamwork"
            return true
        }
        statusBanner = "${activePartner.displayName} READY!"
        return false
    }

    fun switchActiveControl() {
        isControllingPartner = !isControllingPartner
        val tmpX = playerX; val tmpZ = playerZ
        playerX = partnerX; playerZ = partnerZ
        partnerX = tmpX; partnerZ = tmpZ
        activeHero = if (isControllingPartner) activePartner else PlayableHero.BOBS_BUNNY
        statusBanner = "Switched to ${activeHero.displayName}!"
    }

    fun triggerDuoFinisher(preferred: DuoFinisherType? = null): DuoFinisherOutcome {
        val finisher = preferred ?: when (activePartner) {
            PlayableHero.BRICK_BADGER -> DuoFinisherType.BURROW_BREAKER
            PlayableHero.ROXY_SPARKS -> DuoFinisherType.CARROT_CANNONBALL
            PlayableHero.REFORMED_DON_FOXONE -> DuoFinisherType.ROYAL_ROAST
            PlayableHero.GOLDEN_BOBS_CHAMPION -> DuoFinisherType.CARROT_CITY_CATACLYSM
            else -> DuoFinisherType.DOUBLE_TROUBLE
        }
        val inRange = enemies.filter { !it.defeated && hypot(it.x - playerX, it.z - playerZ) <= finisher.radiusMeters }
        val partnerDist = hypot(partnerX - playerX, partnerZ - playerZ)
        val outcome = combat.executeDuoFinisher(finisher, activePartner, partnerDist, inRange.size)
        if (outcome.executed) {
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

    private fun findNearestEnemy(maxDist: Float): CityEnemy? {
        return enemies
            .filter { !it.defeated }
            .minByOrNull { hypot(it.x - playerX, it.z - playerZ) }
            ?.takeIf { hypot(it.x - playerX, it.z - playerZ) <= maxDist }
    }

    private fun applyHitToEnemy(enemy: CityEnemy, damage: Int, launchVy: Float, flatten: Boolean = false) {
        enemy.hp = (enemy.hp - damage).coerceAtLeast(0)
        enemy.hitStunTimer = 0.75f
        if (flatten) enemy.flattenedTimer = 2.0f
        if (launchVy > 0f) enemy.y = (enemy.y + launchVy * 0.15f).coerceAtMost(3.5f)
        if (enemy.hp <= 0) {
            enemy.defeated = true
            collectedCarrots += 10
        }
    }

    fun step(rawDt: Float) {
        val dt = rawDt.coerceIn(0.001f, 0.05f)
        frameTick += 1
        combat.step(dt)

        if (partnerAssistTimer > 0f) {
            partnerAssistTimer = (partnerAssistTimer - dt).coerceAtLeast(0f)
        }

        // Transform directional input by camera yaw so controls match camera view
        val yawRad = Math.toRadians(cameraYawDeg.toDouble())
        val worldInX = inputMoveX * cos(yawRad).toFloat() - inputMoveZ * sin(yawRad).toFloat()
        val worldInZ = inputMoveX * sin(yawRad).toFloat() + inputMoveZ * cos(yawRad).toFloat()

        isBurrowing = inputBurrowHeld && isGrounded
        if (slideTimer > 0f) {
            slideTimer = (slideTimer - dt).coerceAtLeast(0f)
            if (slideTimer == 0f) isSliding = false
        }

        if (!isSliding) {
            val speed = if (isBurrowing) 6.2f else 8.4f
            playerVx = worldInX * speed
            playerVz = worldInZ * speed
        }

        if (abs(playerVx) > 0.2f || abs(playerVz) > 0.2f) {
            facingYawDeg = Math.toDegrees(kotlin.math.atan2(playerVx.toDouble(), playerVz.toDouble())).toFloat()
        }

        playerX = (playerX + playerVx * dt).coerceIn(-24f, 24f)
        playerZ = (playerZ + playerVz * dt).coerceIn(-18f, 18f)

        // Vertical jump / Helicopter Ears glide physics
        if (!isGrounded) {
            isHelicopterGliding = inputJumpHeld && playerVy < 0f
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
        val desiredPartnerX = (playerX - 1.8f).coerceIn(-24f, 24f)
        val desiredPartnerZ = (playerZ + 1.4f).coerceIn(-18f, 18f)
        val pdx = desiredPartnerX - partnerX
        val pdz = desiredPartnerZ - partnerZ
        val pDist = hypot(pdx, pdz)
        if (pDist > 0.4f) {
            val stepSpeed = (7.2f * dt).coerceAtMost(pDist)
            partnerX += (pdx / pDist) * stepSpeed
            partnerZ += (pdz / pDist) * stepSpeed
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

        // Enemy patrol & gravity settle
        for (e in enemies) {
            if (e.defeated) continue
            if (e.y > 0f) e.y = (e.y - 6.0f * dt).coerceAtLeast(0f)
            if (e.flattenedTimer > 0f) e.flattenedTimer = (e.flattenedTimer - dt).coerceAtLeast(0f)
            if (e.hitStunTimer > 0f) {
                e.hitStunTimer = (e.hitStunTimer - dt).coerceAtLeast(0f)
            } else {
                e.x += e.vx * dt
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
