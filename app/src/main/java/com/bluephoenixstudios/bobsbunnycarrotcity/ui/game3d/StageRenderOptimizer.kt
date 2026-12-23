package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import com.bluephoenixstudios.bobsbunnycarrotcity.model.EnemyKind
import com.bluephoenixstudios.bobsbunnycarrotcity.model.stageEnemyModelPath
import kotlin.math.abs

/**
 * Shared GLB pool plan grouping distinct [EnemyKind] entries that resolve to
 * the same `.glb` asset path so Filament allocates each mesh/texture once.
 */
internal data class StageEnemyPoolPlan(
    val modelPath: String,
    val kindCounts: Map<EnemyKind, Int>
) {
    val totalInstances: Int get() = kindCounts.values.sum()
}

internal fun planStageEnemyPools(enemies: List<DioramaEnemy>): List<StageEnemyPoolPlan> {
    if (enemies.isEmpty()) return emptyList()
    val byPath = LinkedHashMap<String, LinkedHashMap<EnemyKind, Int>>()
    for (enemy in enemies) {
        val path = stageEnemyModelPath(enemy.kind)
        val kindMap = byPath.getOrPut(path) { LinkedHashMap() }
        kindMap[enemy.kind] = (kindMap[enemy.kind] ?: 0) + 1
    }
    return byPath.entries.map { (path, counts) ->
        StageEnemyPoolPlan(modelPath = path, kindCounts = counts)
    }
}

internal fun stageEnemyClip(e: DioramaEnemy): CityCharacterClip = when {
    e.isFlattenedAccordion || e.stunned -> CityCharacterClip("hit_stagger")
    e.launched -> CityCharacterClip("fall", true)
    abs(e.vx) > 1f -> CityCharacterClip("run", true)
    else -> CityCharacterClip("idle", true)
}

internal fun isStageActorInView(worldX: Float, camX: Float, halfExtent: Float = 11f): Boolean =
    abs(worldX - camX) <= halfExtent
