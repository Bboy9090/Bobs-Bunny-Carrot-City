package com.bluephoenixstudios.bobsbunnycarrotcity.audio

/** Hysteresis based on actual simulated proximity, not wall-clock or button presses. */
internal class CityMusicDirector {
    private var threatTime=0f
    private var safeTime=0f
    var battle=false
        private set
    /** Returns a new scene only on a transition, otherwise null. */
    fun step(threat:Boolean, dt:Float):MusicScene? {
        if(!dt.isFinite() || dt<=0f) return null
        if(threat) { threatTime=(threatTime+dt).coerceAtMost(1.2f);safeTime=0f }
        else { safeTime=(safeTime+dt).coerceAtMost(5f);threatTime=0f }
        if(!battle && threatTime>=1.2f){battle=true;return MusicScene.CHASE}
        if(battle && safeTime>=5f){battle=false;return MusicScene.CITY}
        return null
    }
}

/** Footfalls require actual grounded travel. No standing, airborne or teleport cues. */
internal class StrideCue(private val stride:Float, private val maxStep:Float) {
    init {require(stride>0f && maxStep>0f)}
    private var covered=0f
    fun update(grounded:Boolean,distance:Float):Boolean {
        if(!grounded || !distance.isFinite() || distance<0f || distance>maxStep){
            covered=0f;return false
        }
        if(distance<=0f) return false
        covered+=distance
        if(covered<stride) return false
        covered%=stride
        return true
    }
}
