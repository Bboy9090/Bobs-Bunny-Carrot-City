package com.bluephoenixstudios.bobsbunnycarrotcity.audio;

/** Smoothstep gain for a sequential one-player fade; volume and ducking are applied separately. */
public final class ScoreFadeCurve {
    private ScoreFadeCurve(){}
    public static float gain(float from,float to,float fraction) {
        if(!Float.isFinite(fraction)) return from;
        float t=Math.max(0,Math.min(1,fraction));
        return from+(to-from)*(t*t*(3-2*t));
    }
}
