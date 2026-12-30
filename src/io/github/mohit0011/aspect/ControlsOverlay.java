package io.github.mohit0011.aspect;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class ControlsOverlay extends FrameLayout {
    public interface Callbacks {
        void onResumeTap();
        void onPrevTap();
        void onNextTap();
        void onFilterTap();
        void onSmooth60Tap();
        void onMuteTap();
        void onAssignPlaylistTap();
        void onLoopTap();
        void onOpenSettings();
        void onSpeedTap();
        void onToggleFit();
        void onSubtitleTap();
        void onSeek(long targetMs);
    }

    private final Callbacks cb;
    private final float density;
    private final LinearLayout topBar;
    private final LinearLayout bottomCard;
    private final TextView queueLabel;
    private final TextView specBadge;
    private final TextView speedBadge;
    private final TextView fitBadge;
    private final TextView filterBadge;
    private final TextView smoothBadge;
    private final ImageView gearBtn;
    private final View prevBtn;
    private final View playBtn;
    private final View nextBtn;
    private final TextView titleLabel;
    private final TextView timeLabel;
    private final ImageView filterIcon;
    private final TextView filterText;
    private final ImageView smoothIcon;
    private final TextView smoothText;
    private final ImageView muteIcon;
    private final TextView muteText;
    private final ImageView listIcon;
    private final TextView listText;
    private final ImageView loopIcon;
    private final TextView loopText;
    private final LinearLayout filterTile;
    private final LinearLayout smoothTile;
    private final LinearLayout muteTile;
    private final LinearLayout listTile;
    private final LinearLayout loopTile;
    private final FrameLayout scrubWrap;
    private final View scrubFill;
    private final View scrubThumb;

    private int glassLevel = FeedStore.GLASS_BALANCED;
    private int theme = FeedStore.THEME_CRIMSON;
    private int motionMode = FeedStore.MOTION_FLUID;
    private long durationMs = 0L;
    private long lastPosMs = 0L;
    private boolean scrubbing = false;
    private boolean isMuted = false;
    private int vfilter = FeedStore.VFILTER_OFF;
    private boolean smooth60 = false;

    public ControlsOverlay(Context ctx, Callbacks cb) {
        super(ctx);
        this.cb = cb;
        this.density = ctx.getResources().getDisplayMetrics().density;
        setBackgroundColor(LiquidGlass.withAlpha(0x000000, 0.34f));
        setAlpha(0f);
        setVisibility(GONE);
        setOnClickListener(v -> cb.onResumeTap());

        topBar = new LinearLayout(ctx);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(16), dp(12), dp(12), dp(8));

        queueLabel = new TextView(ctx);
        queueLabel.setTextColor(IgIcons.TEXT_PRIMARY);
        queueLabel.setTextSize(13f);
        queueLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        queueLabel.setSingleLine(true);
        queueLabel.setEllipsize(TextUtils.TruncateAt.END);
        queueLabel.setMinimumHeight(dp(40));
        queueLabel.setGravity(Gravity.CENTER_VERTICAL);
        queueLabel.setPadding(dp(14), dp(8), dp(14), dp(8));
        queueLabel.setOnClickListener(v -> cb.onOpenSettings());
        LiquidGlass.attachSpringPress(queueLabel, () -> Spring.forMotion(motionMode));
        topBar.addView(queueLabel, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));

        topBar.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));

        specBadge = badgeView(ctx);
        topBar.addView(specBadge);

        speedBadge = badgeView(ctx);
        speedBadge.setText("1×");
        speedBadge.setOnClickListener(v -> cb.onSpeedTap());
        LiquidGlass.attachSpringPress(speedBadge, () -> Spring.forMotion(motionMode));
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        spLp.leftMargin = dp(6);
        topBar.addView(speedBadge, spLp);

        fitBadge = badgeView(ctx);
        fitBadge.setText("Cover");
        fitBadge.setOnClickListener(v -> cb.onToggleFit());
        LiquidGlass.attachSpringPress(fitBadge, () -> Spring.forMotion(motionMode));
        LinearLayout.LayoutParams ftLp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        ftLp.leftMargin = dp(6);
        topBar.addView(fitBadge, ftLp);

        filterBadge = badgeView(ctx);
        filterBadge.setVisibility(GONE);
        LinearLayout.LayoutParams fbLp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        fbLp.leftMargin = dp(6);
        topBar.addView(filterBadge, fbLp);

        smoothBadge = badgeView(ctx);
        smoothBadge.setText("60fps");
        smoothBadge.setVisibility(GONE);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        sbLp.leftMargin = dp(6);
        topBar.addView(smoothBadge, sbLp);

        gearBtn = new ImageView(ctx);
        gearBtn.setImageDrawable(IgIcons.of(IgIcons.Kind.SETTINGS, IgIcons.TEXT_PRIMARY, 1.9f, density));
        gearBtn.setContentDescription("Library and Settings");
        int gp = dp(13);
        gearBtn.setPadding(gp, gp, gp, gp);
        gearBtn.setOnClickListener(v -> cb.onOpenSettings());
        LiquidGlass.attachSpringPress(gearBtn, () -> Spring.forMotion(motionMode));
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        gLp.leftMargin = dp(8);
        topBar.addView(gearBtn, gLp);

        addView(topBar, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // Center Liquid Glass transport (54dp Prev | 80dp Play | 54dp Next)
        LinearLayout center = new LinearLayout(ctx);
        center.setOrientation(LinearLayout.HORIZONTAL);
        center.setGravity(Gravity.CENTER);
        prevBtn = circleBtn(ctx, IgIcons.Kind.PREV, "Previous video", 15, IgIcons.TEXT_PRIMARY, cb::onPrevTap);
        center.addView(prevBtn, new LinearLayout.LayoutParams(dp(54), dp(54)));

        playBtn = circleBtn(ctx, IgIcons.Kind.PLAY, "Play video", 22, IgIcons.accentOnFill(theme), cb::onResumeTap);
        LinearLayout.LayoutParams playLp = new LinearLayout.LayoutParams(dp(80), dp(80));
        playLp.leftMargin = dp(20);
        playLp.rightMargin = dp(20);
        center.addView(playBtn, playLp);

        nextBtn = circleBtn(ctx, IgIcons.Kind.NEXT, "Next video", 15, IgIcons.TEXT_PRIMARY, cb::onNextTap);
        center.addView(nextBtn, new LinearLayout.LayoutParams(dp(54), dp(54)));
        addView(center, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        // Bottom minimal glass bar (thin whisper scrubber + compact icon pill strip, zero heavy box)
        bottomCard = new LinearLayout(ctx);
        bottomCard.setOrientation(LinearLayout.VERTICAL);
        bottomCard.setPadding(dp(12), dp(8), dp(12), dp(6));
        bottomCard.setOnClickListener(v -> {});

        LinearLayout titleRow = new LinearLayout(ctx);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleLabel = new TextView(ctx);
        titleLabel.setTextColor(IgIcons.TEXT_PRIMARY);
        titleLabel.setTextSize(15f);
        titleLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleLabel.setSingleLine(true);
        titleLabel.setEllipsize(TextUtils.TruncateAt.END);
        titleRow.addView(titleLabel, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        timeLabel = new TextView(ctx);
        timeLabel.setTextColor(IgIcons.TEXT_SECONDARY);
        timeLabel.setTextSize(12f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(12);
        titleRow.addView(timeLabel, tlp);
        bottomCard.addView(titleRow);

        scrubWrap = new FrameLayout(ctx);
        View track = new View(ctx);
        track.setBackground(pillBg(LiquidGlass.withAlpha(0xFFFFFF, 0.28f), 2));
        scrubWrap.addView(track, new LayoutParams(LayoutParams.MATCH_PARENT, dp(4), Gravity.CENTER_VERTICAL));
        scrubFill = new View(ctx);
        scrubWrap.addView(scrubFill, new LayoutParams(0, dp(4), Gravity.CENTER_VERTICAL | Gravity.START));
        scrubThumb = new View(ctx);
        scrubWrap.addView(scrubThumb, new LayoutParams(dp(16), dp(16), Gravity.CENTER_VERTICAL | Gravity.START));
        scrubWrap.setContentDescription("Seek video position");
        scrubWrap.setOnTouchListener((v, ev) -> handleScrub(ev));
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(48));
        swLp.topMargin = dp(2);
        bottomCard.addView(scrubWrap, swLp);

        LinearLayout actions = new LinearLayout(ctx);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        actLp.topMargin = dp(4);

        filterIcon = icon(ctx, IgIcons.Kind.FILTER, IgIcons.TEXT_PRIMARY);
        filterText = actionLabel(ctx, "Filter");
        filterTile = actionItem(ctx, filterIcon, filterText, "Video filter", cb::onFilterTap);
        actions.addView(filterTile, weighted(0));

        smoothIcon = icon(ctx, IgIcons.Kind.MOTION_60, IgIcons.TEXT_PRIMARY);
        smoothText = actionLabel(ctx, "60fps");
        smoothTile = actionItem(ctx, smoothIcon, smoothText, "Toggle smooth 60fps", cb::onSmooth60Tap);
        actions.addView(smoothTile, weighted(dp(8)));

        muteIcon = icon(ctx, IgIcons.Kind.SOUND_ON, IgIcons.TEXT_PRIMARY);
        muteText = actionLabel(ctx, "Sound");
        muteTile = actionItem(ctx, muteIcon, muteText, "Toggle sound", cb::onMuteTap);
        actions.addView(muteTile, weighted(dp(8)));

        listIcon = icon(ctx, IgIcons.Kind.PLAYLIST, IgIcons.TEXT_PRIMARY);
        listText = actionLabel(ctx, "+ List");
        listTile = actionItem(ctx, listIcon, listText, "Add to playlist", cb::onAssignPlaylistTap);
        actions.addView(listTile, weighted(dp(8)));

        loopIcon = icon(ctx, IgIcons.Kind.LOOP, IgIcons.TEXT_PRIMARY);
        loopText = actionLabel(ctx, "Loop");
        loopTile = actionItem(ctx, loopIcon, loopText, "Toggle loop", cb::onLoopTap);
        actions.addView(loopTile, weighted(dp(8)));
        bottomCard.addView(actions, actLp);

        LayoutParams bcLp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        bcLp.leftMargin = dp(12);
        bcLp.rightMargin = dp(12);
        bcLp.bottomMargin = dp(76); // Leaves room for floating glass dock
        addView(bottomCard, bcLp);

        applyStyle(glassLevel, theme, motionMode);
    }

    public void applyStyle(int glassLevel, int theme, int motionMode) {
        this.glassLevel = glassLevel;
        this.theme = theme;
        this.motionMode = motionMode;
        boolean light = FeedStore.isLightTheme(theme);
        // Minimal Glass stays ultra-clean translucent over dark blurred video in both Light & Dark themes
        int ovFg = 0xFFF8FAFC;
        int ovSub = 0xD0FFFFFF;
        int glassFill = light ? LiquidGlass.withAlpha(0x1C1917, 0.44f) : LiquidGlass.withAlpha(0x141822, 0.42f);

        queueLabel.setBackground(LiquidGlass.circleGlass(glassFill, 96, 999, density));
        queueLabel.setTextColor(ovFg);
        specBadge.setBackground(LiquidGlass.circleGlass(glassFill, 96, 999, density));
        specBadge.setTextColor(ovFg);
        speedBadge.setBackground(LiquidGlass.circleGlass(glassFill, 96, 999, density));
        speedBadge.setTextColor(ovFg);
        fitBadge.setBackground(LiquidGlass.circleGlass(glassFill, 96, 999, density));
        fitBadge.setTextColor(ovFg);
        gearBtn.setBackground(LiquidGlass.circleGlass(glassFill, 96, 999, density));
        gearBtn.setImageDrawable(IgIcons.of(IgIcons.Kind.SETTINGS, ovFg, 1.85f, density));
        prevBtn.setBackground(LiquidGlass.circleGlass(glassFill, 110, 999, density));
        ((ImageView) prevBtn).setImageDrawable(IgIcons.of(IgIcons.Kind.PREV, ovFg));
        nextBtn.setBackground(LiquidGlass.circleGlass(glassFill, 110, 999, density));
        ((ImageView) nextBtn).setImageDrawable(IgIcons.of(IgIcons.Kind.NEXT, ovFg));
        playBtn.setBackground(LiquidGlass.circleGlass(LiquidGlass.withAlpha(0xFFFFFF, 0.24f), 165, 999, density));
        ((ImageView) playBtn).setImageDrawable(IgIcons.of(IgIcons.Kind.PLAY, 0xFFFFFFFF));

        // Borderless transparent container keeps video visible (Minimal Glass whisper look)
        bottomCard.setBackground(null);
        titleLabel.setTextColor(ovFg);
        titleLabel.setShadowLayer(dp(4), 0, dp(1), 0xAA000000);
        titleLabel.setTypeface(IgIcons.titleTypeface(theme));
        timeLabel.setTextColor(ovSub);
        timeLabel.setShadowLayer(dp(4), 0, dp(1), 0xAA000000);
        listIcon.setImageDrawable(IgIcons.of(IgIcons.Kind.PLAYLIST, ovFg, 1.85f, density));
        listText.setTextColor(ovFg);
        loopIcon.setImageDrawable(IgIcons.of(IgIcons.Kind.LOOP, ovFg, 1.85f, density));
        loopText.setTextColor(ovFg);

        int scrubCol = light ? 0xFFE60023 : 0xFFF4F1EA;
        scrubFill.setBackground(pillBg(scrubCol, 2));
        GradientDrawable td = new GradientDrawable();
        td.setShape(GradientDrawable.OVAL);
        td.setColor(0xFFFFFFFF);
        td.setStroke(dp(2), scrubCol);
        scrubThumb.setBackground(td);

        filterBadge.setBackground(LiquidGlass.accentPill(theme, 999, density));
        filterBadge.setTextColor(IgIcons.accentOnFill(theme));
        smoothBadge.setBackground(LiquidGlass.accentPill(theme, 999, density));
        smoothBadge.setTextColor(IgIcons.accentOnFill(theme));

        filterTile.setBackground(LiquidGlass.circleGlass(glassFill, 82, 999, density));
        smoothTile.setBackground(LiquidGlass.circleGlass(glassFill, 82, 999, density));
        muteTile.setBackground(LiquidGlass.circleGlass(glassFill, 82, 999, density));
        listTile.setBackground(LiquidGlass.circleGlass(glassFill, 82, 999, density));
        loopTile.setBackground(LiquidGlass.circleGlass(glassFill, 82, 999, density));

        listTile.setOnLongClickListener(v -> { cb.onSubtitleTap(); return true; });
        setFilterMode(vfilter);
        setSmooth60(smooth60);
        setMuted(isMuted);
    }

    public void setSpeedAndFit(float speed, boolean cover) {
        speedBadge.setText(FeedStore.speedLabel(speed));
        fitBadge.setText(cover ? "Cover" : "Fit");
    }

    private TextView badgeView(Context ctx) {
        TextView tv = new TextView(ctx);
        tv.setTextColor(IgIcons.TEXT_PRIMARY);
        tv.setTextSize(10.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setPadding(dp(10), dp(6), dp(10), dp(6));
        return tv;
    }

    private ImageView icon(Context ctx, IgIcons.Kind kind, int color) {
        ImageView iv = new ImageView(ctx);
        iv.setImageDrawable(IgIcons.of(kind, color, 1.9f, density));
        IgIcons.hideDecorative(iv);
        return iv;
    }

    private LinearLayout.LayoutParams weighted(int leftMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(56), 1f);
        lp.leftMargin = leftMargin;
        return lp;
    }

    private View circleBtn(Context ctx, IgIcons.Kind kind, String desc, int padDp, int color, Runnable onClick) {
        ImageView iv = new ImageView(ctx);
        iv.setImageDrawable(IgIcons.of(kind, color));
        iv.setContentDescription(desc);
        int p = dp(padDp);
        iv.setPadding(p, p, p, p);
        iv.setOnClickListener(v -> onClick.run());
        LiquidGlass.attachSpringPress(iv, () -> Spring.forMotion(motionMode));
        return iv;
    }

    private LinearLayout actionItem(Context ctx, ImageView iv, TextView label, String desc, Runnable onClick) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setContentDescription(desc);
        col.setOnClickListener(v -> onClick.run());
        LiquidGlass.attachSpringPress(col, () -> Spring.forMotion(motionMode));
        col.addView(iv, new LinearLayout.LayoutParams(dp(20), dp(20)));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        llp.topMargin = dp(4);
        col.addView(label, llp);
        return col;
    }

    private TextView actionLabel(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(IgIcons.TEXT_PRIMARY);
        tv.setTextSize(11f);
        tv.setSingleLine(true);
        return tv;
    }

    private GradientDrawable pillBg(int fill, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(dp(radiusDp));
        return gd;
    }

    private boolean handleScrub(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN && getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        int w = Math.max(1, scrubWrap.getWidth());
        float frac = Math.max(0f, Math.min(1f, ev.getX() / w));
        long target = Math.round(frac * durationMs);
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                scrubbing = true;
                renderProgress(frac, target);
                return true;
            case MotionEvent.ACTION_MOVE:
                renderProgress(frac, target);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                scrubbing = false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                renderProgress(frac, target);
                cb.onSeek(target);
                return true;
        }
        return false;
    }

    private void renderProgress(float frac, long posMs) {
        lastPosMs = posMs;
        int w = scrubWrap.getWidth();
        if (w > 0) {
            LayoutParams fp = (LayoutParams) scrubFill.getLayoutParams();
            fp.width = Math.round(frac * w);
            scrubFill.setLayoutParams(fp);
            LayoutParams tp = (LayoutParams) scrubThumb.getLayoutParams();
            tp.leftMargin = Math.max(0, Math.min(w - dp(16), Math.round(frac * w) - dp(8)));
            scrubThumb.setLayoutParams(tp);
        } else {
            scrubWrap.post(() -> {
                if (scrubWrap.getWidth() > 0) {
                    float f = durationMs > 0L ? Math.max(0f, Math.min(1f, (float) lastPosMs / durationMs)) : 0f;
                    renderProgress(f, lastPosMs);
                }
            });
        }
        timeLabel.setText(Clip.formatDuration(posMs) + " / " + Clip.formatDuration(durationMs));
    }

    public void setInsets(int topInset, int bottomInset) {
        topBar.setPadding(dp(16), topInset + dp(10), dp(12), dp(8));
        LayoutParams bcLp = (LayoutParams) bottomCard.getLayoutParams();
        bcLp.bottomMargin = bottomInset + dp(76);
        bottomCard.setLayoutParams(bcLp);
    }

    public void show(boolean visible) {
        animate().cancel();
        boolean instant = motionMode == FeedStore.MOTION_REDUCED || !ValueAnimator.areAnimatorsEnabled();
        if (visible) {
            setVisibility(VISIBLE);
            if (instant) setAlpha(1f);
            else animate().alpha(1f).setDuration(150).start();
            scrubWrap.post(() -> {
                float f = durationMs > 0L ? Math.max(0f, Math.min(1f, (float) lastPosMs / durationMs)) : 0f;
                renderProgress(f, lastPosMs);
            });
        } else {
            if (instant) {
                setAlpha(0f);
                setVisibility(GONE);
            } else {
                animate().alpha(0f).setDuration(110).withEndAction(() -> setVisibility(GONE)).start();
            }
        }
    }

    public void bind(Clip clip, String queueName, int index, int total,
                     boolean muted, boolean loop, int vfilter, boolean smooth60, long posMs) {
        queueLabel.setText(queueName + " · " + (total > 0 ? (index + 1) : 0) + "/" + total);
        if (clip != null) {
            specBadge.setText(clip.specBadge() + " · " + clip.codecLabel());
            titleLabel.setText(clip.cleanCaption());
            durationMs = clip.durationMs;
        } else {
            specBadge.setText("—");
            titleLabel.setText("No video");
            durationMs = 0L;
        }
        setMuted(muted);
        setLoop(loop);
        setFilterMode(vfilter);
        setSmooth60(smooth60);
        updatePosition(posMs, durationMs);
    }

    public void setMuted(boolean muted) {
        this.isMuted = muted;
        int col = muted ? 0xB8FFFFFF : 0xFFF8FAFC;
        muteIcon.setImageDrawable(IgIcons.of(muted ? IgIcons.Kind.SOUND_OFF : IgIcons.Kind.SOUND_ON,
                col, 1.85f, density));
        muteText.setText(muted ? "Muted" : "Sound");
        muteText.setTextColor(col);
    }

    public void setLoop(boolean loop) { loopText.setText(loop ? "Loop" : "Auto"); }

    public void setFilterMode(int vfilter) {
        this.vfilter = vfilter;
        boolean on = vfilter != FeedStore.VFILTER_OFF;
        String lbl = FeedStore.filterLabel(vfilter);
        int txtCol = on ? (FeedStore.isLightTheme(theme) ? 0xFFFCA5A5 : 0xFFFDE68A) : 0xFFF8FAFC;
        filterIcon.setImageDrawable(IgIcons.of(IgIcons.Kind.FILTER, txtCol, 1.85f, density));
        filterText.setText(on ? lbl : "Filter");
        filterText.setTextColor(txtCol);
        filterBadge.setText(lbl);
        filterBadge.setVisibility(on ? VISIBLE : GONE);
    }

    public void setSmooth60(boolean on) {
        this.smooth60 = on;
        int txtCol = on ? (FeedStore.isLightTheme(theme) ? 0xFFFCA5A5 : 0xFFFDE68A) : 0xFFF8FAFC;
        smoothIcon.setImageDrawable(IgIcons.of(IgIcons.Kind.MOTION_60, txtCol, 1.85f, density));
        smoothText.setText(on ? "60 ON" : "60fps");
        smoothText.setTextColor(txtCol);
        smoothBadge.setVisibility(on ? VISIBLE : GONE);
    }

    public void updatePosition(long posMs, long durMs) {
        if (durMs > 0L) durationMs = durMs;
        if (!scrubbing) {
            float frac = durationMs > 0L ? Math.max(0f, Math.min(1f, (float) posMs / durationMs)) : 0f;
            renderProgress(frac, posMs);
        }
    }

    private int dp(int v) { return Math.round(v * density); }
}
