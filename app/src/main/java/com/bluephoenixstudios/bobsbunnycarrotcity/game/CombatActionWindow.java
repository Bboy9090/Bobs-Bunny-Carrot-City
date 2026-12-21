package com.bluephoenixstudios.bobsbunnycarrotcity.game;

/** Ground-light sequence survives animation recovery, but expires after a bounded input window. */
public final class CombatActionWindow {
    private static final float CHAIN_WINDOW_SECONDS = 0.75f;
    private int lastLight;
    private float chainRemaining;

    public int nextLight() {
        return chainRemaining > 0f && lastLight < 3 ? lastLight + 1 : 1;
    }

    public boolean permits(int light, float recoveryRemaining, boolean aerial, boolean grounded) {
        if (!Float.isFinite(recoveryRemaining) || recoveryRemaining > 0f) return false;
        if (aerial && grounded) return false;
        return light == 0 || (grounded && light == nextLight());
    }

    public void accepted(int light, float recoverySeconds) {
        if (light < 1 || light > 3) {
            reset();
            return;
        }
        lastLight = light;
        chainRemaining = CHAIN_WINDOW_SECONDS + Math.max(0f, recoverySeconds);
    }

    public void step(float dt) {
        if (!Float.isFinite(dt) || dt <= 0f) return;
        chainRemaining = Math.max(0f, chainRemaining - dt);
        if (chainRemaining <= 0f) reset();
    }

    public void reset() {
        lastLight = 0;
        chainRemaining = 0f;
    }
}
