package com.bluephoenixstudios.bobsbunnycarrotcity.model

/** Asset identity routing only; neither visual nor hardware qualification is implied. */
internal fun stageHeroModelPath(hero: PlayableHero, bobPath: String): String = when (hero) {
    PlayableHero.BOBS_BUNNY -> bobPath
    PlayableHero.BRICK_BADGER -> "models/characters/brick_badger.glb"
    PlayableHero.ROXY_SPARKS -> "models/characters/roxy_sparks.glb"
    PlayableHero.GOLDEN_BOBS_CHAMPION -> "models/characters/golden24k_bobs.glb"
    PlayableHero.COSMIC_EMPRESS_BUNZILLA -> "models/villains/empress_bunzilla.glb"
    PlayableHero.REFORMED_DON_FOXONE -> "models/villains/don_foxone.glb"
}
