package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import com.bluephoenixstudios.bobsbunnycarrotcity.game.CarrotCityHubEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CombatMoveKind
import kotlin.math.abs

internal data class CityCharacterClip(val name: String, val loop: Boolean = false)

internal fun selectCityCharacterClip(
    move: CombatMoveKind?,
    grounded: Boolean,
    burrowing: Boolean,
    sliding: Boolean,
    vx: Float,
    vz: Float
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
        !grounded -> CityCharacterClip("jump")
        sliding -> CityCharacterClip("dodge")
        burrowing -> CityCharacterClip("ability_cast", loop = true)
        abs(vx) > 0.3f || abs(vz) > 0.3f -> CityCharacterClip("run", loop = true)
        else -> CityCharacterClip("idle", loop = true)
    }
}

internal fun CarrotCityHubEngine.characterClip(): CityCharacterClip =
    selectCityCharacterClip(combat.currentMove, isGrounded, isBurrowing, isSliding, playerVx, playerVz)

/** Resolve exported names, not ordinals; exporter clip ordering is not a gameplay contract. */
internal fun resolveCityClipIndex(names: List<String>, requested: String): Int? =
    names.indexOf(requested).takeIf { it >= 0 } ?: names.indexOf("idle").takeIf { it >= 0 }

internal class CityClipPlayback {
    private var active: CityCharacterClip? = null
    private var startedAt = 0f

    fun sample(clip: CityCharacterClip, now: Float, duration: Float): Float {
        if (active != clip || now < startedAt) {
            active = clip
            startedAt = now
        }
        if (duration <= 0f) return 0f
        val elapsed = (now - startedAt).coerceAtLeast(0f)
        return if (clip.loop) elapsed % duration else elapsed.coerceAtMost(duration)
    }
}
