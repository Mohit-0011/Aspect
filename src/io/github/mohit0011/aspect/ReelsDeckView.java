package io.github.mohit0011.aspect;

import android.content.Context;
import android.graphics.Bitmap;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.util.function.Supplier;

public final class ReelsDeckView extends FrameLayout {
    public interface Callbacks {
        boolean canSwipe(int delta);
        void onSwipeCommitted(int delta);
        void onCenterTap();
    }

    private final Callbacks cb;
    private final Supplier<Spring.Params> motionSupplier;
    private final FrameLayout stage;
    private final ImageView prevPoster;
    private final ImageView nextPoster;
    private final ImageView activePoster;
    private final GestureDetector gestures;
    private final SpringDriver spring = new SpringDriver();
    private final int touchSlop;

    private VelocityTracker vt;
    private float downX = 0f;
    private float downY = 0f;
    private float dragY = 0f;
    private boolean draggingV = false;

    public ReelsDeckView(Context ctx, VideoGlView glView, Supplier<Spring.Params> motionSupplier, Callbacks cb) {
        super(ctx);
        this.cb = cb;
        this.motionSupplier = motionSupplier;
        this.touchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop();
        setBackgroundColor(IgIcons.BG_VOID);
        setClipChildren(true);

        prevPoster = makeCoverPoster(ctx);
        nextPoster = makeCoverPoster(ctx);
        addView(prevPoster, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        addView(nextPoster, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        stage = new FrameLayout(ctx);
        stage.setBackgroundColor(IgIcons.BG_VOID);
        stage.addView(glView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        activePoster = makeCoverPoster(ctx);
        stage.addView(activePoster, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        addView(stage, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        gestures = new GestureDetector(ctx, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onSingleTapUp(MotionEvent e) {
                cb.onCenterTap();
                return true;
            }
        });
    }

    public FrameLayout getStage() { return stage; }

    private static ImageView makeCoverPoster(Context ctx) {
        ImageView iv = new ImageView(ctx);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackgroundColor(IgIcons.BG_VOID);
        return iv;
    }

    public void setActivePoster(Bitmap bmp) {
        activePoster.animate().cancel();
        activePoster.setImageBitmap(bmp);
        activePoster.setAlpha(1f);
        activePoster.setVisibility(bmp != null ? VISIBLE : GONE);
    }

    public void hideActivePoster() {
        activePoster.animate().cancel();
        activePoster.animate().alpha(0f).setDuration(130)
                .withEndAction(() -> activePoster.setVisibility(GONE)).start();
    }

    public void setNeighborPosters(Bitmap prev, Bitmap next) {
        prevPoster.setImageBitmap(prev);
        nextPoster.setImageBitmap(next);
        int h = getHeight();
        prevPoster.setTranslationY(-h);
        nextPoster.setTranslationY(h);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (!draggingV && !spring.isRunning()) {
            prevPoster.setTranslationY(-h);
            nextPoster.setTranslationY(h);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        gestures.onTouchEvent(ev);
        if (vt == null) vt = VelocityTracker.obtain();
        vt.addMovement(ev);

        int h = Math.max(1, getHeight());
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                if (spring.isRunning()) {
                    dragY = spring.getPos();
                    spring.cancel();
                    draggingV = true;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                } else {
                    dragY = 0f;
                    draggingV = false;
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = ev.getX() - downX;
                float dy = ev.getY() - downY;
                if (!draggingV) {
                    if (Math.abs(dy) > touchSlop && Math.abs(dy) > Math.abs(dx) * 1.25f) {
                        draggingV = true;
                        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    } else if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                        // Yield horizontal drag cleanly to GlassPager
                        if (vt != null) { vt.recycle(); vt = null; }
                        return false;
                    }
                }
                if (draggingV) {
                    int dir = dy < 0 ? 1 : -1;
                    dragY = cb.canSwipe(dir) ? dy : dy * 0.22f;
                    applyOffsets(dragY, h);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (draggingV) {
                    vt.computeCurrentVelocity(1000);
                    float vy = vt.getYVelocity();
                    int delta = 0;
                    if ((dragY < -h * 0.20f || vy < -950f) && cb.canSwipe(1)) delta = 1;
                    else if ((dragY > h * 0.20f || vy > 950f) && cb.canSwipe(-1)) delta = -1;
                    settle(delta, vy, h);
                }
                if (vt != null) { vt.recycle(); vt = null; }
                draggingV = false;
                return true;
        }
        return super.onTouchEvent(ev);
    }

    private void applyOffsets(float offset, int h) {
        stage.setTranslationY(offset);
        prevPoster.setTranslationY(offset - h);
        nextPoster.setTranslationY(offset + h);
    }

    private void settle(int delta, float vy, int h) {
        float end = delta == 1 ? -h : (delta == -1 ? h : 0f);
        spring.start(dragY, vy, end, motionSupplier.get(), 0.75f, 18f, new SpringDriver.Listener() {
            @Override public void onUpdate(float val) { applyOffsets(val, h); }
            @Override public void onSettled(float val) {
                stage.setTranslationY(0f);
                prevPoster.setTranslationY(-h);
                nextPoster.setTranslationY(h);
                if (delta != 0) cb.onSwipeCommitted(delta);
            }
        });
    }
}
