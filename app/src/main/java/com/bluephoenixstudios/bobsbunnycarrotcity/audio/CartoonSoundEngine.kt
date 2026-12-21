package com.bluephoenixstudios.bobsbunnycarrotcity.audio

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.animation.LinearInterpolator
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.util.Log
import com.bluephoenixstudios.bobsbunnycarrotcity.R
import com.bluephoenixstudios.bobsbunnycarrotcity.game.CombatHitOutcome
import com.bluephoenixstudios.bobsbunnycarrotcity.game.DuoFinisherOutcome
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Every cue has a local, original waveform. No system tones, network or paid services. */
enum class AudioCue(val resource: Int, val gain: Float = 1f, val priority: Int = 1) {
    JUMP(R.raw.sfx_jump,.80f), PICKUP(R.raw.sfx_pickup,.75f), GOLDEN(R.raw.sfx_golden,.85f,2),
    BOING(R.raw.sfx_boing,.85f), BONK(R.raw.sfx_bonk,.90f,2), VICTORY(R.raw.sfx_victory,1f,3),
    DASH(R.raw.sfx_dash,.85f), HIT(R.raw.sfx_hit,.95f,2), HEAVY(R.raw.sfx_heavy,1f,2),
    WHIFF(R.raw.sfx_whiff,.55f), ASSIST(R.raw.sfx_assist,.89f,2), DUO(R.raw.sfx_duo,1f,3),
    PASS(R.raw.sfx_pass,.75f), SHOOT(R.raw.sfx_shoot,.8f), SWISH(R.raw.sfx_swish,.95f,3),
    STEAL(R.raw.sfx_steal,.85f,2), SWITCH(R.raw.sfx_switch,.65f), DENY(R.raw.sfx_deny,.55f),
    LAND(R.raw.sfx_land,.65f), FOOTSTEP(R.raw.sfx_footstep,.42f), DUO_STING(R.raw.sfx_duo_sting,.38f,2)
}

enum class MusicScene(val resource: Int) {
    HUB(R.raw.music_hub), STAGE(R.raw.music_stage), CITY(R.raw.music_city),
    COURT(R.raw.music_court), CHASE(R.raw.music_chase)
}

enum class AmbientScene(val resource:Int,val gain:Float) {
    STAGE(R.raw.ambience_stage,.22f), CITY(R.raw.ambience_city,.20f), COURT(R.raw.ambience_court,.22f)
}

/** Type-safe mapping; rejected moves and real whiffs cannot emit a damage cue. */
internal fun combatAudioCue(hit: CombatHitOutcome): AudioCue = when {
    !hit.accepted -> AudioCue.DENY
    hit.damageDealt <= 0 -> AudioCue.WHIFF
    hit.damageDealt >= 24 -> AudioCue.HEAVY
    else -> AudioCue.HIT
}
internal fun duoAudioCue(hit: DuoFinisherOutcome): AudioCue = when {
    !hit.executed -> AudioCue.DENY
    hit.enemiesHit <= 0 || hit.totalDamage <= 0 -> AudioCue.WHIFF
    else -> AudioCue.DUO
}

/** Untrusted stored or slider inputs must never send NaN/Infinity to Android audio APIs. */
internal fun finiteGameVolume(value: Float, fallback: Float): Float =
    if (value.isFinite()) value.coerceIn(0f, 1f) else fallback.coerceIn(0f, 1f)

internal fun effectiveSfxGain(volume: Float, cueGain: Float, duck: Float): Float =
    finiteGameVolume(volume,0f) * finiteGameVolume(cueGain,0f) * finiteGameVolume(duck,0f)

class CartoonSoundEngine(context: Context? = null) {
    private val app = context?.applicationContext
    private val prefs = app?.getSharedPreferences("carrot_city_audio", Context.MODE_PRIVATE)
    private val manager = app?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val attrs = app?.let {
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    }
    var musicVolume: Float = finiteGameVolume(prefs?.getFloat("music_volume", .45f) ?: .45f, .45f)
        private set
    var sfxVolume: Float = finiteGameVolume(prefs?.getFloat("sfx_volume", .75f) ?: .75f, .75f)
        private set
    var soundEnabled: Boolean = true
        set(value) { field=value; if(!value) stopEffects(); reconcileAmbience() }
    private var foreground=false
    private var focused=false
    private var duck=1f
    private var gameplayPaused=false
    private var released=false
    private var focusRequest: AudioFocusRequest? = null
    private var pool: SoundPool? = null
    private val sampleIds=mutableMapOf<AudioCue,Int>()
    private val loaded=mutableSetOf<Int>()
    private val ambienceIds=mutableMapOf<AmbientScene,Int>()
    private var ambienceScene:AmbientScene?=null
    private var ambienceStream=0
    private var footPitch=1f
    private data class EffectVoice(val id: Int, val gain: Float)
    private val streams=ArrayDeque<EffectVoice>()
    // Event presentation is independent of sound volume or focus.
    private val eventFlow=MutableSharedFlow<AudioCue>(extraBufferCapacity=8)
    val feedback=eventFlow.asSharedFlow()
    private var selectedScene=MusicScene.HUB
    private var playingScene: MusicScene?=null
    private var player: MediaPlayer?=null
    private var prepared=false
    private var scoreGain=1f
    private var fadeTarget=1f
    private var scoreFade:ValueAnimator?=null

    init {
        if (app != null && attrs != null) {
            try {
                pool=SoundPool.Builder().setMaxStreams(7)
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
                pool?.setOnLoadCompleteListener { _, id, status ->
                    if(!released && status==0) {
                        loaded.add(id)
                        if(ambienceScene?.let { ambienceIds[it] }==id) reconcileAmbience()
                    } else if(status!=0) Log.e(TAG,"Audio sample failed to decode: id=$id status=$status")
                }
                for(cue in AudioCue.entries) {
                    val id=pool?.load(app,cue.resource,cue.priority) ?: 0
                    if(id!=0) sampleIds[cue]=id else Log.e(TAG,"Unable to enqueue ${cue.name}")
                }
                for(scene in AmbientScene.entries) {
                    val id=pool?.load(app,scene.resource,4) ?: 0
                    if(id!=0) ambienceIds[scene]=id else Log.e(TAG,"Unable to enqueue ambience ${scene.name}")
                }
                focusRequest=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs).setWillPauseWhenDucked(false)
                    .setOnAudioFocusChangeListener { change -> onFocusChange(change) }.build()
            } catch(e: RuntimeException) { Log.e(TAG,"Game audio initialization failed",e) }
        }
    }

    fun setVolumes(music: Float, sfx: Float) {
        musicVolume=finiteGameVolume(music, musicVolume); sfxVolume=finiteGameVolume(sfx, sfxVolume)
        prefs?.edit()?.putFloat("music_volume",musicVolume)?.putFloat("sfx_volume",sfxVolume)?.apply()
        if (sfxVolume==0f) stopEffects() else applyEffectVolumes()
        if (musicVolume==0f) closeMusic()
        if (foreground && musicVolume==0f && sfxVolume==0f) abandonFocus()
        else if(foreground) requestFocus()
        applyMusicVolume()
        reconcileMusic()
        reconcileAmbience()
    }

    fun setForeground(active: Boolean) {
        if(released || foreground==active) return
        foreground=active
        if(active) { requestFocus(); reconcileMusic(); reconcileAmbience() }
        else { stopEffects(); stopAmbience(); pauseMusic(); abandonFocus() }
    }

    fun selectMusic(scene: MusicScene) {
        if(released) return
        selectedScene=scene
        reconcileMusic()
    }

    fun selectAmbience(scene:AmbientScene?) {
        if(released) return
        if(ambienceScene!=scene) { stopAmbience(); ambienceScene=scene }
        reconcileAmbience()
    }

    private fun stopAmbience() {
        if(ambienceStream!=0) { pool?.stop(ambienceStream); ambienceStream=0 }
    }

    private fun reconcileAmbience() {
        val scene=ambienceScene
        if(released || !foreground || !focused || gameplayPaused || !soundEnabled || sfxVolume<=0f || scene==null) {
            stopAmbience();return
        }
        val id=ambienceIds[scene] ?: return
        if(id !in loaded) return
        val volume=sfxVolume*scene.gain*duck
        if(ambienceStream==0) {
            // One reserved loop voice; highest priority prevents one-shots stealing it.
            ambienceStream=pool?.play(id,volume,volume,4,-1,1f) ?: 0
            if(ambienceStream==0) Log.w(TAG,"Ambience voice unavailable: ${scene.name}")
            else Log.i(TAG,"Ambience started: ${scene.name}")
        } else pool?.setVolume(ambienceStream,volume,volume)
    }

    fun setGameplayPaused(paused:Boolean) {
        gameplayPaused=paused
        if(paused) stopEffects()
        reconcileMusic()
        reconcileAmbience()
    }

    private fun requestFocus() {
        if(released || !foreground || focused || (musicVolume==0f && sfxVolume==0f)) return
        val request=focusRequest ?: return
        focused=manager?.requestAudioFocus(request)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if(!focused) Log.w(TAG,"Game audio focus not granted")
    }
    private fun abandonFocus() {
        focusRequest?.let { manager?.abandonAudioFocusRequest(it) }
        focused=false; duck=1f
    }
    private fun onFocusChange(change: Int) {
        if(released || !foreground) return
        when(change) {
            AudioManager.AUDIOFOCUS_GAIN -> { focused=true;duck=1f }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> { duck=.25f }
            AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                focused=false; stopEffects(); stopAmbience(); pauseMusic()
            }
        }
        applyMusicVolume(); applyEffectVolumes(); reconcileMusic(); reconcileAmbience()
    }

    private fun canPlayMusic()=foreground && focused && !released && !gameplayPaused && musicVolume>0f
    private fun reconcileMusic() {
        if(!canPlayMusic()) { pauseMusic(); return }
        if(player!=null && playingScene!=selectedScene) {
            // One decoder only: fade the current score out before opening the new score.
            // A changed selection during this fade is resolved from the latest selectedScene.
            val playing=try { prepared && player?.isPlaying==true }
                catch(e:IllegalStateException) { Log.e(TAG,"Unable to read score state",e);false }
            if(playing) {
                if(scoreFade!=null && fadeTarget==0f) return
                fadeScoreTo(0f,160L) { closeMusic();reconcileMusic() }
            } else { closeMusic();reconcileMusic() }
            return
        }
        if(player==null) {
            val context=app ?: return
            val mp=MediaPlayer()
            player=mp; playingScene=selectedScene; prepared=false
            try {
                mp.setAudioAttributes(attrs!!)
                val fd=context.resources.openRawResourceFd(selectedScene.resource)
                    ?: error("Missing uncompressed score resource ${selectedScene.name}")
                fd.use { mp.setDataSource(it.fileDescriptor,it.startOffset,it.length) }
                mp.isLooping=true
                mp.setOnPreparedListener {
                    if(player===it && !released) {
                        prepared=true
                        if(canPlayMusic() && playingScene==selectedScene) startPreparedScore(it)
                        else if(playingScene!=selectedScene) reconcileMusic()
                    }
                }
                mp.setOnErrorListener { instance,what,extra ->
                    Log.e(TAG,"Music decode/playback error: ${playingScene?.name} $what/$extra")
                    if(player===instance) closeMusic()
                    true
                }
                mp.prepareAsync()
            } catch(e:Exception) { Log.e(TAG,"Unable to prepare ${selectedScene.name}",e);closeMusic() }
        } else if(prepared) {
            try {
                val mp=player ?: return
                if(!mp.isPlaying) startPreparedScore(mp)
                else if(scoreFade!=null && fadeTarget==0f) fadeScoreTo(1f,160L)
            } catch(e:IllegalStateException) { Log.e(TAG,"Unable to resume game music",e);closeMusic() }
        }
    }

    private fun startPreparedScore(mp:MediaPlayer) {
        try {
            cancelScoreFade()
            scoreGain=0f
            applyMusicVolume()
            if(player!==mp || !canPlayMusic()) return
            mp.start()
            Log.i(TAG,"Music started: ${playingScene?.name}")
            fadeScoreTo(1f,240L)
        } catch(e:IllegalStateException) { Log.e(TAG,"Unable to start score",e);closeMusic() }
    }

    private fun cancelScoreFade() {
        val old=scoreFade
        scoreFade=null
        old?.cancel() // stale listeners cannot run completion against a replacement player
    }

    private fun fadeScoreTo(target:Float,duration:Long,onComplete:()->Unit={}) {
        cancelScoreFade()
        val from=scoreGain
        fadeTarget=target
        if(from==target) { onComplete();return }
        val animation=ValueAnimator.ofFloat(0f,1f)
        scoreFade=animation
        animation.duration=duration
        animation.interpolator=LinearInterpolator()
        animation.addUpdateListener {
            if(scoreFade===animation) {
                scoreGain=ScoreFadeCurve.gain(from,target,it.animatedValue as Float)
                applyMusicVolume()
            }
        }
        animation.addListener(object:AnimatorListenerAdapter() {
            override fun onAnimationEnd(animator:Animator) {
                if(scoreFade!==animation) return
                scoreFade=null
                scoreGain=target
                applyMusicVolume()
                onComplete()
            }
        })
        animation.start()
    }

    private fun applyMusicVolume() {
        if(prepared) try {
            val gain=musicVolume*duck*scoreGain
            player?.setVolume(gain,gain)
        } catch(e:IllegalStateException) { Log.e(TAG,"Unable to apply score gain",e);closeMusic() }
    }
    private fun pauseMusic() {
        cancelScoreFade()
        scoreGain=1f
        if(prepared) try { if(player?.isPlaying==true) player?.pause() }
        catch(e:IllegalStateException) { Log.e(TAG,"Unable to pause music",e);closeMusic() }
    }
    private fun closeMusic() {
        cancelScoreFade()
        scoreGain=1f
        val old=player; player=null;prepared=false;playingScene=null
        old?.release()
    }
    private fun applyEffectVolumes() {
        for (voice in streams) {
            val gain=effectiveSfxGain(sfxVolume,voice.gain,duck)
            pool?.setVolume(voice.id,gain,gain)
        }
    }
    private fun stopEffects() { while(streams.isNotEmpty()) pool?.stop(streams.removeFirst().id) }

    fun play(cue: AudioCue) {
        if(!released && !gameplayPaused)eventFlow.tryEmit(cue)
        if(released || !foreground || !focused || !soundEnabled || sfxVolume<=0f || gameplayPaused) return
        playSample(cue)
        // A musical punctuation layer for confirmed duo damage. No extra feedback event.
        if(cue==AudioCue.DUO) playSample(AudioCue.DUO_STING)
    }

    private fun playSample(cue:AudioCue) {
        val id=sampleIds[cue] ?: return
        if(id !in loaded) return // no stale/delayed gameplay cue while loading
        val volume=effectiveSfxGain(sfxVolume,cue.gain,duck)
        val rate=if(cue==AudioCue.FOOTSTEP) {
            footPitch=if(footPitch>1f) .94f else 1.06f
            footPitch
        } else 1f
        val stream=pool?.play(id,volume,volume,cue.priority,0,rate) ?: 0
        if(stream!=0) {
            if(streams.size>=6) pool?.stop(streams.removeFirst().id)
            streams.addLast(EffectVoice(stream,cue.gain))
        } else Log.w(TAG,"No audio voice available: ${cue.name}")
    }
    fun playJump()=play(AudioCue.JUMP)
    fun playCarrotPickup(isGolden:Boolean=false)=play(if(isGolden)AudioCue.GOLDEN else AudioCue.PICKUP)
    fun playBoing()=play(AudioCue.BOING)
    fun playBonk()=play(AudioCue.BONK)
    fun playVictoryFanfare()=play(AudioCue.VICTORY)

    fun release() {
        if(released) return
        released=true;foreground=false
        stopEffects();stopAmbience();closeMusic();abandonFocus()
        pool?.release();pool=null;loaded.clear();sampleIds.clear();ambienceIds.clear()
    }
    companion object { private const val TAG="CarrotCityAudio" }
}
