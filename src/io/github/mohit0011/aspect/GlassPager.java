package io.github.mohit0011.aspect;

import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

import java.util.function.Supplier;

public final class GlassPager extends FrameLayout {
    public interface Listener {
        void onDragStart(int fromSlot);
        void onDragProgress(float slotPos);
        void onPageSettled(int slot, int prevSlot);
    }

    private View[] slots = new View[0];
    private final SpringDriver spring = new SpringDriver();
    private final Supplier<Spring.Params> motionSupplier;
    private final int touchSlop;
    private Listener listener;

    private VelocityTracker vt;
    private float downX = 0f, downY = 0f;
    private float startOffset = 0f;
    private float offset = 0f;
    private int currentSlot = 1;
    private int downSlot = 1;
    private boolean dragging = false;
    private boolean dragAllowed = true;

    public GlassPager(Context ctx, Supplier<Spring.Params> motionSupplier) {
        super(ctx);
        this.motionSupplier = motionSupplier;
        this.touchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop();
        setClipChildren(true);
        setBackgroundColor(IgIcons.BG_VOID);
    }

    public void setListener(Listener l) { this.listener = l; }

    public void setSlotViews(View... views) {
        removeAllViews();
        slots = views == null ? new View[0] : views;
        for (View v : slots) {
            if (v != null) addView(v, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        }
        currentSlot = clampSlot(currentSlot);
        applyOffset();
    }

    private int maxSlot() { return Math.max(0, slots.length - 1); }
    private int clampSlot(int s) { return Math.max(0, Math.min(maxSlot(), s)); }

    public void setDragEnabled(boolean enabled) {
        this.dragAllowed = enabled;
        if (!enabled && dragging) {
            dragging = false;
            snapToSlot(currentSlot, true);
        }
    }

    public int getCurrentSlot() { return currentSlot; }

    public void snapToSlot(int targetSlot, boolean animated) {
        int clamped = clampSlot(targetSlot);
        int w = Math.max(1, getWidth());
        float targetOffset = clamped * (float) w;
        int prev = currentSlot;
        currentSlot = clamped;
        if (!animated || getWidth() <= 0) {
            spring.cancel();
            offset = targetOffset;
            applyOffset();
            if (listener != null) {
                listener.onDragProgress(clamped);
                listener.onPageSettled(clamped, prev);
            }
            return;
        }
        spring.start(offset, 0f, targetOffset, motionSupplier.get(), 0.75f, 18f, new SpringDriver.Listener() {
            @Override public void onUpdate(float val) {
                offset = val;
                applyOffset();
                if (listener != null) listener.onDragProgress(offset / Math.max(1, getWidth()));
            }
            @Override public void onSettled(float val) {
                offset = targetOffset;
                applyOffset();
                if (listener != null) listener.onPageSettled(clamped, prev);
            }
        });
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (!dragging && !spring.isRunning()) offset = currentSlot * (float) w;
        applyOffset();
    }

    private void applyOffset() {
        int w = Math.max(1, getWidth());
        for (int i = 0; i < slots.length; i++) {
            View v = slots[i];
            if (v == null) continue;
            float tx = i * (float) w - offset;
            v.setTranslationX(tx);
            boolean onScreen = tx > -w - 2 && tx < w + 2;
            v.setVisibility(onScreen ? VISIBLE : INVISIBLE);
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (!dragAllowed || slots.length <= 1) return false;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                dragging = false;
                if (spring.isRunning()) {
                    spring.cancel();
                    startOffset = offset;
                    downSlot = clampSlot(Math.round(offset / Math.max(1, getWidth())));
                    dragging = true;
                    ensureVt().addMovement(ev);
                    if (listener != null) listener.onDragStart(downSlot);
                    return true;
                }
                return false;
            case MotionEvent.ACTION_MOVE:
                float dx = ev.getX() - downX;
                float dy = ev.getY() - downY;
                if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.35f) {
                    dragging = true;
                    startOffset = offset;
                    downSlot = currentSlot;
                    downX = ev.getX();
                    ensureVt().addMovement(ev);
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    if (listener != null) listener.onDragStart(downSlot);
                    return true;
                }
                return false;
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_UP:
                dragging = false;
                releaseVt();
                return false;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (!dragAllowed || slots.length <= 1) return false;
        int w = Math.max(1, getWidth());
        ensureVt().addMovement(ev);
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                startOffset = offset;
                downSlot = currentSlot;
                spring.cancel();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging) {
                    dragging = true;
                    if (listener != null) listener.onDragStart(downSlot);
                }
                float dx = ev.getX() - downX;
                float raw = startOffset - dx;
                float maxOff = maxSlot() * (float) w;
                if (raw < 0f) offset = raw * 0.22f;
                else if (raw > maxOff) offset = maxOff + (raw - maxOff) * 0.22f;
                else offset = raw;
                applyOffset();
                if (listener != null) listener.onDragProgress(offset / w);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (vt != null) vt.computeCurrentVelocity(1000);
                float vx = vt != null ? vt.getXVelocity() : 0f;
                float dragVelOffset = -vx;
                float projected = offset + dragVelOffset * 0.14f;
                int target = Math.round(projected / w);
                target = Math.max(downSlot - 1, Math.min(downSlot + 1, target));
                target = clampSlot(target);
                int prev = currentSlot;
                currentSlot = target;
                float targetOffset = target * (float) w;
                dragging = false;
                releaseVt();
                final int settledSlot = target;
                spring.start(offset, dragVelOffset, targetOffset, motionSupplier.get(),
                        0.75f, 18f, new SpringDriver.Listener() {
                            @Override public void onUpdate(float val) {
                                offset = val;
                                applyOffset();
                                if (listener != null) listener.onDragProgress(offset / Math.max(1, getWidth()));
                            }
                            @Override public void onSettled(float val) {
                                offset = targetOffset;
                                applyOffset();
                                if (listener != null) listener.onPageSettled(settledSlot, prev);
                            }
                        });
                return true;
        }
        return super.onTouchEvent(ev);
    }

    private VelocityTracker ensureVt() {
        if (vt == null) vt = VelocityTracker.obtain();
        return vt;
    }

    private void releaseVt() {
        if (vt != null) { vt.recycle(); vt = null; }
    }
}
