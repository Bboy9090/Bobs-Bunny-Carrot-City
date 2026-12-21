package com.bluephoenixstudios.bobsbunnycarrotcity.audio

import org.junit.Assert.*
import org.junit.Test

class GameplayAudioDirectorTest {
    @Test fun shortThreatDoesNotRestartMusicAndContinuousThreatActivatesOnce(){
        val d=CityMusicDirector()
        repeat(10){assertNull(d.step(true,.05f))}
        assertNull(d.step(false,.02f))
        repeat(20){assertNull(d.step(true,.05f))}
        val events=(1..10).mapNotNull{d.step(true,.05f)}
        assertEquals(listOf(MusicScene.CHASE),events)
        repeat(60){assertNull(d.step(true,.05f))}
    }
    @Test fun combatMusicSurvivesBriefRespiteAndReturnsOnce(){
        val d=CityMusicDirector()
        repeat(30){d.step(true,.05f)}
        repeat(80){assertNull(d.step(false,.05f))}
        assertNull(d.step(true,.01f))
        repeat(80){assertNull(d.step(false,.05f))}
        val events=(1..30).mapNotNull{d.step(false,.05f)}
        assertEquals(listOf(MusicScene.CITY),events)
        assertFalse(d.battle)
        assertNull(d.step(true,Float.NaN))
    }
    @Test fun footstepsOnlyFromGroundedDistance(){
        val cue=StrideCue(1f,.5f)
        repeat(20){assertFalse(cue.update(true,0f))}
        assertFalse(cue.update(true,.4f));assertFalse(cue.update(true,.4f))
        assertTrue(cue.update(true,.3f))
        assertFalse(cue.update(true,.4f));assertFalse(cue.update(false,.4f))
        assertFalse(cue.update(true,.4f));assertFalse(cue.update(true,9f))
        assertFalse(cue.update(true,.4f));assertFalse(cue.update(true,Float.NaN))
        assertFalse(cue.update(true,.4f))
    }
}
