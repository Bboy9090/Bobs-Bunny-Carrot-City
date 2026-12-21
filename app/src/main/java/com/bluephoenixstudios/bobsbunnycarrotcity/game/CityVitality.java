package com.bluephoenixstudios.bobsbunnycarrotcity.game;

/** Shared party health. Hit damage occurs only at validated contact, not on windup. */
public final class CityVitality {
    public static final int MAX_HEALTH = 100;
    private int health = MAX_HEALTH;
    private float graceRemaining;

    public int getHealth() { return health; }
    public boolean isDefeated() { return health == 0; }

    public int hit(int damage, float horizontalMeters, float verticalMeters, boolean dodgeProtected) {
        if (damage <= 0 || health == 0 || dodgeProtected || graceRemaining > 0f
                || !Float.isFinite(horizontalMeters) || !Float.isFinite(verticalMeters)
                || horizontalMeters < 0f || verticalMeters < 0f
                || horizontalMeters > 2.3f || verticalMeters > 1.35f) return 0;
        int applied = Math.min(health, damage);
        health -= applied;
        graceRemaining = 0.65f;
        return applied;
    }

    public void step(float dt) {
        if (!Float.isFinite(dt) || dt <= 0f) return;
        graceRemaining = Math.max(0f, graceRemaining - dt);
    }

    public void recoverAtCheckpoint() {
        health = MAX_HEALTH;
        graceRemaining = 1.0f;
    }
}
