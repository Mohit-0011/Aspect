package io.github.mohit0011.aspect;

import android.animation.ValueAnimator;
import android.view.Choreographer;

public final class SpringDriver implements Choreographer.FrameCallback {
    public interface Listener {
        void onUpdate(float value);
        void onSettled(float finalValue);
    }

    private final Spring.State state = new Spring.State(0f, 0f);
    private Spring.Params params = Spring.forMotion(FeedStore.MOTION_FLUID);
    private float target = 0f;
    private float posEps = 0.5f;
    private float velEps = 12f;
    private long lastNs = 0L;
    private boolean running = false;
    private Listener listener;

    public void start(float from, float velocity, float to, Spring.Params p,
                      float posEps, float velEps, Listener l) {
        cancel();
        state.pos = from;
        state.vel = velocity;
        this.target = to;
        this.params = p;
        this.posEps = posEps;
        this.velEps = velEps;
        this.listener = l;
        boolean reduced = p == null || p.reduced || !ValueAnimator.areAnimatorsEnabled();
        if (reduced || (Math.abs(from - to) <= posEps && Math.abs(velocity) <= velEps)) {
            state.pos = to;
            state.vel = 0f;
            if (l != null) {
                l.onUpdate(to);
                l.onSettled(to);
            }
            return;
        }
        running = true;
        lastNs = 0L;
        Choreographer.getInstance().postFrameCallback(this);
    }

    public void cancel() {
        if (running) {
            running = false;
            Choreographer.getInstance().removeFrameCallback(this);
        }
    }

    public boolean isRunning() { return running; }
    public float getPos() { return state.pos; }
    public float getVel() { return state.vel; }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!running) return;
        float dt = lastNs == 0L ? (1f / 60f) : (frameTimeNanos - lastNs) * 1e-9f;
        lastNs = frameTimeNanos;
        boolean done = Spring.step(state, target, params, dt, posEps, velEps);
        Listener l = listener;
        if (l != null) l.onUpdate(state.pos);
        if (done) {
            running = false;
            if (l != null) l.onSettled(state.pos);
        } else if (running) {
            Choreographer.getInstance().postFrameCallback(this);
        }
    }
}
