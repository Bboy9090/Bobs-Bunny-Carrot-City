package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d

import com.bluephoenixstudios.bobsbunnycarrotcity.game.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI

class ActorMotionQualificationTest {
    @Test fun actualTravelOverridesLookingAtTheBallOrPlayer() {
        assertEquals((PI/2).toFloat(),travelYaw(1f,0f,-1f,0f),.0001f)
        assertEquals((-PI/2).toFloat(),travelYaw(-1f,0f,1f,0f),.0001f)
        assertEquals((PI/2).toFloat(),travelYaw(0f,0f,1f,0f),.0001f)
    }
    @Test fun stationaryEnemyDoesNotRunAndAttackKeepsPriority() {
        val e=CityEnemy("e","Enemy",0f,0f,0f,0f,0f)
        assertEquals("idle",enemyCityClip(e,false).name)
        e.actualVx=2f;assertEquals("run",enemyCityClip(e,false).name)
        e.attackWindup=.3f;assertEquals("attack_1",enemyCityClip(e,false).name)
        e.hitStunTimer=.2f;assertEquals("hit_reaction",enemyCityClip(e,false).name)
        assertEquals("idle",enemyCityClip(e,true).name)
    }
    @Test fun actualCourtActionsHaveExistingSemanticPoseNotInventedSportClips() {
        assertEquals("ability_cast",selectCourtCharacterClip(0f,false,0f,0f,CourtPoseAction.SHOOT).name)
        assertEquals("ability_cast",selectCourtCharacterClip(0f,false,0f,0f,CourtPoseAction.PASS).name)
        assertEquals("dodge",selectCourtCharacterClip(0f,false,0f,0f,CourtPoseAction.CROSSOVER).name)
        assertEquals("parry",selectCourtCharacterClip(0f,false,0f,0f,CourtPoseAction.BLOCK).name)
        assertEquals("hit_stagger",selectCourtCharacterClip(0f,true,5f,0f,CourtPoseAction.SHOOT).name)
    }
}
