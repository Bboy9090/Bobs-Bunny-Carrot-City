package com.bluephoenixstudios.bobsbunnycarrotcity.model

/**
 * Asset identity routing for villain/enemy 3D models.
 * Every EnemyKind maps to its own unique Meshy-generated GLB asset.
 */

internal fun stageEnemyModelPath(kind: EnemyKind): String = when (kind) {
    EnemyKind.SLY_SCOUT -> "models/villains/sly_scout_fox.glb"
    EnemyKind.STREET_SWEEPER -> "models/villains/sly_scout_fox.glb"
    EnemyKind.WRENCH_FOX -> "models/villains/wrench_fox.glb"
    EnemyKind.MECHA_FOX -> "models/villains/mecha_fox.glb"
    EnemyKind.GLADIATOR_FOX -> "models/villains/gladiator_fox.glb"
    EnemyKind.ILLUSION_PHANTOM -> "models/villains/illusion_phantom.glb"
    EnemyKind.DON_FOXONE_BOSS -> "models/villains/don_foxone.glb"
    EnemyKind.GREAT_FURTINI_BOSS -> "models/villains/great_furtini.glb"
    EnemyKind.WRENCH_BOSS -> "models/villains/wrench_fox.glb"
    EnemyKind.EMPRESS_BUNZILLA_BOSS -> "models/villains/empress_bunzilla.glb"
    EnemyKind.GOLDEN_GUARDIAN_BOSS -> "models/villains/golden_guardian_boss.glb"
    EnemyKind.OMEGA_ANIMATOR_BOSS -> "models/villains/omega_animator_boss.glb"
}

internal fun stageEnemyHeight(kind: EnemyKind): Float = when {
    kind.isBoss -> 2.4f
    else -> 1.28f
}
