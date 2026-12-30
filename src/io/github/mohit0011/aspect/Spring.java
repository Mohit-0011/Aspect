package io.github.mohit0011.aspect;

public final class Spring {
    public static final class State {
        public float pos;
        public float vel;

        public State(float pos, float vel) {
            this.pos = pos;
            this.vel = vel;
        }
    }

    public static final class Params {
        public final float stiffness;
        public final float dampingRatio;
        public final boolean reduced;

        public Params(float stiffness, float dampingRatio, boolean reduced) {
            this.stiffness = stiffness;
            this.dampingRatio = dampingRatio;
            this.reduced = reduced;
        }
    }

    private Spring() {}

    public static Params forMotion(int motionMode) {
        switch (motionMode) {
            case FeedStore.MOTION_BOUNCY:
                return new Params(320f, 0.68f, false);
            case FeedStore.MOTION_SNAPPY:
                return new Params(520f, 0.92f, false);
            case FeedStore.MOTION_REDUCED:
                return new Params(0f, 1f, true);
            case FeedStore.MOTION_FLUID:
            default:
                return new Params(380f, 0.78f, false);
        }
    }

    /** Advances damped spring with 2 substeps; returns true once settled. */
    public static boolean step(State s, float target, Params p, float dtSec, float posEps, float velEps) {
        if (p == null || p.reduced || p.stiffness <= 0f) {
            s.pos = target;
            s.vel = 0f;
            return true;
        }
        float dt = Math.max(0f, Math.min(dtSec, 1f / 30f));
        if (dt == 0f) return false;
        float k = p.stiffness;
        float c = (float) (2.0 * p.dampingRatio * Math.sqrt(k));
        float h = dt * 0.5f;
        for (int i = 0; i < 2; i++) {
            float acc = -k * (s.pos - target) - c * s.vel;
            s.vel += acc * h;
            s.pos += s.vel * h;
        }
        if (Math.abs(s.pos - target) <= posEps && Math.abs(s.vel) <= velEps) {
            s.pos = target;
            s.vel = 0f;
            return true;
        }
        return false;
    }
}
