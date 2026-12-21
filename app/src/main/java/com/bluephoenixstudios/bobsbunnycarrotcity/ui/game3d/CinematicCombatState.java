package com.bluephoenixstudios.bobsbunnycarrotcity.ui.game3d;

/** Presentation only: observes authoritative HP and movement; never changes gameplay. */
public final class CinematicCombatState {
    private CinematicCombatState() {}

    public static final class ImpactTracker {
        private int hp;
        private boolean seeded;
        private float start = Float.NEGATIVE_INFINITY, duration, x, y, z, strength;
        public void reset(int health) {
            hp=health;seeded=true;start=Float.NEGATIVE_INFINITY;
        }
        public void observe(int health,float time,float x,float y,float z) {
            if(!Float.isFinite(time) || !Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) return;
            if(!seeded || health>hp) { reset(health);return; }
            if(health<hp) {
                int damage=hp-health;
                this.x=x;this.y=y;this.z=z;
                strength=damage>=24?1.25f:0.8f;
                duration=damage>=24?0.40f:0.27f;
                start=time;
            }
            hp=health;
        }
        public Pulse sample(float time) {
            if(!Float.isFinite(time) || !Float.isFinite(start)) return null;
            float age=time-start;
            if(age<0 || age>=duration) return null;
            float p=age/duration;
            // Fast expansion, then collapse rather than holding bright geometry on screen.
            float envelope=p<0.22f?0.4f+0.6f*p/0.22f:1f-(p-0.22f)/0.78f;
            return new Pulse(x,y,z,Math.max(0.01f,strength*envelope),p);
        }
    }
    public static final class Pulse {
        public final float x,y,z,scale,progress;
        private Pulse(float x,float y,float z,float scale,float progress) {
            this.x=x;this.y=y;this.z=z;this.scale=scale;this.progress=progress;
        }
    }

    /** Velocity look-ahead bounded in world meters. Exponential response uses real render time. */
    public static final class CameraLead {
        private float x,z;
        public float getX(){return x;}
        public float getZ(){return z;}
        public void reset(){x=0;z=0;}
        public void update(float vx,float vz,float dt) {
            if(!Float.isFinite(vx)||!Float.isFinite(vz)||!Float.isFinite(dt)||dt<=0) return;
            float tx=vx*.10f,tz=vz*.10f;
            float mag=(float)Math.hypot(tx,tz);
            if(mag>.60f){tx*=.60f/mag;tz*=.60f/mag;}
            float alpha=(float)(1-Math.exp(-8.0*Math.min(dt,.25f)));
            x+=(tx-x)*alpha;z+=(tz-z)*alpha;
        }
    }
}
