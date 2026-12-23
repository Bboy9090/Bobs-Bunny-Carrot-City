package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import com.bluephoenixstudios.bobsbunnycarrotcity.game.LevelBuilder
import com.bluephoenixstudios.bobsbunnycarrotcity.model.CartoonHealthState
import com.bluephoenixstudios.bobsbunnycarrotcity.model.EnemyKind
import com.bluephoenixstudios.bobsbunnycarrotcity.model.GameCatalog
import com.bluephoenixstudios.bobsbunnycarrotcity.model.stageEnemyModelPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StageRenderOptimizerTest {

    @Test
    fun planStageEnemyPools_deduplicatesSharedGlbsAcrossAll20CatalogStages() {
        var stagesWithSharedGlbs = 0
        for (stage in GameCatalog.stages) {
            val built = LevelBuilder.buildStage(stage)
            val snapshotEnemies = built.enemies.map {
                DioramaEnemy(it.x, it.y, it.kind, it.isFlattenedAccordion, it.vx, it.isLaunchedSkyward, it.bossStunTimer > 0f)
            }
            val plans = planStageEnemyPools(snapshotEnemies)
            val paths = plans.map { it.modelPath }
            assertEquals("Duplicate GLB model path in stage ${stage.code}", paths.size, paths.toSet().size)

            val expectedCounts = snapshotEnemies.groupingBy { it.kind }.eachCount()
            val plannedCounts = mutableMapOf<EnemyKind, Int>()
            for (plan in plans) {
                assertTrue("Plan totalInstances must be positive in ${stage.code}", plan.totalInstances > 0)
                for ((kind, count) in plan.kindCounts) {
                    assertEquals(plan.modelPath, stageEnemyModelPath(kind))
                    plannedCounts[kind] = (plannedCounts[kind] ?: 0) + count
                }
            }
            assertEquals("Enemy counts altered in stage ${stage.code}", expectedCounts, plannedCounts)

            if (plans.size < expectedCounts.size) {
                stagesWithSharedGlbs++
            }
        }
        assertTrue("Expected shared GLB deduplication across multi-fox / boss stages", stagesWithSharedGlbs > 0)
        assertTrue(planStageEnemyPools(emptyList()).isEmpty())
    }

    @Test
    fun stageClip_coversAllPlayerMovementAndAbilityStates() {
        val emptyStage = DioramaStageSnapshot(1000f, emptyList(), emptyList(), emptyList(), emptyList())
        fun frame(
            vx: Float = 0f,
            vy: Float = 0f,
            grounded: Boolean = true,
            burrowing: Boolean = false,
            gliding: Boolean = false,
            trollDash: Float = 0f
        ) = DioramaFrameSnapshot(
            skyTop = androidx.compose.ui.graphics.Color.Blue,
            playerX = 0f,
            playerY = LevelBuilder.GROUND_Y,
            playerVx = vx,
            playerVy = vy,
            facingRight = true,
            frameTick = 0,
            screenShakeTimer = 0f,
            isGrounded = grounded,
            invulnerableTimer = 0f,
            isBurrowing = burrowing,
            trollDashTimer = trollDash,
            squashStretchX = 1f,
            squashStretchY = 1f,
            healthState = CartoonHealthState.FULL_SWAG,
            isHelicopterGliding = gliding,
            isShowingDontLookDown = false,
            earSpinAngle = 0f,
            stageData = emptyStage,
            particles = emptyList()
        )

        assertEquals(CityCharacterClip("dash_slam"), stageClip(frame(trollDash = 0.25f)))
        assertEquals(CityCharacterClip("fall_glide", true), stageClip(frame(grounded = false, gliding = true)))
        assertEquals(CityCharacterClip("ability_cast", true), stageClip(frame(burrowing = true)))
        assertEquals(CityCharacterClip("jump"), stageClip(frame(grounded = false, vy = -4f)))
        assertEquals(CityCharacterClip("fall", true), stageClip(frame(grounded = false, vy = 4f)))
        assertEquals(CityCharacterClip("run", true), stageClip(frame(vx = 3f)))
        assertEquals(CityCharacterClip("idle", true), stageClip(frame(vx = 0.2f)))
    }

    @Test
    fun stageEnemyClip_coversStaggerLaunchedRunAndIdle() {
        assertEquals(
            CityCharacterClip("hit_stagger"),
            stageEnemyClip(DioramaEnemy(0f, 0f, EnemyKind.SLY_SCOUT, isFlattenedAccordion = true, vx = 5f))
        )
        assertEquals(
            CityCharacterClip("hit_stagger"),
            stageEnemyClip(DioramaEnemy(0f, 0f, EnemyKind.DON_FOXONE_BOSS, isFlattenedAccordion = false, stunned = true))
        )
        assertEquals(
            CityCharacterClip("fall", true),
            stageEnemyClip(DioramaEnemy(0f, 0f, EnemyKind.WRENCH_FOX, isFlattenedAccordion = false, launched = true))
        )
        assertEquals(
            CityCharacterClip("run", true),
            stageEnemyClip(DioramaEnemy(0f, 0f, EnemyKind.STREET_SWEEPER, isFlattenedAccordion = false, vx = -2.5f))
        )
        assertEquals(
            CityCharacterClip("idle", true),
            stageEnemyClip(DioramaEnemy(0f, 0f, EnemyKind.SLY_SCOUT, isFlattenedAccordion = false, vx = 0.4f))
        )
    }

    @Test
    fun stageWorldYAndVisibilityBoundaryChecks() {
        assertEquals(0f, stageWorldY(LevelBuilder.GROUND_Y), 1e-5f)
        assertEquals(1f, stageWorldY(LevelBuilder.GROUND_Y - 100f), 1e-5f)
        assertTrue(isStageActorInView(10f, 10f))
        assertTrue(isStageActorInView(21f, 10f))
        assertFalse(isStageActorInView(21.01f, 10f))
        assertTrue(isStageActorInView(23f, 10f, halfExtent = 13f))
    }

    @Test
    fun resolveModelBudgetProfile_matchesHighMediumAndLowLodBudgets() {
        val high = resolveModelBudgetProfile("models/characters/bobs_bunny_classic.glb")
        assertEquals(1024, high.shadowMapSize)
        assertFalse(high.lowHdrColorBuffer)
        assertTrue(high.enableFxaa)
        assertTrue(high.enableBloom)
        assertFalse(high.enableDynamicResolution)

        val med = resolveModelBudgetProfile("models/characters/bobs_bunny_classic_lod1.glb")
        assertEquals(1024, med.shadowMapSize)
        assertFalse(med.lowHdrColorBuffer)
        assertTrue(med.enableFxaa)
        assertTrue(med.enableBloom)
        assertTrue(med.enableDynamicResolution)
        assertEquals(0.70f, med.minScale, 1e-5f)
        assertEquals(0.90f, med.maxScale, 1e-5f)

        val low = resolveModelBudgetProfile("models/characters/bobs_bunny_adventure_lod2.glb")
        assertEquals(512, low.shadowMapSize)
        assertTrue(low.lowHdrColorBuffer)
        assertFalse(low.enableFxaa)
        assertFalse(low.enableBloom)
        assertTrue(low.enableDynamicResolution)
        assertEquals(0.55f, low.minScale, 1e-5f)
        assertEquals(0.72f, low.maxScale, 1e-5f)
    }
}
