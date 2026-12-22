package com.bluephoenixstudios.bobsbunnycarrotcity.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlayableHero
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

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

enum class CourtPoseAction(val duration: Float) {
    SHOOT(.42f), PASS(.30f), CROSSOVER(.22f), STEAL(.28f), BLOCK(.32f)
}

enum class CourtBallEvent { SCORE, RIM_MISS, PASS_CAUGHT, REBOUND }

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
    val defenseStat: Float = 0.65f,
    var poseAction: CourtPoseAction? = null,
    var poseRemaining: Float = 0f,
    var aimX: Float = 0f,
    var aimZ: Float = 0f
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
    private val partnerHero: PlayableHero = PlayableHero.ROXY_SPARKS,
    private val matchDurationSeconds: Float = 90f,
    private val shotRoll: () -> Float = { Random.nextFloat() }
) {
    companion object {
        const val COURT_HALF_W = 14f
        const val COURT_HALF_D = 7.5f
        const val HOME_TARGET_HOOP_X = 12.5f
        const val AWAY_TARGET_HOOP_X = -12.5f
        const val HOOP_Y = 3.05f
        const val THREE_PT_RADIUS = 6.75f
    }

    private fun initialPlayers() = listOf(
        CourtPlayer("bob", "Bobs Bunny", CourtTeam.RENEGADES, -4.0f, 0f, 0f, speedStat = 8.4f, shootStat = 0.78f),
        CourtPlayer("partner", partnerHero.displayName, CourtTeam.RENEGADES, -3.5f, 0f, 3.2f, speedStat = 8.0f, shootStat = 0.74f),
        CourtPlayer("gravox", "Gravox (Zenith)", CourtTeam.ZENITH_TITANS, 4.0f, 0f, 0.4f, speedStat = 7.1f, shootStat = 0.70f, defenseStat = 0.78f),
        CourtPlayer("voltaris", "Voltaris (Zenith)", CourtTeam.ZENITH_TITANS, 5.2f, 0f, -2.8f, speedStat = 8.5f, shootStat = 0.72f, defenseStat = 0.72f)
    )

    val players = mutableStateListOf<CourtPlayer>().apply { addAll(initialPlayers()) }
    var matchId by mutableStateOf(UUID.randomUUID().toString())
        private set
    private var crossoverCooldown by mutableFloatStateOf(0f)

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
    private var shotArrivalRemaining = 0f
    var ballEventSequence by mutableIntStateOf(0)
        private set
    var lastBallEvent by mutableStateOf<CourtBallEvent?>(null)
        private set

    private fun ballEvent(event: CourtBallEvent) {
        lastBallEvent=event
        ballEventSequence++
    }

    private fun pose(player: CourtPlayer, action: CourtPoseAction, x: Float, z: Float) {
        player.poseAction=action
        player.poseRemaining=action.duration
        player.aimX=x-player.x
        player.aimZ=z-player.z
    }

    private fun attachBall(owner: CourtPlayer) {
        ballOwnerId=owner.id
        ballX=owner.x+(if(owner.team==CourtTeam.RENEGADES) .45f else -.45f)
        ballZ=owner.z
        ballY=.65f+abs(kotlin.math.sin(timeRemainingSeconds*8f))*.45f
        ballVx=0f;ballVy=0f;ballVz=0f
        isBallInFlight=false
        passTargetId=null
        pendingShotTeam=null
        shotArrivalRemaining=0f
    }

    val controlledPlayer: CourtPlayer
        get() = players[controlledPlayerIndex]

    fun startRematch(): Boolean {
        if (matchState != CourtMatchState.FINISHED) return false
        players.clear()
        players.addAll(initialPlayers())
        controlledPlayerIndex = 0
        ballOwnerId = "bob"
        ballX = -4f; ballY = 1.1f; ballZ = 0f
        ballVx = 0f; ballVy = 0f; ballVz = 0f
        isBallInFlight = false
        pendingShotTeam = null; pendingShotPoints = 2; pendingShotMakeChance = 0.5f
        passTargetId = null
        homeScore = 0; awayScore = 0
        timeRemainingSeconds = matchDurationSeconds
        teamworkEnergy = 0.55f
        inputMoveX = 0f; inputMoveZ = 0f
        aiDecisionTimer = 0f; crossoverCooldown = 0f; shotArrivalRemaining = 0f
        lastBallEvent=null;ballEventSequence=0
        matchId = UUID.randomUUID().toString()
        lastPlayCallout = "TIP-OFF! Renegades ball — Score on the RIGHT hoop!"
        matchState = CourtMatchState.ACTIVE
        return true
    }

    fun canUseBall(): Boolean = matchState != CourtMatchState.FINISHED && timeRemainingSeconds > 0f &&
        ballOwnerId == controlledPlayer.id && !isBallInFlight

    fun canCrossover(): Boolean = canUseBall() && crossoverCooldown <= 0f

    fun switchControlledTeammate(): Boolean {
        if (matchState == CourtMatchState.FINISHED) return false
        controlledPlayerIndex = if (controlledPlayerIndex == 0) 1 else 0
        lastPlayCallout = "Switched to ${controlledPlayer.name}!"
        return true
    }

    fun triggerCrossover(): Boolean {
        val p = controlledPlayer
        if (!canCrossover()) return false
        if(p.x >= COURT_HALF_W-1f) { lastPlayCallout="No space for crossover"; return false }
        crossoverCooldown = 0.75f
        val oldX=p.x
        pose(p,CourtPoseAction.CROSSOVER,p.x+1.4f,p.z)
        p.x = (p.x + 1.4f).coerceIn(-COURT_HALF_W + 1f, COURT_HALF_W - 1f)
        attachBall(p)
        if(p.x==oldX) { lastPlayCallout="No space for crossover"; return false }
        teamworkEnergy = (teamworkEnergy + 0.08f).coerceIn(0f, 1f)
        val defender = players.firstOrNull { it.team != p.team && hypot(it.x - p.x, it.z - p.z) < 2.6f }
        if (defender != null) {
            defender.ankleBrokenTimer = 1.4f
            lastPlayCallout = "ANKLE BREAKER on ${defender.name}!"
            return true
        }
        lastPlayCallout = "${p.name} Crossover!"
        return true
    }

    fun triggerPassOrAlleyOop(): Boolean {
        val passer = controlledPlayer
        if (!canUseBall()) return false
        val teammate = players.firstOrNull { it.team == passer.team && it.id != passer.id } ?: return false
        attachBall(passer)
        pose(passer,CourtPoseAction.PASS,teammate.x,teammate.z)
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
        controlledPlayerIndex = players.indexOf(teammate).coerceAtLeast(0)
        lastPlayCallout = "Pass toward ${teammate.name} — catch it!"
        return true
    }

    fun triggerStealOrBlock(): Boolean {
        if (matchState == CourtMatchState.FINISHED) return false
        val defender = controlledPlayer
        if (isBallInFlight) {
            if (pendingShotTeam == null || pendingShotTeam == defender.team) return false
            if (hypot(ballX-defender.x,ballZ-defender.z) > 1.65f || ballY !in .35f..2.55f) {
                lastPlayCallout="Move close to the ball to block"
                return false
            }
            pose(defender,CourtPoseAction.BLOCK,ballX,ballZ)
            pendingShotTeam=null
            shotArrivalRemaining=0f
            ballVx*=-.35f;ballVz*=-.35f;ballVy=2.2f
            lastPlayCallout="BLOCK by ${defender.name}! Recover the loose ball."
            return true
        }
        if(timeRemainingSeconds<=0f) return false
        if (ballOwnerId == defender.id) return false
        val carrier = players.firstOrNull { it.id == ballOwnerId } ?: return false
        if (carrier.team == defender.team) return false
        val dist = hypot(carrier.x - defender.x, carrier.z - defender.z)
        if (dist <= 2.3f) {
            pose(defender,CourtPoseAction.STEAL,carrier.x,carrier.z)
            attachBall(defender)
            teamworkEnergy = (teamworkEnergy + 0.14f).coerceIn(0f, 1f)
            lastPlayCallout = "STEAL by ${defender.name}!"
            return true
        }
        lastPlayCallout = "${defender.name} contests!"
        return false
    }

    fun triggerShot(special: CosmicCourtSpecial? = null): Boolean {
        if (!canUseBall()) return false
        val shooter = controlledPlayer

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

        beginShot(shooter,targetHoopX,basePoints,
            (shooter.shootStat-contestPenalty-distancePenalty+specialBonus).coerceIn(.18f,.96f),
            special?.arcBoost ?: 1f)

        lastPlayCallout = if (special != null) {
            "${shooter.name}: ${special.displayName}!"
        } else if (isThree) {
            "${shooter.name} fires from 3-POINT range!"
        } else {
            "${shooter.name} pulls up!"
        }
        return true
    }

    private fun beginShot(shooter: CourtPlayer, targetHoopX: Float, points: Int, chance: Float, boost: Float) {
        attachBall(shooter)
        pose(shooter,CourtPoseAction.SHOOT,targetHoopX,0f)
        val arc=courtShotArc(ballX,ballY,ballZ,targetHoopX,HOOP_Y,0f,boost)
        pendingShotTeam=shooter.team
        pendingShotPoints=points
        pendingShotMakeChance=chance
        ballOwnerId=null
        isBallInFlight=true
        shotArrivalRemaining=arc.duration
        ballVx=arc.vx;ballVy=arc.vy;ballVz=arc.vz
    }

    fun step(rawDt: Float) {
        if (matchState == CourtMatchState.FINISHED || !rawDt.isFinite() || rawDt <= 0f) return
        val dt = rawDt.coerceAtMost(0.05f)

        crossoverCooldown = (crossoverCooldown - dt).coerceAtLeast(0f)
        timeRemainingSeconds = (timeRemainingSeconds - dt).coerceAtLeast(0f)
        if (timeRemainingSeconds == 0f && pendingShotTeam == null) {
            if (homeScore == awayScore) {
                matchState = CourtMatchState.OVERTIME
                timeRemainingSeconds = 25f
                lastPlayCallout = "OVERTIME! 25s extra period!"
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
        val ix=if(inputMoveX.isFinite())inputMoveX.coerceIn(-1f,1f) else 0f
        val iz=if(inputMoveZ.isFinite())inputMoveZ.coerceIn(-1f,1f) else 0f
        val inputLength=hypot(ix,iz).coerceAtLeast(1f)
        val oldX=ctrl.x;val oldZ=ctrl.z
        ctrl.x = (ctrl.x + ix/inputLength*ctrl.speedStat*dt).coerceIn(-COURT_HALF_W + 0.5f, COURT_HALF_W - 0.5f)
        ctrl.z = (ctrl.z + iz/inputLength*ctrl.speedStat*dt).coerceIn(-COURT_HALF_D + 0.5f, COURT_HALF_D - 0.5f)
        ctrl.vx=(ctrl.x-oldX)/dt;ctrl.vz=(ctrl.z-oldZ)/dt

        // Update AI players (teammate & Zenith Titans)
        aiDecisionTimer += dt
        val looseChaser=if(isBallInFlight && pendingShotTeam==null && passTargetId==null)
            players.filter { it.ankleBrokenTimer<=0f }.minByOrNull { hypot(it.x-ballX,it.z-ballZ) } else null
        for (p in players) {
            p.poseRemaining=(p.poseRemaining-dt).coerceAtLeast(0f)
            if(p.poseRemaining==0f)p.poseAction=null
            if (p.ankleBrokenTimer > 0f) p.ankleBrokenTimer = (p.ankleBrokenTimer - dt).coerceAtLeast(0f)
            if (p.id == ctrl.id) continue
            p.vx = 0f
            p.vz = 0f
            if (p.ankleBrokenTimer > 0f) continue

            val targetX: Float
            val targetZ: Float
            if (p===looseChaser) {
                targetX=ballX.coerceIn(-COURT_HALF_W+.5f,COURT_HALF_W-.5f)
                targetZ=ballZ.coerceIn(-COURT_HALF_D+.5f,COURT_HALF_D-.5f)
            } else if (p.team == CourtTeam.RENEGADES) {
                // Teammate spaces into open wing lane
                targetX = (ctrl.x + 3.0f).coerceIn(-COURT_HALF_W + 2f, HOME_TARGET_HOOP_X - 2f)
                targetZ = if (ctrl.z >= 0f) -3.4f else 3.4f
            } else {
                if (ballOwnerId == p.id) {
                    targetX = (AWAY_TARGET_HOOP_X + 3.8f)
                    targetZ = 0f
                    if (timeRemainingSeconds>0f && aiDecisionTimer >= 1.6f && !isBallInFlight) {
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
                p.vx = (dx / d) * spd / dt
                p.vz = (dz / d) * spd / dt
                p.x += (dx / d) * spd
                p.z += (dz / d) * spd
            }
        }

        // Integrate constant acceleration exactly. A shot is resolved once at
        // its physically descending rim endpoint, not by an early broad-radius
        // sample or an arbitrary frame-dependent hash.
        if (isBallInFlight) {
            val shotTeam=pendingShotTeam
            val motionDt=if(shotTeam!=null) minOf(dt,shotArrivalRemaining.coerceAtLeast(0f)) else dt
            ballX+=ballVx*motionDt
            ballZ+=ballVz*motionDt
            ballY+=ballVy*motionDt-.5f*COURT_GRAVITY*motionDt*motionDt
            ballVy-=COURT_GRAVITY*motionDt
            if(shotTeam!=null) {
                shotArrivalRemaining=(shotArrivalRemaining-motionDt).coerceAtLeast(0f)
                if(shotArrivalRemaining<=.0001f) {
                    resolveRim(shotTeam)
                }
            } else {
                // A pass is completed only by actual receiver proximity.
                val receiver=players.firstOrNull { it.id==passTargetId }
                if(receiver!=null && hypot(ballX-receiver.x,ballZ-receiver.z)<1.35f && ballY in .35f..2.2f) {
                    attachBall(receiver)
                    if(receiver.team==CourtTeam.RENEGADES)teamworkEnergy=(teamworkEnergy+.12f).coerceIn(0f,1f)
                    lastPlayCallout="PASS CAUGHT by ${receiver.name}!"
                    ballEvent(CourtBallEvent.PASS_CAUGHT)
                }
                if(isBallInFlight) {
                    // Keep a loose ball inside the playable court, visibly bounce
                    // and lose speed. Do not teleport the ball to a distant actor.
                    if(abs(ballX)>COURT_HALF_W-.2f) {
                        ballX=ballX.coerceIn(-COURT_HALF_W+.2f,COURT_HALF_W-.2f);ballVx*=-.55f
                    }
                    if(abs(ballZ)>COURT_HALF_D-.2f) {
                        ballZ=ballZ.coerceIn(-COURT_HALF_D+.2f,COURT_HALF_D-.2f);ballVz*=-.55f
                    }
                    if(ballY<=.35f) {
                        ballY=.35f;ballVy=abs(ballVy)*.55f
                        if(ballVy<.65f)ballVy=0f
                        ballVx*=.72f;ballVz*=.72f
                        passTargetId=null
                    }
                    if(passTargetId==null && ballY<=1.4f) {
                        val rebounder=players.filter { it.ankleBrokenTimer<=0f }
                            .minByOrNull { hypot(it.x-ballX,it.z-ballZ) }
                        if(rebounder!=null && hypot(rebounder.x-ballX,rebounder.z-ballZ)<=1.25f) {
                            attachBall(rebounder)
                            lastPlayCallout="REBOUND by ${rebounder.name}!"
                            ballEvent(CourtBallEvent.REBOUND)
                        }
                    }
                }
            }
        } else {
            players.firstOrNull { it.id==ballOwnerId }?.let(::attachBall)
        }
    }

    private fun resolveRim(team: CourtTeam) {
        val rimX=if(team==CourtTeam.RENEGADES)HOME_TARGET_HOOP_X else AWAY_TARGET_HOOP_X
        val arrived=hypot(ballX-rimX,ballZ)<.35f && abs(ballY-HOOP_Y)<.25f && ballVy<0f
        pendingShotTeam=null
        shotArrivalRemaining=0f
        if(arrived && shotRoll()<pendingShotMakeChance) {
            if(team==CourtTeam.RENEGADES) {
                homeScore+=pendingShotPoints
                lastPlayCallout="SWISH! +$pendingShotPoints Renegades! ($homeScore-$awayScore)"
            } else {
                awayScore+=pendingShotPoints
                lastPlayCallout="Zenith Titans score +$pendingShotPoints! ($homeScore-$awayScore)"
            }
            val inbound=players.first { it.id==if(team==CourtTeam.RENEGADES)"gravox" else "bob" }
            attachBall(inbound)
            ballEvent(CourtBallEvent.SCORE)
        } else {
            ballVx*=-.35f;ballVz*=-.35f;ballVy=2.6f
            lastPlayCallout=if(arrived)"OFF THE RIM! Battle for the rebound!" else "MISSED RIM! Loose ball!"
            ballEvent(CourtBallEvent.RIM_MISS)
        }
    }

    private fun launchAiShot(shooter: CourtPlayer) {
        val dist=hypot(AWAY_TARGET_HOOP_X-shooter.x,shooter.z)
        beginShot(shooter,AWAY_TARGET_HOOP_X,if(dist>=THREE_PT_RADIUS)3 else 2,.52f,1f)
        lastPlayCallout="${shooter.name} shoots!"
    }
}
