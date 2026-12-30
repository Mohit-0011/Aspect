package app.aspect.local;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

public final class SettingsPage extends LinearLayout {
    public interface Callbacks {
        void onClose();
        void onToggleLightDark();
        void onToggleSwapPages();
        void onPickLaunchPage();
        void onToggleAutoSplit();
        void onPickDockMode();
        void onPickGlassLevel();
        void onPickMotionMode();
        void onPickAccentTheme();
        void onToggleHaptics();
        void onPickDisplayScale();
        void onToggleBgPlay();
        void onTogglePip();
        void onPlayAll();
        void onPlayFolder(String folderName);
        void onPlayPlaylist(String playlistId);
        void onCreatePlaylist();
        void onDeletePlaylist(String playlistId);
        void onChooseFolder();
        void onSelectVideos();
        void onToggleMediaStore();
        void onToggleSamples();
        void onRefresh();
        void onFilterTap();
        void onToggleSmooth60();
        void onToggleLoop();
        void onToggleShuffle();
        void onToggleMute();
        void onShareCurrent();
        void onResetAll();
    }

    private final Callbacks cb;
    private final float density;
    private final LinearLayout header;
    private final TextView titleView;
    private final TextView subView;
    private final View headerDiv;
    private final TextView backBtn;
    private final LinearLayout body;
    private int glassLevel = FeedStore.GLASS_BALANCED;
    private int theme = FeedStore.THEME_CRIMSON;
    private int motionMode = FeedStore.MOTION_FLUID;

    public SettingsPage(Context ctx, Callbacks cb) {
        super(ctx);
        this.cb = cb;
        this.density = ctx.getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);
        setClickable(true);

        header = new LinearLayout(ctx);
        header.setOrientation(HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(14), dp(16), dp(12));

        LinearLayout titleCol = new LinearLayout(ctx);
        titleCol.setOrientation(VERTICAL);
        titleView = new TextView(ctx);
        titleView.setText("Library & Settings");
        titleView.setTextColor(IgIcons.TEXT_PRIMARY);
        titleView.setTextSize(20f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleCol.addView(titleView);
        subView = new TextView(ctx);
        subView.setText("Offline Video Player");
        subView.setTextColor(IgIcons.TEXT_SECONDARY);
        subView.setTextSize(12f);
        titleCol.addView(subView);
        header.addView(titleCol, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        backBtn = new TextView(ctx);
        backBtn.setText("Player →");
        backBtn.setTextSize(13f);
        backBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        backBtn.setGravity(Gravity.CENTER);
        backBtn.setMinHeight(dp(48));
        backBtn.setPadding(dp(16), dp(10), dp(16), dp(10));
        backBtn.setOnClickListener(v -> cb.onClose());
        LiquidGlass.attachSpringPress(backBtn, () -> Spring.forMotion(motionMode));
        header.addView(backBtn);
        addView(header);

        headerDiv = new View(ctx);
        addView(headerDiv, new LayoutParams(LayoutParams.MATCH_PARENT, 1));

        ScrollView scroll = new ScrollView(ctx);
        body = new LinearLayout(ctx);
        body.setOrientation(VERTICAL);
        body.setPadding(dp(16), dp(8), dp(16), dp(88));
        scroll.addView(body);
        addView(scroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
    }

    public void setInsets(int topInset, int bottomInset) {
        header.setPadding(dp(16), topInset + dp(12), dp(16), dp(12));
        body.setPadding(dp(16), dp(8), dp(16), bottomInset + dp(116));
    }

    public void render(boolean swapPages, int launchPage, boolean autoSplit, int dockMode,
                       int glassLevel, int motionMode, int theme, boolean haptics,
                       int displayScalePct, boolean bgPlay, boolean pipEnabled,
                       int mode, String activeFolder, String activePlaylistId,
                       List<Clip> allClips, List<FeedStore.FolderEntry> folders,
                       List<FeedStore.Playlist> playlists, int sourceCount,
                       boolean includeSamples, boolean mediaStoreScan, int vfilter, boolean smooth60,
                       boolean loop, boolean shuffle, boolean muted,
                       Clip currentClip, PlaybackStats.Snapshot snap, float glOutFps) {
        this.glassLevel = glassLevel;
        this.theme = theme;
        this.motionMode = motionMode;

        int tp = IgIcons.textPrimary(theme);
        int ts = IgIcons.textSecondary(theme);
        setBackground(LiquidGlass.ambientWallpaper(theme, glassLevel));
        header.setBackgroundColor(IgIcons.headerColor(theme, glassLevel));
        titleView.setTextColor(tp);
        titleView.setTypeface(IgIcons.titleTypeface(theme));
        subView.setTextColor(ts);
        headerDiv.setBackgroundColor(IgIcons.hairline(theme));
        backBtn.setBackground(LiquidGlass.accentPill(theme, 999, density));
        backBtn.setTextColor(IgIcons.accentOnFill(theme));
        backBtn.setText(swapPages ? "Player" : "Back");

        int accentTxt = IgIcons.accentText(theme);
        int accentFill = IgIcons.accentFill(theme);
        boolean isLight = FeedStore.isLightTheme(theme);
        body.removeAllViews();
        Context ctx = getContext();

        // Compact Light / Dark switch (Editorial Light ↔ Cinema Vault)
        LinearLayout modeRow = new LinearLayout(ctx);
        modeRow.setOrientation(HORIZONTAL);
        modeRow.setGravity(Gravity.CENTER_VERTICAL);
        modeRow.setPadding(dp(14), dp(10), dp(10), dp(10));
        modeRow.setBackground(LiquidGlass.card(glassLevel, 18, density, theme));
        LinearLayout.LayoutParams mrLp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        mrLp.topMargin = dp(6);
        modeRow.setLayoutParams(mrLp);

        LinearLayout ml = new LinearLayout(ctx);
        ml.setOrientation(VERTICAL);
        TextView mt = new TextView(ctx);
        mt.setText(isLight ? "Light · Editorial" : "Dark · Cinema Vault");
        mt.setTextColor(tp);
        mt.setTextSize(14.5f);
        mt.setTypeface(IgIcons.titleTypeface(theme));
        ml.addView(mt);
        TextView ms = new TextView(ctx);
        ms.setText("Switch between Editorial Light and Cinema Vault");
        ms.setTextColor(ts);
        ms.setTextSize(11.5f);
        ml.addView(ms);
        modeRow.addView(ml, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout seg = new LinearLayout(ctx);
        seg.setOrientation(HORIZONTAL);
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        GradientDrawable segBg = new GradientDrawable();
        segBg.setCornerRadius(dp(999));
        segBg.setColor(isLight ? 0xFFEAE7E0 : 0xFF1F2430);
        seg.setBackground(segBg);
        TextView lightBtn = modeChip(ctx, "Light", isLight, () -> { if (!isLight) cb.onToggleLightDark(); });
        TextView darkBtn = modeChip(ctx, "Dark", !isLight, () -> { if (isLight) cb.onToggleLightDark(); });
        seg.addView(lightBtn);
        seg.addView(darkBtn);
        modeRow.addView(seg);
        body.addView(modeRow);

        // 0. NAVIGATION & LAYOUT
        section(ctx, "NAVIGATION & LAYOUT");
        LinearLayout nCard = card(ctx);
        nCard.addView(toggleRow(ctx, IgIcons.Kind.LANDSCAPE_MODE,
                "Reverse pane order",
                swapPages ? "Settings · Wide · Shorts · Library" : "Library · Shorts · Wide · Settings",
                swapPages, accentFill, cb::onToggleSwapPages));
        divider(ctx, nCard);
        nCard.addView(row(ctx, IgIcons.Kind.VERTICAL_MODE, "Default launch page",
                FeedStore.launchLabel(launchPage), tp, cb::onPickLaunchPage));
        divider(ctx, nCard);
        nCard.addView(toggleRow(ctx, IgIcons.Kind.VIDEO_FILE,
                "Auto-split by orientation",
                "Vertical clips center · 16:9 clips side",
                autoSplit, accentFill, cb::onToggleAutoSplit));
        divider(ctx, nCard);
        nCard.addView(row(ctx, IgIcons.Kind.MORE, "Glass dock pill",
                FeedStore.dockLabel(dockMode), tp, cb::onPickDockMode));
        body.addView(nCard);

        // 1. LIQUID GLASS & MOTION
        section(ctx, "LIQUID GLASS & MOTION");
        LinearLayout gCard = card(ctx);
        gCard.addView(row(ctx, IgIcons.Kind.INFO, "Glass opacity",
                FeedStore.glassLabel(glassLevel), tp, cb::onPickGlassLevel));
        divider(ctx, gCard);
        gCard.addView(row(ctx, IgIcons.Kind.MOTION_60, "Animation feel",
                FeedStore.motionLabel(motionMode), tp, cb::onPickMotionMode));
        divider(ctx, gCard);
        gCard.addView(row(ctx, IgIcons.Kind.FILTER, "Appearance theme",
                FeedStore.themeLabel(theme), tp, cb::onPickAccentTheme));
        divider(ctx, gCard);
        gCard.addView(toggleRow(ctx, IgIcons.Kind.CHECK,
                "Haptic feedback",
                "Subtle tactile tick on snap & toggles",
                haptics, accentFill, cb::onToggleHaptics));
        divider(ctx, gCard);
        gCard.addView(row(ctx, IgIcons.Kind.VERTICAL_MODE, "Display size",
                displayScalePct + "%", tp, cb::onPickDisplayScale));
        body.addView(gCard);

        // 1b. BACKGROUND & PIP (ON by default for horizontal)
        section(ctx, "BACKGROUND & PIP (WIDE)");
        LinearLayout bCard = card(ctx);
        bCard.addView(toggleRow(ctx, IgIcons.Kind.SOUND_ON,
                "Background playback",
                "Keep horizontal audio playing off-app",
                bgPlay, accentFill, cb::onToggleBgPlay));
        divider(ctx, bCard);
        bCard.addView(toggleRow(ctx, IgIcons.Kind.LANDSCAPE_MODE,
                "Picture-in-Picture (PiP)",
                "Auto-float 16:9 video when leaving app",
                pipEnabled, accentFill, cb::onTogglePip));
        body.addView(bCard);

        // 2. QUEUE & FOLDERS
        section(ctx, "QUEUE & FOLDERS");
        LinearLayout qCard = card(ctx);
        qCard.addView(row(ctx, mode == FeedStore.MODE_ALL ? IgIcons.Kind.CHECK : IgIcons.Kind.PLAY,
                "All videos", String.valueOf(allClips.size()),
                mode == FeedStore.MODE_ALL ? accentTxt : tp, cb::onPlayAll));
        for (FeedStore.FolderEntry f : folders) {
            divider(ctx, qCard);
            boolean active = mode == FeedStore.MODE_FOLDER && f.name.equals(activeFolder);
            qCard.addView(row(ctx, active ? IgIcons.Kind.CHECK : IgIcons.Kind.FOLDER,
                    f.name, String.valueOf(f.count),
                    active ? accentTxt : tp, () -> cb.onPlayFolder(f.name)));
        }
        body.addView(qCard);

        // 3. PLAYLISTS
        section(ctx, "PLAYLISTS");
        LinearLayout pCard = card(ctx);
        pCard.addView(row(ctx, IgIcons.Kind.PLUS, "Create playlist", null, accentTxt, cb::onCreatePlaylist));
        for (FeedStore.Playlist p : playlists) {
            divider(ctx, pCard);
            boolean active = mode == FeedStore.MODE_PLAYLIST && p.id.equals(activePlaylistId);
            LinearLayout r = row(ctx, active ? IgIcons.Kind.CHECK : IgIcons.Kind.PLAYLIST,
                    p.name, String.valueOf(p.clipKeys.size()),
                    active ? accentTxt : tp, () -> cb.onPlayPlaylist(p.id));
            ImageView del = new ImageView(ctx);
            del.setImageDrawable(IgIcons.of(IgIcons.Kind.TRASH, ts, 1.9f, density));
            del.setContentDescription("Delete playlist " + p.name);
            del.setBackground(LiquidGlass.rowRipple(999, density, theme));
            del.setPadding(dp(13), dp(13), dp(13), dp(13));
            del.setOnClickListener(v -> cb.onDeletePlaylist(p.id));
            LiquidGlass.attachSpringPress(del, () -> Spring.forMotion(motionMode));
            LayoutParams dlp = new LayoutParams(dp(48), dp(48));
            dlp.leftMargin = dp(4);
            r.addView(del, dlp);
            pCard.addView(r);
        }
        body.addView(pCard);

        // 4. VIDEO SOURCES
        section(ctx, "VIDEO SOURCES (" + sourceCount + ")");
        LinearLayout sCard = card(ctx);
        sCard.addView(row(ctx, IgIcons.Kind.FOLDER, "Choose a folder", null, tp, cb::onChooseFolder));
        divider(ctx, sCard);
        sCard.addView(row(ctx, IgIcons.Kind.VIDEO_FILE, "Select videos", null, tp, cb::onSelectVideos));
        divider(ctx, sCard);
        sCard.addView(toggleRow(ctx, IgIcons.Kind.FOLDER, "Scan device videos",
                "Auto-load Camera, Movies & Downloads",
                mediaStoreScan, accentFill, cb::onToggleMediaStore));
        divider(ctx, sCard);
        sCard.addView(toggleRow(ctx, IgIcons.Kind.INFO, "Built-in test clips",
                "4K60 H.264/HEVC · 1080p60 · 720p30",
                includeSamples, accentFill, cb::onToggleSamples));
        divider(ctx, sCard);
        sCard.addView(row(ctx, IgIcons.Kind.REFRESH, "Refresh videos", null, tp, cb::onRefresh));
        body.addView(sCard);

        // 5. PLAYBACK & ENHANCEMENT
        section(ctx, "PLAYBACK & ENHANCEMENT");
        LinearLayout vCard = card(ctx);
        vCard.addView(row(ctx, IgIcons.Kind.FILTER, "Video filter", FeedStore.filterLabel(vfilter),
                vfilter != FeedStore.VFILTER_OFF ? accentTxt : tp, cb::onFilterTap));
        divider(ctx, vCard);
        vCard.addView(toggleRow(ctx, IgIcons.Kind.MOTION_60, "Smooth 60fps",
                "GPU frame blend for lower-FPS videos",
                smooth60, accentFill, cb::onToggleSmooth60));
        divider(ctx, vCard);
        vCard.addView(row(ctx, IgIcons.Kind.LOOP, "Playback mode",
                loop ? "Loop current" : "Auto-advance", tp, cb::onToggleLoop));
        divider(ctx, vCard);
        vCard.addView(toggleRow(ctx, IgIcons.Kind.SHUFFLE, "Shuffle queue", "Randomize video order",
                shuffle, accentFill, cb::onToggleShuffle));
        divider(ctx, vCard);
        vCard.addView(toggleRow(ctx, muted ? IgIcons.Kind.SOUND_OFF : IgIcons.Kind.SOUND_ON,
                "Audio", muted ? "Muted" : "Sound enabled",
                !muted, accentFill, cb::onToggleMute));
        body.addView(vCard);

        // 6. CURRENT VIDEO DETAILS
        if (currentClip != null) {
            section(ctx, "CURRENT VIDEO");
            LinearLayout cCard = card(ctx);
            detail(ctx, cCard, "File", currentClip.title);
            detail(ctx, cCard, "Folder", currentClip.sourceName);
            detail(ctx, cCard, "Resolution", currentClip.displayWidth() + " × " + currentClip.displayHeight());
            detail(ctx, cCard, "Specs", String.format(Locale.US, "%.1f fps · %s · %s",
                    currentClip.fps, currentClip.codecLabel(), Clip.formatSize(currentClip.sizeBytes)));
            if (snap != null) {
                String modeStr = snap.fallback ? "MediaPlayer" : snap.decoderName + (snap.hardware ? " [HW]" : " [SW]");
                detail(ctx, cCard, "Decoder", modeStr);
                String outStr = FeedStore.shouldInterpolate(smooth60, currentClip.fps) && glOutFps > 1f
                        ? String.format(Locale.US, "%.1f fps decode → %.1f fps out", snap.renderedFps, glOutFps)
                        : String.format(Locale.US, "%.1f fps · %d drop", snap.renderedFps, snap.droppedFrames);
                detail(ctx, cCard, "Output", outStr);
            }
            divider(ctx, cCard);
            cCard.addView(row(ctx, IgIcons.Kind.SHARE, "Share video", null, accentTxt, cb::onShareCurrent));
            body.addView(cCard);
        }

        // 7. DATA
        section(ctx, "DATA");
        LinearLayout dCard = card(ctx);
        dCard.addView(row(ctx, IgIcons.Kind.CLOSE, "Reset sources & playlists", null, accentTxt, cb::onResetAll));
        body.addView(dCard);
    }

    private TextView modeChip(Context ctx, String label, boolean active, Runnable onClick) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(12f);
        tv.setGravity(Gravity.CENTER);
        tv.setMinHeight(dp(36));
        tv.setPadding(dp(14), dp(6), dp(14), dp(6));
        tv.setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));
        if (active) {
            GradientDrawable gd = new GradientDrawable();
            gd.setCornerRadius(dp(999));
            gd.setColor(FeedStore.isLightTheme(theme) ? 0xFF1C1917 : 0xFFF4F1EA);
            tv.setBackground(gd);
            tv.setTextColor(FeedStore.isLightTheme(theme) ? 0xFFF8F7F4 : 0xFF090B10);
        } else {
            tv.setTextColor(IgIcons.textSecondary(theme));
        }
        tv.setOnClickListener(v -> onClick.run());
        LiquidGlass.attachSpringPress(tv, () -> Spring.forMotion(motionMode));
        return tv;
    }

    private void section(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(IgIcons.textSecondary(theme));
        tv.setTextSize(11.5f);
        tv.setTypeface(IgIcons.titleTypeface(theme));
        tv.setLetterSpacing(theme == FeedStore.THEME_EDITORIAL_LIGHT ? 0.02f : 0.06f);
        tv.setPadding(dp(6), dp(18), dp(6), dp(8));
        body.addView(tv);
    }

    private LinearLayout card(Context ctx) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(VERTICAL);
        box.setBackground(LiquidGlass.card(glassLevel, 18, density, theme));
        box.setClipToOutline(true);
        return box;
    }

    private void divider(Context ctx, LinearLayout parent) {
        View d = new View(ctx);
        d.setBackgroundColor(IgIcons.hairline(theme));
        LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT, 1);
        lp.leftMargin = dp(50);
        parent.addView(d, lp);
    }

    private LinearLayout row(Context ctx, IgIcons.Kind kind, String text, String trailing, int color, Runnable onClick) {
        LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(52));
        r.setPadding(dp(16), dp(12), dp(16), dp(12));
        r.setBackground(LiquidGlass.rowRipple(0, density, theme));
        LiquidGlass.attachSpringPress(r, () -> Spring.forMotion(motionMode));
        r.setOnClickListener(v -> onClick.run());

        ImageView iv = new ImageView(ctx);
        iv.setImageDrawable(IgIcons.of(kind, color, 1.9f, density));
        IgIcons.hideDecorative(iv);
        r.addView(iv, new LayoutParams(dp(20), dp(20)));

        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(14.5f);
        LayoutParams tlp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(14);
        r.addView(tv, tlp);

        if (trailing != null) {
            TextView tr = new TextView(ctx);
            tr.setText(trailing);
            tr.setTextColor("Appearance theme".equals(text) ? IgIcons.accentText(theme) : IgIcons.textSecondary(theme));
            tr.setTextSize(13f);
            r.addView(tr);
        }
        return r;
    }

    private LinearLayout toggleRow(Context ctx, IgIcons.Kind kind, String title, String desc,
                                   boolean on, int activeColor, Runnable onClick) {
        LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(58));
        r.setPadding(dp(16), dp(12), dp(16), dp(12));
        r.setBackground(LiquidGlass.rowRipple(0, density, theme));
        LiquidGlass.attachSpringPress(r, () -> Spring.forMotion(motionMode));
        r.setOnClickListener(v -> onClick.run());
        r.setContentDescription(title + ", " + (on ? "On" : "Off"));
        r.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Switch.class.getName());
                info.setCheckable(true);
                info.setChecked(on);
            }
        });

        ImageView iv = new ImageView(ctx);
        iv.setImageDrawable(IgIcons.of(kind, on ? IgIcons.accentText(theme) : IgIcons.textSecondary(theme), 1.9f, density));
        IgIcons.hideDecorative(iv);
        r.addView(iv, new LayoutParams(dp(20), dp(20)));

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(VERTICAL);
        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextColor(IgIcons.textPrimary(theme));
        tv.setTextSize(14.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textCol.addView(tv);
        TextView sub = new TextView(ctx);
        sub.setText(desc);
        sub.setTextColor(IgIcons.textSecondary(theme));
        sub.setTextSize(12f);
        textCol.addView(sub);
        LayoutParams tlp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(14);
        tlp.rightMargin = dp(12);
        r.addView(textCol, tlp);

        FrameLayout track = new FrameLayout(ctx);
        GradientDrawable tb = new GradientDrawable();
        tb.setCornerRadius(dp(999));
        int offTrack = theme == FeedStore.THEME_EDITORIAL_LIGHT ? 0xFFD6D3D1 : 0xFF3A3A46;
        tb.setColor(on ? activeColor : offTrack);
        track.setBackground(tb);
        View thumb = new View(ctx);
        GradientDrawable th = new GradientDrawable();
        th.setShape(GradientDrawable.OVAL);
        boolean darkThumb = on && (theme == FeedStore.THEME_MONO || theme == FeedStore.THEME_CINEMA_VAULT);
        th.setColor(darkThumb ? 0xFF090B10 : 0xFFFFFFFF);
        thumb.setBackground(th);
        track.addView(thumb, new FrameLayout.LayoutParams(dp(20), dp(20),
                Gravity.CENTER_VERTICAL | (on ? Gravity.END : Gravity.START)));
        track.setPadding(dp(3), dp(3), dp(3), dp(3));
        track.setContentDescription(title + (on ? " On" : " Off"));
        r.addView(track, new LayoutParams(dp(48), dp(26)));
        return r;
    }

    private void detail(Context ctx, LinearLayout parent, String k, String v) {
        LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(HORIZONTAL);
        r.setPadding(dp(16), dp(7), dp(16), dp(7));
        TextView kt = new TextView(ctx);
        kt.setText(k);
        kt.setTextColor(IgIcons.textSecondary(theme));
        kt.setTextSize(12.5f);
        r.addView(kt, new LayoutParams(dp(86), LayoutParams.WRAP_CONTENT));
        TextView vt = new TextView(ctx);
        vt.setText(v);
        vt.setTextColor(IgIcons.textPrimary(theme));
        vt.setTextSize(12.5f);
        r.addView(vt, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        parent.addView(r);
    }

    private int dp(int v) { return Math.round(v * density); }
}
