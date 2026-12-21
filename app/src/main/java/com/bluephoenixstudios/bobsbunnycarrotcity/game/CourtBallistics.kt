package com.bluephoenixstudios.bobsbunnycarrotcity.game

import kotlin.math.hypot
import kotlin.math.sqrt

internal const val COURT_GRAVITY = 9.8f
internal data class ShotArc(val duration: Float, val vx: Float, val vy: Float, val vz: Float)

/** Solve the actual ballistic endpoint with a descending rim arrival, even
 * under the basket. A higher arc increases flight time, not the target height. */
internal fun courtShotArc(
    x: Float, y: Float, z: Float, hoopX: Float, hoopY: Float, hoopZ: Float,
    arcBoost: Float = 1f
): ShotArc {
    val dx=hoopX-x
    val dy=hoopY-y
    val dz=hoopZ-z
    val minDescendingTime=sqrt((2f*dy/COURT_GRAVITY).coerceAtLeast(0f))+.14f
    val t=maxOf(.35f,(hypot(dx,dz)/11.5f).coerceAtMost(1.15f),minDescendingTime) *
        arcBoost.coerceIn(1f,1.3f)
    return ShotArc(t,dx/t,dy/t+.5f*COURT_GRAVITY*t,dz/t)
}
