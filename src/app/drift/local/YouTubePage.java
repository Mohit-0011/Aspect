package app.drift.local;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;

public final class YouTubePage extends LinearLayout {
    public interface Callbacks {
        void onSelectClip(Clip clip);
        void onTogglePlay();
        void onPrev();
        void onNext();
        void onSeek(long targetMs);
        void onSeekBy(long deltaMs);
        void onSpeedHold(float speed);
        void onSpeedTap();
        void onToggleFit();
        void onSubtitleTap();
        void onAudioTrackTap();
        void onZoomScale(float scale);
        void onToggleFullscreen();
        void onSelectAll();
        void onSelectFolder(String folder);
        void onSelectPlaylist(String id);
        void onCreatePlaylist();
        void onAssignPlaylist(Clip clip);
        void onFilterTap();
        void onToggleSmooth60();
        void onToggleMute();
        void onToggleLoop();
        void onToggleShuffle();
        void onShare();
        void onAddSource();
        void onOpenSettings();
    }

    private static final class LockedHScroll extends HorizontalScrollView {
        LockedHScroll(Context ctx) {
            super(ctx);
            setHorizontalScrollBarEnabled(false);
        }
        @Override public boolean onInterceptTouchEvent(MotionEvent ev) {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN && getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            return super.onInterceptTouchEvent(ev);
        }
        @Override public boolean onTouchEvent(MotionEvent ev) {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN && getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            return super.onTouchEvent(ev);
        }
    }

    private final Callbacks cb;
    private final ExecutorService io;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final float density;
    private final int touchSlop;
    private final AudioManager audioManager;

    private final LinearLayout header;
    private final FrameLayout logoBadge;
    private final ImageView logoIcon;
    private final TextView brandText;
    private final ImageView addBtn;
    private final ImageView settingsBtn;
    private final FrameLayout videoHost;
    private final ImageView posterOverlay;
    private final FrameLayout playerOverlay;
    private final TextView gestureHud;
    private final TextView subtitleView;
    private final ImageView prevBtn;
    private final ImageView playBtn;
    private final ImageView nextBtn;
    private final ImageView fsBtn;
    private final TextView timeText;
    private final FrameLayout scrubWrap;
    private final View scrubFill;
    private final ScrollView feedScroll;
    private final LinearLayout metaAndFeed;

    private final GestureDetector playerGestures;
    private final ScaleGestureDetector scaleGestures;
    private float currentZoom = 1.0f;
    private boolean scaling = false;
    private boolean controlsVisible = false;
    private boolean fullscreen = false;
    private boolean scrubbing = false;
    private boolean speedHolding = false;
    private boolean verticalDragging = false;
    private float gDownX = 0f, gDownY = 0f, gStartBright = 0.5f;
    private int gStartVol = 0;
    private long durationMs = 0L;
    private int topInset = 0;
    private int bottomInset = 0;
    private View topStatusScrim;
    private int glassLevel = FeedStore.GLASS_BALANCED;
    private int theme = FeedStore.THEME_CRIMSON;
    private int motionMode = FeedStore.MOTION_FLUID;

    private final Runnable hideHudTask = new Runnable() {
        @Override public void run() {
            gestureHud.animate().alpha(0f).setDuration(180)
                    .withEndAction(() -> gestureHud.setVisibility(GONE)).start();
        }
    };

    public YouTubePage(Context ctx, ExecutorService io, Callbacks cb) {
        super(ctx);
        this.io = io;
        this.cb = cb;
        this.density = ctx.getResources().getDisplayMetrics().density;
        this.touchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop();
        this.audioManager = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        setOrientation(VERTICAL);
        setBackground(LiquidGlass.ambientWallpaper(theme, glassLevel));

        header = new LinearLayout(ctx);
        header.setOrientation(HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(8), dp(8), dp(8));

        logoBadge = new FrameLayout(ctx);
        logoIcon = new ImageView(ctx);
        logoIcon.setPadding(dp(6), dp(4), dp(5), dp(4));
        IgIcons.hideDecorative(logoIcon);
        logoBadge.addView(logoIcon, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        header.addView(logoBadge, new LayoutParams(dp(30), dp(22)));

        brandText = new TextView(ctx);
        brandText.setText("Shorts Wide");
        brandText.setTextColor(IgIcons.TEXT_PRIMARY);
        brandText.setTextSize(18f);
        brandText.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LayoutParams blp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        blp.leftMargin = dp(8);
        header.addView(brandText, blp);

        addBtn = headerIcon(ctx, IgIcons.Kind.PLUS, "Add videos", cb::onAddSource);
        settingsBtn = headerIcon(ctx, IgIcons.Kind.SETTINGS, "Library and Settings", cb::onOpenSettings);
        header.addView(addBtn);
        header.addView(settingsBtn);
        header.setVisibility(GONE); // Redundant "Shorts Wide" bar removed per v8.0 design
        addView(header);

        // Top 16:9 player slot with full YouTube gestures
        videoHost = new FrameLayout(ctx);
        videoHost.setBackgroundColor(IgIcons.BG_VOID);
        int screenW = Math.min(ctx.getResources().getDisplayMetrics().widthPixels,
                ctx.getResources().getDisplayMetrics().heightPixels);
        int playerH = Math.round(screenW * 9f / 16f);

        playerGestures = new GestureDetector(ctx, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                togglePlayerControls();
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e) {
                float w = Math.max(1, videoHost.getWidth());
                float frac = e.getX() / w;
                if (frac < 0.34f) {
                    cb.onSeekBy(-10_000L);
                    showHud("« -10s", Gravity.CENTER_VERTICAL | Gravity.START, dp(28));
                } else if (frac > 0.66f) {
                    cb.onSeekBy(10_000L);
                    showHud("+10s »", Gravity.CENTER_VERTICAL | Gravity.END, dp(28));
                } else {
                    cb.onTogglePlay();
                    showHud("Play / Pause", Gravity.CENTER, 0);
                }
                return true;
            }
            @Override public void onLongPress(MotionEvent e) {
                if (scaling) return;
                speedHolding = true;
                cb.onSpeedHold(2.0f);
                showHud("2x Speed »", Gravity.TOP | Gravity.CENTER_HORIZONTAL, dp(16));
            }
        });
        scaleGestures = new ScaleGestureDetector(ctx, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScaleBegin(ScaleGestureDetector d) {
                scaling = true;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            @Override public boolean onScale(ScaleGestureDetector d) {
                currentZoom = Math.max(1.0f, Math.min(3.0f, currentZoom * d.getScaleFactor()));
                cb.onZoomScale(currentZoom);
                showHud(Math.round(currentZoom * 100) + "%", Gravity.CENTER, 0);
                return true;
            }
            @Override public void onScaleEnd(ScaleGestureDetector d) {
                scaling = false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
            }
        });
        videoHost.setOnTouchListener((v, ev) -> handlePlayerTouch(ev));

        posterOverlay = new ImageView(ctx);
        posterOverlay.setScaleType(ImageView.ScaleType.FIT_CENTER);
        posterOverlay.setBackgroundColor(IgIcons.BG_VOID);

        playerOverlay = new FrameLayout(ctx);
        playerOverlay.setBackgroundColor(0x66000000);
        playerOverlay.setVisibility(GONE);

        LinearLayout transport = new LinearLayout(ctx);
        transport.setOrientation(HORIZONTAL);
        transport.setGravity(Gravity.CENTER);
        prevBtn = miniCircle(ctx, IgIcons.Kind.PREV, "Previous video", 12, cb::onPrev);
        transport.addView(prevBtn, new LayoutParams(dp(48), dp(48)));
        playBtn = miniCircle(ctx, IgIcons.Kind.PAUSE, "Play or pause", 15, cb::onTogglePlay);
        LayoutParams plp = new LayoutParams(dp(58), dp(58));
        plp.leftMargin = dp(20);
        plp.rightMargin = dp(20);
        transport.addView(playBtn, plp);
        nextBtn = miniCircle(ctx, IgIcons.Kind.NEXT, "Next video", 12, cb::onNext);
        transport.addView(nextBtn, new LayoutParams(dp(48), dp(48)));
        playerOverlay.addView(transport, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        LinearLayout pBottom = new LinearLayout(ctx);
        pBottom.setOrientation(HORIZONTAL);
        pBottom.setGravity(Gravity.CENTER_VERTICAL);
        pBottom.setPadding(dp(12), dp(4), dp(6), dp(8));
        timeText = new TextView(ctx);
        timeText.setText("0:00 / 0:00");
        timeText.setTextColor(IgIcons.TEXT_PRIMARY);
        timeText.setTextSize(12f);
        pBottom.addView(timeText, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        fsBtn = new ImageView(ctx);
        fsBtn.setImageDrawable(IgIcons.of(IgIcons.Kind.FULLSCREEN, IgIcons.TEXT_PRIMARY, 2f, density));
        fsBtn.setContentDescription("Toggle fullscreen");
        fsBtn.setBackground(LiquidGlass.circleGlass(0x5514141C, 90, 999, density));
        fsBtn.setPadding(dp(13), dp(13), dp(13), dp(13));
        fsBtn.setOnClickListener(v -> cb.onToggleFullscreen());
        LiquidGlass.attachSpringPress(fsBtn, () -> Spring.forMotion(motionMode));
        pBottom.addView(fsBtn, new LayoutParams(dp(48), dp(48)));
        playerOverlay.addView(pBottom, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        gestureHud = new TextView(ctx);
        gestureHud.setTextColor(IgIcons.TEXT_PRIMARY);
        gestureHud.setTextSize(13f);
        gestureHud.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        gestureHud.setPadding(dp(14), dp(8), dp(14), dp(8));
        gestureHud.setVisibility(GONE);

        subtitleView = new TextView(ctx);
        subtitleView.setTextColor(0xFFFFFFFF);
        subtitleView.setTextSize(13.5f);
        subtitleView.setGravity(Gravity.CENTER);
        subtitleView.setShadowLayer(dp(4), 0, dp(1), 0xEE000000);
        subtitleView.setPadding(dp(12), dp(4), dp(12), dp(4));
        subtitleView.setBackgroundColor(0x66000000);
        subtitleView.setVisibility(GONE);

        scrubWrap = new FrameLayout(ctx);
        View trk = new View(ctx);
        trk.setBackgroundColor(0x55FFFFFF);
        scrubWrap.addView(trk, new LayoutParams(LayoutParams.MATCH_PARENT, dp(3), Gravity.BOTTOM));
        scrubFill = new View(ctx);
        scrubWrap.addView(scrubFill, new FrameLayout.LayoutParams(0, dp(3), Gravity.BOTTOM | Gravity.START));
        scrubWrap.setContentDescription("Seek video position");
        scrubWrap.setOnTouchListener((v, ev) -> handleScrub(ev));

        topStatusScrim = new View(ctx);
        topStatusScrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xAA000000, 0x00000000}));
        topStatusScrim.setClickable(false);
        videoHost.addView(posterOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        videoHost.addView(topStatusScrim, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(64), Gravity.TOP));
        videoHost.addView(playerOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        videoHost.addView(gestureHud, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        FrameLayout.LayoutParams subLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        subLp.bottomMargin = dp(20);
        subLp.leftMargin = dp(16);
        subLp.rightMargin = dp(16);
        videoHost.addView(subtitleView, subLp);
        videoHost.addView(scrubWrap, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(24), Gravity.BOTTOM));

        addView(videoHost, new LayoutParams(LayoutParams.MATCH_PARENT, playerH));

        feedScroll = new ScrollView(ctx);
        metaAndFeed = new LinearLayout(ctx);
        metaAndFeed.setOrientation(VERTICAL);
        feedScroll.addView(metaAndFeed);
        addView(feedScroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        applyChromeStyle();
    }

    private boolean handlePlayerTouch(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            gDownX = ev.getX();
            gDownY = ev.getY();
            verticalDragging = false;
            if (getContext() instanceof Activity) {
                WindowManager.LayoutParams lp = ((Activity) getContext()).getWindow().getAttributes();
                gStartBright = lp.screenBrightness < 0f ? 0.55f : lp.screenBrightness;
            }
            if (audioManager != null) gStartVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        }
        scaleGestures.onTouchEvent(ev);
        if (!scaling) playerGestures.onTouchEvent(ev);
        if (ev.getActionMasked() == MotionEvent.ACTION_MOVE && !speedHolding && !scaling && ev.getPointerCount() == 1) {
            float dy = ev.getY() - gDownY;
            float dx = ev.getX() - gDownX;
            if (Math.abs(dy) > touchSlop * 2 && Math.abs(dy) > Math.abs(dx) * 1.4f) {
                verticalDragging = true;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                if (fullscreen) {
                    float frac = -dy / Math.max(1f, videoHost.getHeight() * 0.7f);
                    if (gDownX < videoHost.getWidth() * 0.5f && getContext() instanceof Activity) {
                        float nb = Math.max(0.05f, Math.min(1f, gStartBright + frac));
                        WindowManager.LayoutParams lp = ((Activity) getContext()).getWindow().getAttributes();
                        lp.screenBrightness = nb;
                        ((Activity) getContext()).getWindow().setAttributes(lp);
                        showHud("Brightness " + Math.round(nb * 100) + "%", Gravity.CENTER, 0);
                    } else if (audioManager != null) {
                        int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                        int nv = Math.max(0, Math.min(max, Math.round(gStartVol + frac * max)));
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nv, 0);
                        showHud("Volume " + Math.round(nv * 100f / Math.max(1, max)) + "%", Gravity.CENTER, 0);
                    }
                }
            }
        }
        if (ev.getActionMasked() == MotionEvent.ACTION_UP || ev.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            if (speedHolding) {
                speedHolding = false;
                cb.onSpeedHold(1.0f);
                main.removeCallbacks(hideHudTask);
                main.post(hideHudTask);
            } else if (verticalDragging && !fullscreen) {
                float dy = ev.getY() - gDownY;
                if (dy < -dp(54)) cb.onToggleFullscreen();
            } else if (verticalDragging && fullscreen) {
                float dy = ev.getY() - gDownY;
                if (dy > dp(90) && Math.abs(ev.getX() - gDownX) < dp(60)) cb.onToggleFullscreen();
            }
            verticalDragging = false;
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
        }
        return true;
    }

    private void showHud(String text, int gravity, int margin) {
        gestureHud.setText(text);
        gestureHud.setBackground(LiquidGlass.glassPill(glassLevel, 999, density));
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) gestureHud.getLayoutParams();
        lp.gravity = gravity;
        lp.leftMargin = (gravity & Gravity.START) != 0 ? margin : 0;
        lp.rightMargin = (gravity & Gravity.END) != 0 ? margin : 0;
        lp.topMargin = (gravity & Gravity.TOP) != 0 ? margin : 0;
        gestureHud.setLayoutParams(lp);
        gestureHud.animate().cancel();
        gestureHud.setAlpha(1f);
        gestureHud.setVisibility(VISIBLE);
        gestureHud.bringToFront();
        main.removeCallbacks(hideHudTask);
        if (!speedHolding) main.postDelayed(hideHudTask, 1200);
    }

    private void applyChromeStyle() {
        int tp = IgIcons.textPrimary(theme);
        boolean light = FeedStore.isLightTheme(theme);
        setBackground(LiquidGlass.ambientWallpaper(theme, glassLevel));
        setPadding(0, (!fullscreen && light) ? topInset : 0, 0, 0);
        if (topStatusScrim != null) topStatusScrim.setVisibility((fullscreen || light) ? GONE : VISIBLE);
        logoBadge.setBackground(LiquidGlass.accentPill(theme, 7, density));
        logoIcon.setImageDrawable(IgIcons.of(IgIcons.Kind.PLAY, IgIcons.accentOnFill(theme)));
        brandText.setTextColor(tp);
        brandText.setTypeface(IgIcons.titleTypeface(theme));
        addBtn.setImageDrawable(IgIcons.of(IgIcons.Kind.PLUS, tp, 1.9f, density));
        settingsBtn.setImageDrawable(IgIcons.of(IgIcons.Kind.SETTINGS, tp, 1.9f, density));
        addBtn.setBackground(LiquidGlass.rowRipple(999, density, theme));
        settingsBtn.setBackground(LiquidGlass.rowRipple(999, density, theme));
        scrubFill.setBackgroundColor(IgIcons.accentFill(theme));
        prevBtn.setBackground(LiquidGlass.circleGlass(0x8814141C, 90, 999, density));
        nextBtn.setBackground(LiquidGlass.circleGlass(0x8814141C, 90, 999, density));
        playBtn.setBackground(LiquidGlass.circleAccent(theme, density));
        header.setBackgroundColor(IgIcons.headerColor(theme, glassLevel));
    }

    private ImageView headerIcon(Context ctx, IgIcons.Kind kind, String desc, Runnable onClick) {
        ImageView iv = new ImageView(ctx);
        iv.setImageDrawable(IgIcons.of(kind, IgIcons.TEXT_PRIMARY, 1.9f, density));
        iv.setContentDescription(desc);
        iv.setBackground(LiquidGlass.circleGlass(0x00000000, 0, 999, density));
        iv.setPadding(dp(12), dp(12), dp(12), dp(12));
        iv.setOnClickListener(v -> onClick.run());
        LiquidGlass.attachSpringPress(iv, () -> Spring.forMotion(motionMode));
        iv.setLayoutParams(new LayoutParams(dp(48), dp(48)));
        return iv;
    }

    private ImageView miniCircle(Context ctx, IgIcons.Kind kind, String desc, int padDp, Runnable onClick) {
        ImageView iv = new ImageView(ctx);
        iv.setImageDrawable(IgIcons.of(kind, IgIcons.TEXT_PRIMARY));
        iv.setContentDescription(desc);
        int p = dp(padDp);
        iv.setPadding(p, p, p, p);
        iv.setOnClickListener(v -> onClick.run());
        LiquidGlass.attachSpringPress(iv, () -> Spring.forMotion(motionMode));
        return iv;
    }

    public void setPoster(Bitmap bmp) {
        posterOverlay.animate().cancel();
        posterOverlay.setImageBitmap(bmp);
        posterOverlay.setAlpha(1f);
        posterOverlay.setVisibility(bmp != null ? VISIBLE : GONE);
    }

    public void hidePoster() {
        posterOverlay.animate().cancel();
        posterOverlay.animate().alpha(0f).setDuration(130)
                .withEndAction(() -> posterOverlay.setVisibility(GONE)).start();
    }

    public void attachGlView(VideoGlView glView) {
        if (videoHost.indexOfChild(glView) >= 0) return;
        videoHost.removeView(glView);
        videoHost.addView(glView, 0, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER));
    }

    public void setInsets(int top, int bottom) {
        topInset = top;
        bottomInset = bottom;
        setPadding(0, (!fullscreen && FeedStore.isLightTheme(theme)) ? top : 0, 0, 0);
        header.setPadding(dp(16), top + dp(6), dp(8), dp(6));
        metaAndFeed.setPadding(0, 0, 0, bottom + dp(96));
    }

    public void setFullscreen(boolean fs) {
        fullscreen = fs;
        header.setVisibility(GONE);
        feedScroll.setVisibility(fs ? GONE : VISIBLE);
        setPadding(0, (!fs && FeedStore.isLightTheme(theme)) ? topInset : 0, 0, 0);
        if (topStatusScrim != null) topStatusScrim.setVisibility((fs || FeedStore.isLightTheme(theme)) ? GONE : VISIBLE);
        fsBtn.setImageDrawable(IgIcons.of(fs ? IgIcons.Kind.FULLSCREEN_EXIT : IgIcons.Kind.FULLSCREEN,
                IgIcons.TEXT_PRIMARY, 2f, density));
        LayoutParams lp = (LayoutParams) videoHost.getLayoutParams();
        if (fs) {
            lp.height = LayoutParams.MATCH_PARENT;
        } else {
            int w = Math.min(getResources().getDisplayMetrics().widthPixels,
                    getResources().getDisplayMetrics().heightPixels);
            lp.height = Math.round(w * 9f / 16f);
        }
        videoHost.setLayoutParams(lp);
    }

    public void setPipMode(boolean inPip) {
        if (inPip) {
            controlsVisible = false;
            playerOverlay.setVisibility(GONE);
            posterOverlay.setVisibility(GONE);
            scrubWrap.setVisibility(GONE);
            gestureHud.setVisibility(GONE);
        } else {
            scrubWrap.setVisibility(VISIBLE);
        }
        setFullscreen(inPip || fullscreen);
    }

    public void setPlayingVisual(boolean isPlaying) {
        playBtn.setImageDrawable(IgIcons.of(isPlaying ? IgIcons.Kind.PAUSE : IgIcons.Kind.PLAY,
                IgIcons.accentOnFill(theme)));
    }

    public void setSubtitleText(String text) {
        if (text == null || text.isEmpty()) {
            subtitleView.setVisibility(GONE);
        } else {
            subtitleView.setText(text);
            subtitleView.setVisibility(VISIBLE);
        }
    }

    public void resetZoom() { currentZoom = 1.0f; }

    public void updatePosition(long posMs, long durMs) {
        if (durMs > 0L) durationMs = durMs;
        if (!scrubbing) {
            float frac = durationMs > 0L ? Math.max(0f, Math.min(1f, (float) posMs / durationMs)) : 0f;
            int w = scrubWrap.getWidth();
            if (w > 0) {
                FrameLayout.LayoutParams fp = (FrameLayout.LayoutParams) scrubFill.getLayoutParams();
                fp.width = Math.round(frac * w);
                scrubFill.setLayoutParams(fp);
            }
            timeText.setText(Clip.formatDuration(posMs) + " / " + Clip.formatDuration(durationMs));
        }
    }

    private void togglePlayerControls() {
        controlsVisible = !controlsVisible;
        playerOverlay.setVisibility(controlsVisible ? VISIBLE : GONE);
    }

    private boolean handleScrub(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN && getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        int w = Math.max(1, scrubWrap.getWidth());
        float frac = Math.max(0f, Math.min(1f, ev.getX() / w));
        long target = Math.round(frac * durationMs);
        FrameLayout.LayoutParams fp = (FrameLayout.LayoutParams) scrubFill.getLayoutParams();
        fp.width = Math.round(frac * w);
        scrubFill.setLayoutParams(fp);
        timeText.setText(Clip.formatDuration(target) + " / " + Clip.formatDuration(durationMs));
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN || ev.getActionMasked() == MotionEvent.ACTION_MOVE) {
            scrubbing = true;
            return true;
        }
        if (ev.getActionMasked() == MotionEvent.ACTION_UP || ev.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            scrubbing = false;
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
            cb.onSeek(target);
            return true;
        }
        return false;
    }

    public void render(Clip current, List<FeedStore.RecSection> recSections, List<FeedStore.FolderEntry> folders,
                       List<FeedStore.Playlist> playlists, int mode, String activeFolder, String activePlaylistId,
                       int vfilter, boolean smooth60, boolean muted, boolean loop, boolean shuffle,
                       boolean isPlaying, float speed, boolean coverMode, boolean hasSubtitles, int audioTrackCount,
                       int glassLevel, int theme, int motionMode) {
        this.glassLevel = glassLevel;
        this.theme = theme;
        this.motionMode = motionMode;
        applyChromeStyle();
        setPlayingVisual(isPlaying);
        if (current != null) durationMs = current.durationMs;
        metaAndFeed.removeAllViews();
        Context ctx = getContext();

        if (current != null) {
            LinearLayout info = new LinearLayout(ctx);
            info.setOrientation(VERTICAL);
            info.setPadding(dp(16), dp(14), dp(16), dp(6));

            TextView t = new TextView(ctx);
            t.setText(current.cleanCaption());
            t.setTextColor(IgIcons.textPrimary(theme));
            t.setTextSize(17f);
            t.setTypeface(IgIcons.titleTypeface(theme));
            t.setMaxLines(2);
            t.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(t);

            TextView sub = new TextView(ctx);
            sub.setText(current.sourceName + "  ·  " + current.displayWidth() + "×" + current.displayHeight()
                    + "  ·  " + current.specBadge() + "  ·  " + current.codecLabel()
                    + "  ·  " + Clip.formatSize(current.sizeBytes));
            sub.setTextColor(IgIcons.textSecondary(theme));
            sub.setTextSize(12f);
            sub.setPadding(0, dp(4), 0, 0);
            info.addView(sub);
            metaAndFeed.addView(info);
        }

        LockedHScroll actScroll = new LockedHScroll(ctx);
        LinearLayout actRow = new LinearLayout(ctx);
        actRow.setOrientation(HORIZONTAL);
        actRow.setPadding(dp(16), dp(8), dp(16), dp(12));

        boolean filtOn = vfilter != FeedStore.VFILTER_OFF;
        actRow.addView(actionPill(ctx, IgIcons.Kind.MOTION_60, FeedStore.speedLabel(speed),
                Math.abs(speed - 1.0f) > 0.02f, cb::onSpeedTap));
        actRow.addView(actionPill(ctx, coverMode ? IgIcons.Kind.FULLSCREEN : IgIcons.Kind.FULLSCREEN_EXIT,
                coverMode ? "Cover" : "Fit", coverMode, cb::onToggleFit));
        actRow.addView(actionPill(ctx, IgIcons.Kind.INFO, hasSubtitles ? "CC ON" : "CC",
                hasSubtitles, cb::onSubtitleTap));
        if (audioTrackCount > 1) {
            actRow.addView(actionPill(ctx, IgIcons.Kind.SOUND_ON, "Audio (" + audioTrackCount + ")",
                    false, cb::onAudioTrackTap));
        }
        actRow.addView(actionPill(ctx, IgIcons.Kind.FILTER, filtOn ? FeedStore.filterLabel(vfilter) : "Filter",
                filtOn, cb::onFilterTap));
        actRow.addView(actionPill(ctx, IgIcons.Kind.MOTION_60, smooth60 ? "60 ON" : "60fps",
                smooth60, cb::onToggleSmooth60));
        actRow.addView(actionPill(ctx, muted ? IgIcons.Kind.SOUND_OFF : IgIcons.Kind.SOUND_ON, muted ? "Muted" : "Sound",
                false, cb::onToggleMute));
        if (current != null) {
            actRow.addView(actionPill(ctx, IgIcons.Kind.PLAYLIST, "+ List",
                    false, () -> cb.onAssignPlaylist(current)));
        }
        actRow.addView(actionPill(ctx, IgIcons.Kind.LOOP, loop ? "Loop" : "Auto",
                false, cb::onToggleLoop));
        actRow.addView(actionPill(ctx, IgIcons.Kind.SHUFFLE, shuffle ? "Shuffle On" : "Shuffle",
                shuffle, cb::onToggleShuffle));
        actRow.addView(actionPill(ctx, IgIcons.Kind.SHARE, "Share",
                false, cb::onShare));
        actScroll.addView(actRow);
        metaAndFeed.addView(actScroll);

        View div = new View(ctx);
        div.setBackgroundColor(IgIcons.hairline(theme));
        metaAndFeed.addView(div, new LayoutParams(LayoutParams.MATCH_PARENT, 1));

        LockedHScroll chipScroll = new LockedHScroll(ctx);
        LinearLayout chipRow = new LinearLayout(ctx);
        chipRow.setOrientation(HORIZONTAL);
        chipRow.setPadding(dp(16), dp(12), dp(16), dp(8));

        chipRow.addView(filterChip(ctx, "All", mode == FeedStore.MODE_ALL, cb::onSelectAll));
        for (FeedStore.FolderEntry f : folders) {
            boolean act = mode == FeedStore.MODE_FOLDER && f.name.equals(activeFolder);
            chipRow.addView(filterChip(ctx, f.name, act, () -> cb.onSelectFolder(f.name)));
        }
        for (FeedStore.Playlist p : playlists) {
            boolean act = mode == FeedStore.MODE_PLAYLIST && p.id.equals(activePlaylistId);
            chipRow.addView(filterChip(ctx, p.name, act, () -> cb.onSelectPlaylist(p.id)));
        }
        chipRow.addView(filterChip(ctx, "+ Playlist", false, cb::onCreatePlaylist));
        chipScroll.addView(chipRow);
        metaAndFeed.addView(chipScroll);

        // Prioritized Recommendations with clear separators:
        // (1) Same playlist, (2) Same folder, (3) More folders
        int screenW = Math.min(getResources().getDisplayMetrics().widthPixels,
                getResources().getDisplayMetrics().heightPixels);
        int thumbH = Math.round((screenW - dp(52)) * 9f / 16f);

        int count = 0;
        for (FeedStore.RecSection sec : recSections) {
            if (sec.clips.isEmpty()) continue;
            if (count > 0) {
                View sep = new View(ctx);
                sep.setBackgroundColor(IgIcons.hairline(theme));
                LayoutParams slp = new LayoutParams(LayoutParams.MATCH_PARENT, 1);
                slp.setMargins(dp(16), dp(10), dp(16), dp(4));
                metaAndFeed.addView(sep, slp);
            }
            TextView hdr = new TextView(ctx);
            hdr.setText(theme == FeedStore.THEME_EDITORIAL_LIGHT ? sec.title : sec.title.toUpperCase(Locale.US));
            hdr.setTextColor(IgIcons.accentText(theme));
            hdr.setTextSize(theme == FeedStore.THEME_EDITORIAL_LIGHT ? 13f : 11.5f);
            hdr.setTypeface(IgIcons.titleTypeface(theme));
            hdr.setLetterSpacing(theme == FeedStore.THEME_EDITORIAL_LIGHT ? 0.01f : 0.06f);
            hdr.setPadding(dp(16), dp(12), dp(16), dp(4));
            metaAndFeed.addView(hdr);
            for (Clip c : sec.clips) {
                metaAndFeed.addView(videoCard(ctx, c, false, thumbH));
                count++;
            }
        }
        if (count == 0 && current == null) {
            TextView empty = new TextView(ctx);
            empty.setText("No horizontal 16:9 videos found.\nAdd landscape clips from Library or Settings.");
            empty.setTextColor(IgIcons.TEXT_SECONDARY);
            empty.setTextSize(14f);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(24), dp(36), dp(24), dp(36));
            metaAndFeed.addView(empty);
        }
        metaAndFeed.setPadding(0, 0, 0, bottomInset + dp(96));
    }

    private LinearLayout actionPill(Context ctx, IgIcons.Kind kind, String text, boolean active, Runnable onClick) {
        LinearLayout p = new LinearLayout(ctx);
        p.setOrientation(HORIZONTAL);
        p.setGravity(Gravity.CENTER_VERTICAL);
        p.setMinimumHeight(dp(44));
        p.setPadding(dp(14), dp(10), dp(16), dp(10));
        p.setBackground(active
                ? LiquidGlass.accentPill(theme, 999, density)
                : LiquidGlass.glassPill(glassLevel, 999, density, theme));
        p.setOnClickListener(v -> onClick.run());
        LiquidGlass.attachSpringPress(p, () -> Spring.forMotion(motionMode));
        int fg = active ? IgIcons.accentOnFill(theme) : IgIcons.textPrimary(theme);
        ImageView iv = new ImageView(ctx);
        iv.setImageDrawable(IgIcons.of(kind, fg, 1.9f, density));
        IgIcons.hideDecorative(iv);
        p.addView(iv, new LayoutParams(dp(16), dp(16)));
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(fg);
        tv.setTextSize(12.5f);
        tv.setSingleLine(true);
        tv.setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));
        LayoutParams tlp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(6);
        p.addView(tv, tlp);
        LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        p.setLayoutParams(lp);
        return p;
    }

    private TextView filterChip(Context ctx, String text, boolean active, Runnable onClick) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        int activeBgTheme = theme == FeedStore.THEME_EDITORIAL_LIGHT ? FeedStore.THEME_CINEMA_VAULT : FeedStore.THEME_MONO;
        int activeFg = active ? (theme == FeedStore.THEME_EDITORIAL_LIGHT ? 0xFFFFFFFF : 0xFF09090B) : IgIcons.textPrimary(theme);
        tv.setTextColor(activeFg);
        tv.setTextSize(12.5f);
        tv.setSingleLine(true);
        tv.setGravity(Gravity.CENTER);
        tv.setMinimumHeight(dp(44));
        tv.setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));
        tv.setPadding(dp(16), dp(8), dp(16), dp(8));
        if (active && theme == FeedStore.THEME_EDITORIAL_LIGHT) {
            GradientDrawable gd = new GradientDrawable();
            gd.setColor(0xFF1C1917);
            gd.setCornerRadius(dp(12));
            tv.setBackground(gd);
        } else {
            tv.setBackground(active
                    ? LiquidGlass.accentPill(activeBgTheme, 12, density)
                    : LiquidGlass.glassPill(glassLevel, 12, density, theme));
        }
        tv.setOnClickListener(v -> onClick.run());
        LiquidGlass.attachSpringPress(tv, () -> Spring.forMotion(motionMode));
        LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        tv.setLayoutParams(lp);
        return tv;
    }

    private View videoCard(Context ctx, Clip clip, boolean isActive, int thumbH) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(VERTICAL);
        card.setPadding(dp(10), dp(10), dp(10), dp(12));
        card.setBackground(LiquidGlass.card(glassLevel, 18, density, theme));
        card.setOnClickListener(v -> cb.onSelectClip(clip));
        LiquidGlass.attachSpringPress(card, () -> Spring.forMotion(motionMode));
        LayoutParams cardLp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        cardLp.setMargins(dp(16), dp(6), dp(16), dp(8));
        card.setLayoutParams(cardLp);

        FrameLayout thumbBox = new FrameLayout(ctx);
        thumbBox.setBackgroundColor(IgIcons.BG_VOID);
        thumbBox.setClipToOutline(true);
        thumbBox.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(12));
            }
        });

        ImageView iv = new ImageView(ctx);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setTag(clip.key);
        Bitmap cached = Catalog.getCachedThumbnail(clip.key, 320);
        if (cached != null && !cached.isRecycled()) iv.setImageBitmap(cached);
        else io.execute(() -> {
            Bitmap b = Catalog.loadThumbnail(ctx.getApplicationContext(), clip, 320);
            if (b != null) main.post(() -> { if (clip.key.equals(iv.getTag())) iv.setImageBitmap(b); });
        });
        thumbBox.addView(iv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        TextView spec = pillTag(ctx, clip.specBadge() + " · " + clip.codecLabel(), 0xCC0A0A0E, IgIcons.TEXT_PRIMARY);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        slp.topMargin = dp(8);
        slp.rightMargin = dp(8);
        thumbBox.addView(spec, slp);

        TextView dur = pillTag(ctx, isActive ? "Playing" : Clip.formatDuration(clip.durationMs),
                isActive ? IgIcons.accentFill(theme) : 0xCC0A0A0E,
                isActive ? IgIcons.accentOnFill(theme) : IgIcons.TEXT_PRIMARY);
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
        dlp.bottomMargin = dp(8);
        dlp.rightMargin = dp(8);
        thumbBox.addView(dur, dlp);

        card.addView(thumbBox, new LayoutParams(LayoutParams.MATCH_PARENT, thumbH));

        LinearLayout meta = new LinearLayout(ctx);
        meta.setOrientation(HORIZONTAL);
        meta.setGravity(Gravity.CENTER_VERTICAL);
        meta.setPadding(dp(2), dp(10), 0, 0);

        TextView av = new TextView(ctx);
        av.setText(clip.sourceName.substring(0, 1).toUpperCase(Locale.US));
        av.setTextColor(isActive ? IgIcons.accentOnFill(theme) : IgIcons.textPrimary(theme));
        av.setTextSize(14f);
        av.setTypeface(Typeface.DEFAULT_BOLD);
        av.setGravity(Gravity.CENTER);
        av.setBackground(isActive
                ? LiquidGlass.circleAccent(theme, density)
                : LiquidGlass.circleGlass(theme == FeedStore.THEME_EDITORIAL_LIGHT ? 0xFFE7E5E4 : 0xFF262630, 95, 999, density));
        meta.addView(av, new LayoutParams(dp(36), dp(36)));

        LinearLayout texts = new LinearLayout(ctx);
        texts.setOrientation(VERTICAL);
        TextView t = new TextView(ctx);
        t.setText(clip.cleanCaption());
        t.setTextColor(IgIcons.textPrimary(theme));
        t.setTextSize(14.5f);
        t.setTypeface(IgIcons.titleTypeface(theme));
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(t);

        TextView s = new TextView(ctx);
        s.setText(clip.sourceName + "  ·  " + clip.displayWidth() + "×" + clip.displayHeight()
                + "  ·  " + Clip.formatDuration(clip.durationMs));
        s.setTextColor(IgIcons.textSecondary(theme));
        s.setTextSize(12f);
        texts.addView(s);
        LayoutParams tlp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(12);
        meta.addView(texts, tlp);

        ImageView saveBtn = new ImageView(ctx);
        saveBtn.setImageDrawable(IgIcons.of(IgIcons.Kind.PLAYLIST, IgIcons.textSecondary(theme), 1.9f, density));
        saveBtn.setContentDescription("Add " + clip.cleanCaption() + " to playlist");
        saveBtn.setBackground(LiquidGlass.rowRipple(999, density, theme));
        saveBtn.setPadding(dp(13), dp(13), dp(13), dp(13));
        saveBtn.setOnClickListener(v -> cb.onAssignPlaylist(clip));
        LiquidGlass.attachSpringPress(saveBtn, () -> Spring.forMotion(motionMode));
        meta.addView(saveBtn, new LayoutParams(dp(48), dp(48)));

        card.addView(meta);
        return card;
    }

    private TextView pillTag(Context ctx, String text, int fill, int fg) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(fg);
        tv.setTextSize(10.5f);
        tv.setSingleLine(true);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setPadding(dp(7), dp(3), dp(7), dp(3));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(6));
        tv.setBackground(bg);
        return tv;
    }

    private int dp(int v) { return Math.round(v * density); }
}
