package com.bluephoenixstudios.bobsbunnycarrotcity.game

import androidx.compose.ui.graphics.Color
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.CartoonSoundEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.model.BiomeTheme
import com.bluephoenixstudios.bobsbunnycarrotcity.model.CartoonHealthState
import com.bluephoenixstudios.bobsbunnycarrotcity.model.EnemyKind
import com.bluephoenixstudios.bobsbunnycarrotcity.model.GameCatalog
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlayableHero
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PowerUpType
import com.bluephoenixstudios.bobsbunnycarrotcity.model.StageConfig
import org.junit.Assert.*
import org.junit.Test

class CartoonStageEngineTest {

    private fun makeEngine(
        hero: PlayableHero = PlayableHero.BOBS_BUNNY,
        stage: StageConfig = GameCatalog.stages.first()
    ) = CartoonStageEngine(
        stageConfig = stage,
        selectedHero = hero,
        equippedBadgeId = "",
        trailColor = Color(0xFFFFD700),
        soundEngine = CartoonSoundEngine(null)
    )

    @Test fun initialStateIsConsistent() {
        val engine = makeEngine()
        assertEquals(160f, engine.playerX, 0.01f)
        assertEquals(LevelBuilder.GROUND_Y, engine.playerY, 0.01f)
        assertTrue(engine.isGrounded)
        assertFalse(engine.isStageCleared)
        assertFalse(engine.isStageFailed)
        assertEquals(CartoonHealthState.FULL_SWAG, engine.healthState)
        assertEquals(0, engine.collectedCarrots)
        assertEquals(0, engine.jumpCount)
    }

    @Test fun jumpLeavesGroundAndResetsOnLanding() {
        val engine = makeEngine()
        assertTrue(engine.triggerJump())
        assertFalse(engine.isGrounded)
        assertTrue(engine.playerVy < 0f)
        assertEquals(1, engine.jumpCount)
    }

    @Test fun doubleJumpAllowed() {
        val engine = makeEngine()
        engine.triggerJump()
        assertTrue(engine.triggerJump())
        assertEquals(2, engine.jumpCount)
        assertFalse(engine.triggerJump())
    }

    @Test fun tripleJumpForUnlockedHeroes() {
        for (hero in listOf(
            PlayableHero.GOLDEN_BOBS_CHAMPION,
            PlayableHero.REFORMED_DON_FOXONE
        )) {
            val engine = makeEngine(hero = hero)
            engine.triggerJump()
            engine.triggerJump()
            assertTrue("$hero should allow triple jump", engine.triggerJump())
            assertEquals(3, engine.jumpCount)
        }
    }

    @Test fun quadJumpForCosmicEmpress() {
        val engine = makeEngine(hero = PlayableHero.COSMIC_EMPRESS_BUNZILLA)
        repeat(4) { assertTrue(engine.triggerJump()) }
        assertEquals(4, engine.jumpCount)
        assertFalse(engine.triggerJump())
    }

    @Test fun trollDashSetsTimerAndVelocity() {
        val engine = makeEngine()
        assertTrue(engine.triggerTrollDashOrAction())
        assertTrue(engine.trollDashTimer > 0f)
        assertTrue(engine.playerVx != 0f)
    }

    @Test fun trollDashDeniedWhileAlreadyDashing() {
        val engine = makeEngine()
        engine.triggerTrollDashOrAction()
        assertFalse(engine.triggerTrollDashOrAction())
    }

    @Test fun stepFrameAdvancesTime() {
        val engine = makeEngine()
        engine.stepFrame(0.016f)
        assertTrue(engine.stageTimeSeconds > 0f)
        assertEquals(1, engine.frameTick)
    }

    @Test fun stepFrameDoesNothingAfterClear() {
        val engine = makeEngine()
        engine.isStageCleared = true
        val t = engine.stageTimeSeconds
        engine.stepFrame(0.016f)
        assertEquals(t, engine.stageTimeSeconds, 0.001f)
    }

    @Test fun stepFrameDoesNothingAfterFail() {
        val engine = makeEngine()
        engine.isStageFailed = true
        engine.stepFrame(0.016f)
        assertEquals(0f, engine.stageTimeSeconds, 0.001f)
    }

    @Test fun releaseHeldInputsClearsAllFlags() {
        val engine = makeEngine()
        engine.inputLeft = true
        engine.inputRight = true
        engine.inputJumpHeld = true
        engine.inputBurrowHeld = true
        engine.releaseHeldInputs()
        assertFalse(engine.inputLeft)
        assertFalse(engine.inputRight)
        assertFalse(engine.inputJumpHeld)
        assertFalse(engine.inputBurrowHeld)
    }

    @Test fun movementUpdatesPlayerPosition() {
        val engine = makeEngine()
        engine.inputRight = true
        val startX = engine.playerX
        engine.stepFrame(0.016f)
        assertTrue(engine.playerX > startX)
    }

    @Test fun starsCalculation() {
        val engine = makeEngine()
        // Fresh engine: stageTimeSeconds == 0 which beats par, so 2 stars
        assertEquals(2, engine.calculateStarsEarned())
        // Advance past par time to get 1 star with 0 carrots
        engine.stageTimeSeconds = engine.stageConfig.parTimeSeconds + 10f
        assertEquals(1, engine.calculateStarsEarned())
        engine.collectedCarrots = 16
        assertEquals(2, engine.calculateStarsEarned())
        engine.collectedCarrots = 30
        engine.collectedGoldenShards = 1
        assertEquals(3, engine.calculateStarsEarned())
    }

    @Test fun performStyleMoveAcceptedAndScored() {
        val engine = makeEngine()
        val result = engine.performStyleMove(CarrotLegendMove.EAR_COPTER_SPIN)
        assertTrue(result.accepted)
        assertTrue(engine.styleScore > 0)
    }

    @Test fun everyHeroHasUniqueOpeningQuip() {
        val quips = PlayableHero.entries.map { hero ->
            makeEngine(hero = hero).bobsQuip
        }.toSet()
        assertEquals(PlayableHero.entries.size, quips.size)
    }

    @Test fun everyHeroCanTrollDash() {
        for (hero in PlayableHero.entries) {
            val engine = makeEngine(hero = hero)
            assertTrue("${hero.name} troll dash failed", engine.triggerTrollDashOrAction())
            assertTrue(engine.trollDashTimer > 0f)
        }
    }

    @Test fun stageDataHasPlatformsEnemiesAndCarrots() {
        val engine = makeEngine()
        assertTrue(engine.stageData.platforms.isNotEmpty())
        assertTrue(engine.stageData.enemies.isNotEmpty())
        assertTrue(engine.stageData.carrots.isNotEmpty())
        assertTrue(engine.stageData.goalX > 0f)
    }

    @Test fun gravityAppliesWhenAirborne() {
        val engine = makeEngine()
        engine.triggerJump()
        val vyAfterJump = engine.playerVy
        engine.stepFrame(0.016f)
        assertTrue(engine.playerVy > vyAfterJump)
    }

    @Test fun swagMeterDecaysOverTime() {
        val engine = makeEngine()
        engine.swagMeter = 0.5f
        engine.stepFrame(0.016f)
        assertTrue(engine.swagMeter < 0.5f)
    }

    @Test fun fallingOffWorldWithFullSwagRescues() {
        val engine = makeEngine()
        engine.playerY = LevelBuilder.GROUND_Y + 300f
        engine.isGrounded = false
        engine.playerVy = 500f
        engine.stepFrame(0.016f)
        assertEquals(CartoonHealthState.SCUFFED, engine.healthState)
        assertFalse(engine.isStageFailed)
    }

    @Test fun fallingOffWorldWhileScuffedFails() {
        val engine = makeEngine()
        engine.healthState = CartoonHealthState.SCUFFED
        engine.playerY = LevelBuilder.GROUND_Y + 300f
        engine.isGrounded = false
        engine.playerVy = 500f
        engine.stepFrame(0.016f)
        assertTrue(engine.isStageFailed)
    }
    @Test fun invalidFrameTimesDoNotAdvanceOrCorruptStage() {
        val engine = makeEngine()
        engine.inputRight = true
        val startX = engine.playerX
        for (dt in listOf(0f, -0.01f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)) {
            engine.stepFrame(dt)
            assertEquals(0, engine.frameTick)
            assertEquals(0f, engine.stageTimeSeconds, 0f)
            assertEquals(startX, engine.playerX, 0f)
        }
        engine.stepFrame(1f / 60f)
        assertEquals(1, engine.frameTick)
        assertTrue(engine.playerX > startX)
    }

    @Test fun squashRecoveryMatchesAt30And60Hz() {
        val at30 = makeEngine()
        val at60 = makeEngine()
        for (engine in listOf(at30, at60)) {
            engine.squashStretchX = 1.3f
            engine.squashStretchY = 0.7f
        }
        at30.stepFrame(1f / 30f)
        repeat(2) { at60.stepFrame(1f / 60f) }
        assertEquals(at30.squashStretchX, at60.squashStretchX, 0.0001f)
        assertEquals(at30.squashStretchY, at60.squashStretchY, 0.0001f)
        assertTrue(at30.squashStretchX < 1.3f)
        assertTrue(at30.squashStretchY > 0.7f)
    }
    @Test fun impactDurationBelongsToWinningIntensity() {
        val engine = makeEngine()
        engine.triggerScreenShake(0.3f, 18f)
        engine.triggerScreenShake(1f, 4f)
        assertEquals(0.3f, engine.screenShakeTimer, 0f)
        assertEquals(18f, engine.screenShakeIntensity, 0f)
        repeat(9) { engine.stepFrame(0.04f) }
        assertEquals(0f, engine.screenShakeTimer, 0f)
        assertEquals(0f, engine.screenShakeIntensity, 0f)

        engine.triggerScreenShake(1f, 4f)
        engine.triggerScreenShake(0.15f, 18f)
        assertEquals(0.15f, engine.screenShakeTimer, 0f)
        assertEquals(18f, engine.screenShakeIntensity, 0f)
        engine.triggerScreenShake(0.2f, 18f)
        assertEquals(0.2f, engine.screenShakeTimer, 0f)
    }

    @Test fun weakerImpactDoesNotReplaceActiveStrongShake() {
        val engine = makeEngine()
        engine.triggerScreenShake(0.4f, 16f)
        engine.triggerScreenShake(0.1f, 4f)
        assertEquals(0.4f, engine.screenShakeTimer, 0f)
        assertEquals(16f, engine.screenShakeIntensity, 0f)
        engine.triggerScreenShake(Float.NaN, 100f)
        engine.triggerScreenShake(1f, Float.POSITIVE_INFINITY)
        assertEquals(0.4f, engine.screenShakeTimer, 0f)
        assertEquals(16f, engine.screenShakeIntensity, 0f)
        repeat(12) { engine.stepFrame(0.04f) }
        assertEquals(0f, engine.screenShakeTimer, 0f)
        assertEquals(0f, engine.screenShakeIntensity, 0f)
    }
}
