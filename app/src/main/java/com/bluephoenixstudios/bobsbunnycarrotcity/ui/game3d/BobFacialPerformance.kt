package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import kotlin.math.exp

/** Names from both approved Meshy Bob skins at every LOD, not mesh ordinals. */
internal val bobFaceNames = setOf("Smile", "Frown", "Surprise", "Angry", "Smirk", "Determined")

internal fun isBobFaceContract(names: List<String>, count: Int): Boolean =
    count == bobFaceNames.size && names.size == count && names.toSet() == bobFaceNames

/** Intentionally modest expression weights: preserve the approved neutral face and
 * avoid summing aggressive deformations. These are design values, not art sign-off. */
internal fun bobFaceWeight(clip: String, name: String): Float = when (clip) {
    "run", "sprint", "walk" -> if (name == "Determined") .35f else 0f
    "jump", "fall_glide" -> if (name == "Surprise") .30f else 0f
    "fall" -> if (name == "Frown") .25f else 0f
    "attack_1", "attack_2", "attack_3", "dash_slam", "heavy_strike" -> when(name) {
        "Angry" -> .55f
        "Determined" -> .20f
        else -> 0f
    }
    "ability_cast", "parry" -> if (name == "Determined") .60f else 0f
    "dodge" -> if (name == "Smirk") .40f else 0f
    "hit_reaction", "hit_stagger" -> when(name) {
        "Surprise" -> .55f
        "Frown" -> .20f
        else -> 0f
    }
    "defeat" -> if (name == "Frown") .70f else 0f
    "victory" -> if (name == "Smile") .70f else 0f
    else -> 0f
}

internal fun smoothFaceWeight(previous: Float, target: Float, dt: Float): Float {
    if (!dt.isFinite() || dt <= 0f) return previous
    return previous + (target - previous) * (1f - exp(-dt.coerceAtMost(.1f) * 18f))
}
