package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import com.bluephoenixstudios.bobsbunnycarrotcity.game.CarrotCityHubEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CombatMoveKind
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CourtPoseAction
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CityEnemy
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.abs

internal data class CityCharacterClip(val name: String, val loop: Boolean = false)

internal fun selectCityCharacterClip(
    move: CombatMoveKind?,
    grounded: Boolean,
    burrowing: Boolean,
    sliding: Boolean,
    vx: Float,
    vz: Float,
    verticalVelocity: Float = 0f,
    gliding: Boolean = false
): CityCharacterClip {
    val attack = when (move) {
        CombatMoveKind.LIGHT_1 -> "attack_1"
        CombatMoveKind.LIGHT_2, CombatMoveKind.AIR_COMBO -> "attack_2"
        CombatMoveKind.LIGHT_3, CombatMoveKind.LAUNCHER, CombatMoveKind.BURROW_UPPERCUT -> "attack_3"
        CombatMoveKind.HEAVY_STRIKE, CombatMoveKind.GROUND_FINISHER -> "heavy_strike"
        CombatMoveKind.TROLL_COUNTER -> "parry"
        CombatMoveKind.DODGE_STRIKE -> "dash_slam"
        null -> null
    }
    return when {
        attack != null -> CityCharacterClip(attack)
        !grounded && gliding -> CityCharacterClip("fall_glide", loop = true)
        !grounded && verticalVelocity < -0.1f -> CityCharacterClip("fall", loop = true)
        !grounded -> CityCharacterClip("jump")
        sliding -> CityCharacterClip("dodge")
        burrowing -> CityCharacterClip("ability_cast", loop = true)
        abs(vx) > 0.3f || abs(vz) > 0.3f -> CityCharacterClip("run", loop = true)
        else -> CityCharacterClip("idle", loop = true)
    }
}

/** Court assets do not export basketball-specific clips; use only meaningful available motion. */
internal fun selectCourtCharacterClip(height: Float, staggered: Boolean, vx: Float, vz: Float,
                                     action: CourtPoseAction? = null): CityCharacterClip =
    when {
        staggered -> CityCharacterClip("hit_stagger")
        action==CourtPoseAction.SHOOT || action==CourtPoseAction.PASS -> CityCharacterClip("ability_cast")
        action==CourtPoseAction.CROSSOVER -> CityCharacterClip("dodge")
        action==CourtPoseAction.BLOCK || action==CourtPoseAction.STEAL -> CityCharacterClip("parry")
        height > 0.25f -> CityCharacterClip("jump")
        abs(vx) > 0.3f || abs(vz) > 0.3f -> CityCharacterClip("run", loop = true)
        else -> CityCharacterClip("idle", loop = true)
    }

/** Move in the actual direction of travel; aim at the relevant target only
 * during stationary state or accepted action posing. */
internal fun travelYaw(vx: Float, vz: Float, aimX: Float, aimZ: Float): Float =
    if(hypot(vx,vz)>.05f)atan2(vx,vz) else atan2(aimX,aimZ)

internal fun enemyCityClip(e: CityEnemy, teamDefeated: Boolean): CityCharacterClip = when {
    teamDefeated -> CityCharacterClip("idle",true)
    e.hitStunTimer>0f || e.flattenedTimer>0f -> CityCharacterClip("hit_reaction")
    e.attackWindup>0f || e.attackFollowThrough>0f -> CityCharacterClip("attack_1")
    abs(e.actualVx)>.05f -> CityCharacterClip("run",true)
    else -> CityCharacterClip("idle",true)
}

internal fun CarrotCityHubEngine.characterClip(): CityCharacterClip = when {
    isDefeated -> CityCharacterClip("defeat")
    hitReactionTimer > 0f -> CityCharacterClip("hit_reaction")
    isSliding -> CityCharacterClip("dodge")
    duoAnimationTimer > 0f -> CityCharacterClip("heavy_strike")
    else -> selectCityCharacterClip(combat.currentMove, isGrounded, isBurrowing, isSliding, playerVx, playerVz, playerVy, isHelicopterGliding)
}

/** Render the full action clip within its real gameplay window, not 1.25 s of wall time.
 * This does not change when damage, recovery, or rewards occur. */
internal fun actionPhase(remaining: Float, duration: Float): Float? =
    if (!remaining.isFinite() || !duration.isFinite() || duration <= 0f || remaining < 0f) null
    else (1f - remaining / duration).coerceIn(0f, 1f)

internal fun CarrotCityHubEngine.characterActionPhase(): Float? = when {
    isDefeated -> null
    hitReactionTimer > 0f -> actionPhase(hitReactionTimer, .22f)
    isSliding -> actionPhase(slideTimer, .45f)
    duoAnimationTimer > 0f -> actionPhase(duoAnimationTimer, .8f)
    else -> combat.currentMove?.let { actionPhase(combat.recoveryTimer, it.recoverySec) }
}

/** Resolve exported names, not ordinals; exporter clip ordering is not a gameplay contract. */
internal fun resolveCityClipIndex(names: List<String>, requested: String): Int? =
    names.indexOf(requested).takeIf { it >= 0 } ?: names.indexOf("idle").takeIf { it >= 0 }

internal class CityClipPlayback {
    private var active: CityCharacterClip? = null
    private var startedAt = 0f

    fun sample(clip: CityCharacterClip, now: Float, duration: Float, phase: Float? = null): Float {
        if (active != clip || now < startedAt) {
            active = clip
            startedAt = now
        }
        if (!duration.isFinite() || duration <= 0f) return 0f
        if (!clip.loop && phase != null && phase.isFinite()) return phase.coerceIn(0f, 1f) * duration
        val elapsed = (now - startedAt).coerceAtLeast(0f)
        return if (clip.loop) elapsed % duration else elapsed.coerceAtMost(duration)
    }
}
