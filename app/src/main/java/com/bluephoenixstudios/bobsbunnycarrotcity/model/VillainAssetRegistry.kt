package com.bluephoenixstudios.bobsbunnycarrotcity.model

/**
 * Asset identity routing for villain/enemy 3D models.
 * Enemies without a unique Meshy-generated model share the closest
 * canonical asset until production art is delivered.
 */

internal fun stageEnemyModelPath(kind: EnemyKind): String = when (kind) {
    EnemyKind.SLY_SCOUT -> "models/villains/sly_scout_fox.glb"
    EnemyKind.STREET_SWEEPER -> "models/villains/sly_scout_fox.glb"
    EnemyKind.WRENCH_FOX -> "models/villains/wrench_fox.glb"
    EnemyKind.MECHA_FOX -> "models/villains/wrench_fox.glb"
    EnemyKind.GLADIATOR_FOX -> "models/villains/sly_scout_fox.glb"
    EnemyKind.ILLUSION_PHANTOM -> "models/villains/great_furtini.glb"
    EnemyKind.DON_FOXONE_BOSS -> "models/villains/don_foxone.glb"
    EnemyKind.GREAT_FURTINI_BOSS -> "models/villains/great_furtini.glb"
    EnemyKind.WRENCH_BOSS -> "models/villains/wrench_fox.glb"
    EnemyKind.EMPRESS_BUNZILLA_BOSS -> "models/villains/empress_bunzilla.glb"
    EnemyKind.GOLDEN_GUARDIAN_BOSS -> "models/villains/don_foxone.glb"
    EnemyKind.OMEGA_ANIMATOR_BOSS -> "models/villains/empress_bunzilla.glb"
}

internal fun stageEnemyHeight(kind: EnemyKind): Float = when {
    kind.isBoss -> 2.4f
    else -> 1.28f
}
