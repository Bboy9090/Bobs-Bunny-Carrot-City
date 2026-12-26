package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import androidx.compose.ui.graphics.Color
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CartoonStageEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.model.BiomeTheme
import com.bluephoenixstudios.bobsbunnycarrotcity.model.CartoonHealthState
import com.bluephoenixstudios.bobsbunnycarrotcity.model.EnemyKind
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlatformKind
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PowerUpType
import java.util.Collections

/**
 * Render-only data. No mutable engine entities, Compose mutable state or
 * mutable engine collections cross the UI/game-loop -> GLES thread boundary.
 * These value objects must never hold references to EnemyEntity, ParticleDot
 * or the source MutableList instances.
 */
data class DioramaPlatform(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val kind: PlatformKind
)

data class DioramaCarrot(
    val x: Float,
    val y: Float,
    val isGoldenShard: Boolean,
    val collected: Boolean
)

data class DioramaPowerUp(
    val x: Float,
    val y: Float,
    val type: PowerUpType,
    val collected: Boolean
)

data class DioramaEnemy(
    val x: Float,
    val y: Float,
    val kind: EnemyKind,
    val isFlattenedAccordion: Boolean,
    val vx: Float = 0f,
    val launched: Boolean = false,
    val stunned: Boolean = false
)

data class DioramaParticle(
    val x: Float,
    val y: Float,
    val color: Color,
    val alpha: Float
)

data class DioramaStageSnapshot(
    val goalX: Float,
    val platforms: List<DioramaPlatform>,
    val carrots: List<DioramaCarrot>,
    val powerUps: List<DioramaPowerUp>,
    val enemies: List<DioramaEnemy>
)

data class DioramaFrameSnapshot(
    val skyTop: Color,
    val playerX: Float,
    val playerY: Float,
    val playerVx: Float,
    val playerVy: Float = 0f,
    val facingRight: Boolean,
    val frameTick: Int,
    val screenShakeTimer: Float,
    val isGrounded: Boolean,
    val invulnerableTimer: Float,
    val isBurrowing: Boolean,
    val trollDashTimer: Float,
    val squashStretchX: Float,
    val squashStretchY: Float,
    val healthState: CartoonHealthState,
    val isHelicopterGliding: Boolean,
    val isShowingDontLookDown: Boolean,
    val earSpinAngle: Float,
    val stageData: DioramaStageSnapshot,
    val particles: List<DioramaParticle>,
    val stageTimeSeconds: Float = 0f,
    val specialDuration: Float = 0f,
    val biome: BiomeTheme = BiomeTheme.FOREST_OUTSKIRTS,
    val screenShakeIntensity: Float = 0f
) {
    companion object {
        /**
         * Kotlin's `List` is only a read-only interface; `map` returns a list that can
         * still be cast back to `MutableList`. Wrap each detached copy so a future
         * renderer or diagnostic consumer cannot mutate a frame after publication.
         */
        private inline fun <T, R> Iterable<T>.mapFrozen(transform: (T) -> R): List<R> =
            Collections.unmodifiableList(map(transform))

        /** Only call on the gameplay/Compose thread, after engine.stepFrame. */
        fun capture(engine: CartoonStageEngine): DioramaFrameSnapshot {
            val stage = engine.stageData
            return DioramaFrameSnapshot(
                skyTop = engine.stageConfig.biome.skyTop,
                playerX = engine.playerX,
                playerY = engine.playerY,
                playerVx = engine.playerVx,
                playerVy = engine.playerVy,
                facingRight = engine.facingRight,
                frameTick = engine.frameTick,
                screenShakeTimer = engine.screenShakeTimer,
                isGrounded = engine.isGrounded,
                invulnerableTimer = engine.invulnerableTimer,
                isBurrowing = engine.isBurrowing,
                trollDashTimer = engine.trollDashTimer,
                squashStretchX = engine.squashStretchX,
                squashStretchY = engine.squashStretchY,
                healthState = engine.healthState,
                isHelicopterGliding = engine.isHelicopterGliding,
                isShowingDontLookDown = engine.isShowingDontLookDown,
                earSpinAngle = engine.earSpinAngle,
                stageData = DioramaStageSnapshot(
                    goalX = stage.goalX,
                    platforms = stage.platforms.mapFrozen { DioramaPlatform(it.x, it.y, it.width, it.height, it.kind) },
                    carrots = stage.carrots.mapFrozen { DioramaCarrot(it.x, it.y, it.isGoldenShard, it.collected) },
                    powerUps = stage.powerUps.mapFrozen { DioramaPowerUp(it.x, it.y, it.type, it.collected) },
                    enemies = stage.enemies.mapFrozen { DioramaEnemy(it.x,it.y,it.kind,it.isFlattenedAccordion,it.vx,it.isLaunchedSkyward,it.bossStunTimer>0f) }
                ),
                particles = engine.particles.mapFrozen { DioramaParticle(it.x, it.y, it.color, it.alpha) },
                stageTimeSeconds = engine.stageTimeSeconds,
                specialDuration = engine.specialDuration,
                biome = engine.stageConfig.biome,
                screenShakeIntensity = engine.screenShakeIntensity
            )
        }
    }
}

/**
 * Shared bounded camera-impact envelope for the two 3D stage renderers.
 * Intensity 18 is the strongest authored stage impact; preserve each renderer's
 * previous amplitude cap while allowing weaker impacts and smooth expiry.
 */
internal fun stageImpactStrength(timer: Float, intensity: Float, motionEnabled: Boolean = true): Float {
    if (!motionEnabled) return 0f
    if (!timer.isFinite() || !intensity.isFinite() || timer <= 0f || intensity <= 0f) return 0f
    return (timer / 0.35f).coerceIn(0f, 1f) * (intensity / 18f).coerceIn(0f, 1f)
}

/**
 * Single-producer / single-consumer handoff.
 *
 * Volatile publication provides the OpenGL renderer with one fully constructed
 * immutable frame. It never traverses live Compose state or engine collections.
 */
class DioramaFrameBridge(engine: CartoonStageEngine) {
    @Volatile
    private var latestFrame: DioramaFrameSnapshot = DioramaFrameSnapshot.capture(engine)

    fun publish(engine: CartoonStageEngine) {
        latestFrame = DioramaFrameSnapshot.capture(engine)
    }

    fun snapshot(): DioramaFrameSnapshot = latestFrame
}
