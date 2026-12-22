package com.bluephoenixstudios.bobsbunnycarrotcity.audio

import com.bluephoenixstudios.bobsbunnycarrotcity.game.CombatHitOutcome
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CombatMoveKind
import com.bluephoenixstudios.bobsbunnycarrotcity.game.DuoFinisherOutcome
import com.bluephoenixstudios.bobsbunnycarrotcity.game.DuoFinisherType
import org.junit.Assert.*
import org.junit.Test

class AudioCueTest {
    private fun hit(accepted:Boolean,damage:Int)=CombatHitOutcome(accepted,CombatMoveKind.LIGHT_1,damage,1,1,1f)
    @Test fun rejectedAndWhiffDoNotSoundLikeDamage() {
        assertEquals(AudioCue.DENY,combatAudioCue(hit(false,0)))
        assertEquals(AudioCue.WHIFF,combatAudioCue(hit(true,0)))
        assertEquals(AudioCue.HIT,combatAudioCue(hit(true,12)))
        assertEquals(AudioCue.HEAVY,combatAudioCue(hit(true,24)))
    }
    @Test fun duoOnlyConfirmedDamageProducesImpactCue() {
        val finisher=DuoFinisherType.CARROT_CANNONBALL
        assertEquals(AudioCue.DENY,duoAudioCue(DuoFinisherOutcome(false,finisher,0,0,0)))
        assertEquals(AudioCue.WHIFF,duoAudioCue(DuoFinisherOutcome(true,finisher,0,0,0)))
        assertEquals(AudioCue.DUO,duoAudioCue(DuoFinisherOutcome(true,finisher,1,58,10)))
    }
    @Test fun invalidMixerVolumePreservesLastKnownValidLevel() {
        assertEquals(.45f, finiteGameVolume(Float.NaN, .45f), 0f)
        assertEquals(.75f, finiteGameVolume(Float.POSITIVE_INFINITY, .75f), 0f)
        assertEquals(.75f, finiteGameVolume(Float.NEGATIVE_INFINITY, .75f), 0f)
        assertEquals(0f, finiteGameVolume(-.3f, .75f), 0f)
        assertEquals(1f, finiteGameVolume(4f, .75f), 0f)
        assertEquals(.2f, finiteGameVolume(.2f, .75f), 0f)
    }

    @Test fun allAssetsMapToDistinctResources() {
        val ids=AudioCue.entries.map { it.resource }+MusicScene.entries.map { it.resource }
        assertEquals(ids.size,ids.toSet().size)
        assertTrue(ids.all { it!=0 })
        assertTrue(AudioCue.entries.all { it.gain in 0f..1f })
    }
}
