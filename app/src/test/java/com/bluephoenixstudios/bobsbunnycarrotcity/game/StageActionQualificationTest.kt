package com.bluephoenixstudios.bobsbunnycarrotcity.game

import androidx.compose.ui.graphics.Color
import com.bluephoenixstudios.bobsbunnycarrotcity.audio.CartoonSoundEngine
import com.bluephoenixstudios.bobsbunnycarrotcity.model.GameCatalog
import com.bluephoenixstudios.bobsbunnycarrotcity.model.PlayableHero
import com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d.DioramaFrameSnapshot
import org.junit.Assert.*
import org.junit.Test

class StageActionQualificationTest {
    private fun stage(hero:PlayableHero=PlayableHero.BOBS_BUNNY) = CartoonStageEngine(
        stageConfig=GameCatalog.stages.first(), selectedHero=hero, equippedBadgeId="",
        trailColor=Color.White,soundEngine=CartoonSoundEngine()
    )
    @Test fun allPlayableSpecialsExposeActualWindowAndRejectRepeatedPress() {
        for(hero in PlayableHero.entries) {
            val stage=stage(hero)
            assertTrue(hero.name,stage.triggerTrollDashOrAction())
            val timer=stage.trollDashTimer
            val carrots=stage.collectedCarrots
            val swag=stage.swagMeter
            assertTrue(timer>0f)
            assertEquals(timer,stage.specialDuration,0f)
            assertFalse(stage.triggerTrollDashOrAction())
            assertEquals(carrots,stage.collectedCarrots)
            assertEquals(swag,stage.swagMeter,0f)
            assertEquals(timer,stage.trollDashTimer,0f)
            val frame=DioramaFrameSnapshot.capture(stage)
            assertEquals(timer,frame.specialDuration,0f)
            stage.trollDashTimer=0f
            assertTrue(stage.triggerTrollDashOrAction())
        }
    }
    @Test fun jumpReportsExhaustionAndFinishedStageInsteadOfFalseSuccess() {
        val stage=stage()
        assertTrue(stage.triggerJump())
        assertTrue(stage.triggerJump())
        assertFalse(stage.triggerJump())
        assertEquals(2,stage.jumpCount)
        stage.isStageFailed=true
        assertFalse(stage.triggerJump())
        assertFalse(stage.triggerTrollDashOrAction())
    }
    @Test fun renderSnapshotCarriesSimulationTimeNotAnAssumedRefreshRate() {
        val stage=stage()
        stage.stepFrame(.025f)
        assertEquals(stage.stageTimeSeconds,DioramaFrameSnapshot.capture(stage).stageTimeSeconds,0f)
        assertTrue(stage.stageTimeSeconds>0f)
    }
}
