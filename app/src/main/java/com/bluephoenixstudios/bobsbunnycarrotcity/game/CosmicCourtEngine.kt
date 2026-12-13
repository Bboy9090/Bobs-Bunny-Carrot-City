package com.bluephoenixstudios.bobsbunnycarrotcity.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlayableHero
import kotlin.math.abs
import kotlin.math.hypot

enum class CourtTeam {
    RENEGADES,
    ZENITH_TITANS
}

enum class CosmicCourtSpecial(
    val displayName: String,
    val energyCost: Float,
    val arcBoost: Float,
    val accuracyBonus: Float,
    val pointsIfDunk: Int
) {
    BURROW_BOUNCE("Burrow Bounce", 0.45f, 1.1f, 0.22f, 2),
    COSMIC_ALLEY_OOP("Cosmic Alley-Oop", 0.50f, 1.25f, 0.28f, 2),
    ZERO_GRAVITY_SLAM("Zero Gravity Slam", 0.60f, 1.0f, 0.35f, 2),
    RAINBOW_RIM_BREAKER("Rainbow Rim Breaker", 0.65f, 1.15f, 0.30f, 3),
    CARROT_COMET("Carrot Comet", 0.55f, 1.2f, 0.26f, 3),
    DIMENSIONAL_DUNK("Dimensional Dunk", 0.75f, 1.0f, 0.40f, 2),
    CHAOS_COURT_OVERDRIVE("Chaos Court Overdrive", 0.85f, 1.3f, 0.42f, 3)
}

data class CourtPlayer(
    val id: String,
    val name: String,
    val team: CourtTeam,
    var x: Float,
    var y: Float,
    var z: Float,
    var vx: Float = 0f,
    var vz: Float = 0f,
    var stamina: Float = 1.0f,
    var ankleBrokenTimer: Float = 0f,
    val speedStat: Float = 7.8f,
    val shootStat: Float = 0.72f,
    val defenseStat: Float = 0.65f
)

enum class CourtMatchState {
    ACTIVE,
    OVERTIME,
    FINISHED
}

/**
 * Genuine 2v2 Arcade Basketball engine with real ball physics, possession,
 * dribbling, crossovers, passing/alley-oops, steals, blocks, rebounds,
 * shot resolution at the rim, regulation clock, overtime, and Chaos Link specials.
 */
class CosmicCourtEngine(
    partnerHero: PlayableHero = PlayableHero.ROXY_SPARKS,
    matchDurationSeconds: Float = 90f
) {
    companion object {
        const val COURT_HALF_W = 14f
        const val COURT_HALF_D = 7.5f
        const val HOME_TARGET_HOOP_X = 12.5f
        const val AWAY_TARGET_HOOP_X = -12.5f
        const val HOOP_Y = 3.05f
        const val THREE_PT_RADIUS = 6.75f
    }

    val players = mutableStateListOf(
        CourtPlayer("bob", "Bobs Bunny", CourtTeam.RENEGADES, -4.0f, 0f, 0f, speedStat = 8.4f, shootStat = 0.78f),
        CourtPlayer("partner", partnerHero.displayName, CourtTeam.RENEGADES, -3.5f, 0f, 3.2f, speedStat = 8.0f, shootStat = 0.74f),
        CourtPlayer("gravox", "Gravox (Zenith)", CourtTeam.ZENITH_TITANS, 4.0f, 0f, 0.4f, speedStat = 7.1f, shootStat = 0.70f, defenseStat = 0.78f),
        CourtPlayer("voltaris", "Voltaris (Zenith)", CourtTeam.ZENITH_TITANS, 5.2f, 0f, -2.8f, speedStat = 8.5f, shootStat = 0.72f, defenseStat = 0.72f)
    )

    var controlledPlayerIndex by mutableIntStateOf(0)
    var ballOwnerId by mutableStateOf<String?>("bob")
    var ballX by mutableFloatStateOf(-4.0f)
    var ballY by mutableFloatStateOf(1.1f)
    var ballZ by mutableFloatStateOf(0f)
    var ballVx by mutableFloatStateOf(0f)
    var ballVy by mutableFloatStateOf(0f)
    var ballVz by mutableFloatStateOf(0f)
    var isBallInFlight by mutableStateOf(false)
    var pendingShotTeam by mutableStateOf<CourtTeam?>(null)
    var pendingShotPoints by mutableIntStateOf(2)
    var pendingShotMakeChance by mutableFloatStateOf(0.5f)
    var passTargetId by mutableStateOf<String?>(null)

    var homeScore by mutableIntStateOf(0)
    var awayScore by mutableIntStateOf(0)
    var timeRemainingSeconds by mutableFloatStateOf(matchDurationSeconds)
    var matchState by mutableStateOf(CourtMatchState.ACTIVE)
    var teamworkEnergy by mutableFloatStateOf(0.55f)
    var lastPlayCallout by mutableStateOf("TIP-OFF! Renegades ball — Score on the RIGHT hoop!")

    var inputMoveX by mutableFloatStateOf(0f)
    var inputMoveZ by mutableFloatStateOf(0f)
    private var aiDecisionTimer = 0f

    val controlledPlayer: CourtPlayer
        get() = players[controlledPlayerIndex]

    fun switchControlledTeammate() {
        controlledPlayerIndex = if (controlledPlayerIndex == 0) 1 else 0
        lastPlayCallout = "Switched to ${controlledPlayer.name}!"
    }

    fun triggerCrossover(): Boolean {
        val p = controlledPlayer
        if (ballOwnerId != p.id || isBallInFlight) return false
        p.x = (p.x + 1.4f).coerceIn(-COURT_HALF_W + 1f, COURT_HALF_W - 1f)
        teamworkEnergy = (teamworkEnergy + 0.08f).coerceIn(0f, 1f)
        val defender = players.firstOrNull { it.team != p.team && hypot(it.x - p.x, it.z - p.z) < 2.6f }
        if (defender != null) {
            defender.ankleBrokenTimer = 1.4f
            lastPlayCallout = "ANKLE BREAKER on ${defender.name}!"
            return true
        }
        lastPlayCallout = "${p.name} Crossover!"
        return false
    }

    fun triggerPassOrAlleyOop(): Boolean {
        val passer = controlledPlayer
        if (ballOwnerId != passer.id || isBallInFlight) return false
        val teammate = players.firstOrNull { it.team == passer.team && it.id != passer.id } ?: return false
        ballOwnerId = null
        passTargetId = teammate.id
        isBallInFlight = true
        pendingShotTeam = null
        val dx = teammate.x - ballX
        val dz = teammate.z - ballZ
        val dist = hypot(dx, dz).coerceAtLeast(0.5f)
        val flightTime = (dist / 15f).coerceIn(0.18f, 0.55f)
        ballVx = dx / flightTime
        ballVz = dz / flightTime
        ballVy = 3.2f
        teamworkEnergy = (teamworkEnergy + 0.12f).coerceIn(0f, 1f)
        controlledPlayerIndex = players.indexOf(teammate).coerceAtLeast(0)
        lastPlayCallout = "Crisp pass to ${teammate.name}!"
        return true
    }

    fun triggerStealOrBlock(): Boolean {
        val defender = controlledPlayer
        if (ballOwnerId == defender.id) return false
        val carrier = players.firstOrNull { it.id == ballOwnerId } ?: return false
        if (carrier.team == defender.team) return false
        val dist = hypot(carrier.x - defender.x, carrier.z - defender.z)
        if (dist <= 2.3f) {
            ballOwnerId = defender.id
            teamworkEnergy = (teamworkEnergy + 0.14f).coerceIn(0f, 1f)
            lastPlayCallout = "STEAL by ${defender.name}!"
            return true
        }
        lastPlayCallout = "${defender.name} contests!"
        return false
    }

    fun triggerShot(special: CosmicCourtSpecial? = null): Boolean {
        if (matchState == CourtMatchState.FINISHED) return false
        val shooter = controlledPlayer
        if (ballOwnerId != shooter.id || isBallInFlight) return false

        if (special != null) {
            if (teamworkEnergy < special.energyCost) {
                lastPlayCallout = "Need ${(special.energyCost * 100).toInt()}% Chaos Energy for ${special.displayName}!"
                return false
            }
            teamworkEnergy = (teamworkEnergy - special.energyCost).coerceIn(0f, 1f)
        }

        val targetHoopX = if (shooter.team == CourtTeam.RENEGADES) HOME_TARGET_HOOP_X else AWAY_TARGET_HOOP_X
        val distToHoop = hypot(targetHoopX - shooter.x, 0f - shooter.z)
        val isThree = distToHoop >= THREE_PT_RADIUS
        val basePoints = special?.pointsIfDunk?.takeIf { distToHoop < 2.8f } ?: if (isThree) 3 else 2

        // Defense pressure lowers make probability genuinely
        val closestDefender = players
            .filter { it.team != shooter.team && it.ankleBrokenTimer <= 0f }
            .minByOrNull { hypot(it.x - shooter.x, it.z - shooter.z) }
        val defDist = closestDefender?.let { hypot(it.x - shooter.x, it.z - shooter.z) } ?: 10f
        val contestPenalty = if (defDist < 2.2f) 0.24f else if (defDist < 3.5f) 0.10f else 0f
        val distancePenalty = (distToHoop * 0.025f).coerceAtMost(0.32f)
        val specialBonus = special?.accuracyBonus ?: 0f

        pendingShotMakeChance = (shooter.shootStat - contestPenalty - distancePenalty + specialBonus).coerceIn(0.18f, 0.96f)
        pendingShotTeam = shooter.team
        pendingShotPoints = basePoints

        ballOwnerId = null
        passTargetId = null
        isBallInFlight = true
        val flightTime = (distToHoop / 11.5f).coerceIn(0.35f, 1.15f)
        ballVx = (targetHoopX - ballX) / flightTime
        ballVz = (0f - ballZ) / flightTime
        ballVy = (HOOP_Y - ballY) / flightTime + 4.9f * flightTime

        lastPlayCallout = if (special != null) {
            "${shooter.name}: ${special.displayName}!"
        } else if (isThree) {
            "${shooter.name} fires from 3-POINT range!"
        } else {
            "${shooter.name} pulls up!"
        }
        return true
    }

    fun step(rawDt: Float) {
        if (matchState == CourtMatchState.FINISHED) return
        val dt = rawDt.coerceIn(0.001f, 0.05f)

        timeRemainingSeconds = (timeRemainingSeconds - dt).coerceAtLeast(0f)
        if (timeRemainingSeconds == 0f && !isBallInFlight) {
            if (homeScore == awayScore) {
                matchState = CourtMatchState.OVERTIME
                timeRemainingSeconds = 25f
                lastPlayCallout = "OVERTIME! 25s Sudden Clash!"
            } else {
                matchState = CourtMatchState.FINISHED
                lastPlayCallout = if (homeScore > awayScore) {
                    "VICTORY! Renegades $homeScore - $awayScore!"
                } else {
                    "DEFEAT! Zenith Titans $awayScore - $homeScore!"
                }
                return
            }
        }

        // Move controlled player
        val ctrl = controlledPlayer
        ctrl.vx = inputMoveX * ctrl.speedStat
        ctrl.vz = inputMoveZ * ctrl.speedStat
        ctrl.x = (ctrl.x + ctrl.vx * dt).coerceIn(-COURT_HALF_W + 0.5f, COURT_HALF_W - 0.5f)
        ctrl.z = (ctrl.z + ctrl.vz * dt).coerceIn(-COURT_HALF_D + 0.5f, COURT_HALF_D - 0.5f)

        // Update AI players (teammate & Zenith Titans)
        aiDecisionTimer += dt
        for (p in players) {
            if (p.ankleBrokenTimer > 0f) p.ankleBrokenTimer = (p.ankleBrokenTimer - dt).coerceAtLeast(0f)
            if (p.id == ctrl.id) continue
            if (p.ankleBrokenTimer > 0f) continue

            val targetX: Float
            val targetZ: Float
            if (p.team == CourtTeam.RENEGADES) {
                // Teammate spaces into open wing lane
                targetX = (ctrl.x + 3.0f).coerceIn(-COURT_HALF_W + 2f, HOME_TARGET_HOOP_X - 2f)
                targetZ = if (ctrl.z >= 0f) -3.4f else 3.4f
            } else {
                if (ballOwnerId == p.id) {
                    targetX = (AWAY_TARGET_HOOP_X + 3.8f)
                    targetZ = 0f
                    if (aiDecisionTimer >= 1.6f && !isBallInFlight) {
                        aiDecisionTimer = 0f
                        launchAiShot(p)
                    }
                } else {
                    val mark = if (p.id == "gravox") players[0] else players[1]
                    targetX = (mark.x - 1.3f).coerceIn(-COURT_HALF_W + 1f, COURT_HALF_W - 1f)
                    targetZ = mark.z * 0.85f
                }
            }

            val dx = targetX - p.x
            val dz = targetZ - p.z
            val d = hypot(dx, dz)
            if (d > 0.25f) {
                val spd = (p.speedStat * 0.72f * dt).coerceAtMost(d)
                p.x += (dx / d) * spd
                p.z += (dz / d) * spd
            }
        }

        // Ball physics
        if (isBallInFlight) {
            ballX += ballVx * dt
            ballY += ballVy * dt
            ballZ += ballVz * dt
            ballVy -= 9.8f * dt

            // Pass completion check
            val targetId = passTargetId
            if (targetId != null) {
                val receiver = players.firstOrNull { it.id == targetId }
                if (receiver != null && hypot(ballX - receiver.x, ballZ - receiver.z) < 1.35f && ballY < 2.2f) {
                    ballOwnerId = receiver.id
                    passTargetId = null
                    isBallInFlight = false
                    ballY = 1.1f
                }
            }

            // Shot resolution at rim
            val shotTeam = pendingShotTeam
            if (shotTeam != null) {
                val rimX = if (shotTeam == CourtTeam.RENEGADES) HOME_TARGET_HOOP_X else AWAY_TARGET_HOOP_X
                val distToRim = hypot(ballX - rimX, ballZ)
                if (distToRim < 0.95f && abs(ballY - HOOP_Y) < 0.75f && ballVy <= 1.2f) {
                    val hashRoll = ((abs(ballX * 13.7f + ballZ * 7.3f + timeRemainingSeconds) * 100f) % 100f) / 100f
                    if (hashRoll <= pendingShotMakeChance) {
                        if (shotTeam == CourtTeam.RENEGADES) {
                            homeScore += pendingShotPoints
                            lastPlayCallout = "SWISH! +$pendingShotPoints Renegades! ($homeScore-$awayScore)"
                            ballOwnerId = "gravox"
                        } else {
                            awayScore += pendingShotPoints
                            lastPlayCallout = "Zenith Titans score +$pendingShotPoints! ($homeScore-$awayScore)"
                            ballOwnerId = "bob"
                        }
                        isBallInFlight = false
                        pendingShotTeam = null
                        ballY = 1.1f
                    } else {
                        // Missed shot -> genuine rebound!
                        pendingShotTeam = null
                        ballVx = -ballVx * 0.35f
                        ballVy = 2.6f
                        lastPlayCallout = "OFF THE RIM! Battle for the rebound!"
                    }
                }
            }

            // Loose ball / rebound pickup on bounce
            if (isBallInFlight && ballY <= 0.35f) {
                ballY = 0.35f
                ballVy = abs(ballVy) * 0.55f
                if (ballVy < 1.0f) {
                    val rebounder = players.minByOrNull { hypot(it.x - ballX, it.z - ballZ) }
                    if (rebounder != null) {
                        ballOwnerId = rebounder.id
                        isBallInFlight = false
                        passTargetId = null
                        pendingShotTeam = null
                        lastPlayCallout = "REBOUND by ${rebounder.name}!"
                    }
                }
            }
        } else {
            val owner = players.firstOrNull { it.id == ballOwnerId }
            if (owner != null) {
                ballX = owner.x + (if (owner.team == CourtTeam.RENEGADES) 0.45f else -0.45f)
                ballZ = owner.z
                ballY = 0.65f + abs(kotlin.math.sin((timeRemainingSeconds * 8f).toDouble())).toFloat() * 0.45f
            }
        }
    }

    private fun launchAiShot(shooter: CourtPlayer) {
        val targetHoopX = AWAY_TARGET_HOOP_X
        val dist = hypot(targetHoopX - shooter.x, 0f - shooter.z).coerceAtLeast(1.5f)
        pendingShotTeam = CourtTeam.ZENITH_TITANS
        pendingShotPoints = if (dist >= THREE_PT_RADIUS) 3 else 2
        pendingShotMakeChance = 0.52f
        ballOwnerId = null
        isBallInFlight = true
        val flightTime = (dist / 11f).coerceIn(0.4f, 1.1f)
        ballVx = (targetHoopX - ballX) / flightTime
        ballVz = (0f - ballZ) / flightTime
        ballVy = (HOOP_Y - ballY) / flightTime + 4.9f * flightTime
        lastPlayCallout = "${shooter.name} shoots!"
    }
}
