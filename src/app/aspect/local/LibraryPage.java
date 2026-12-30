/*
 * TODO Checklist — LibraryPage (v8.0 Editorial Light & Cinema Vault):
 * [x] Default Hero Poster Deck matching Editorial Light (stacked rounded card) & Cinema Vault (full-bleed fade + 3 shelves)
 * [x] Smooth vertical swipe-up gesture (plus tap handle) revealing Infinite Collage wall
 * [x] Zero-text 2-column staggered masonry collage of all clips w/ live active dot + tap-to-play
 * [x] Floating bottom search/folders/settings capsule switching cleanly to Folders & Playlists (with delete)
 * [x] Respect horizontal pager swipes & inner ScrollView scrolling cleanly (no mistouches)
 * [x] Swipe-down from top of Collage (or tap grabber) smoothly collapses back to Hero Poster Deck
 */
package app.aspect.local;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;

public final class LibraryPage extends FrameLayout {
    public interface Callbacks {
        void onPlayClip(Clip clip);
        void onPlayAllVertical();
        void onPlayAllHorizontal();
        void onPlayFolder(String folderName);
        void onPlayPlaylist(String playlistId);
        void onCreatePlaylist();
        void onDeletePlaylist(String playlistId);
        void onOpenSettings();
    }

    private final Callbacks cb;
    private final ExecutorService io;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final float density;
    private final int touchSlop;

    private final FrameLayout heroLayer;
    private final LinearLayout collageLayer;
    private final LinearLayout grabWrap;
    private final View grabBar;
    private final TextView sheetHint;
    private final ScrollView collageScroll;
    private final LinearLayout collageBody;
    private final LinearLayout searchCapsule;
    private final ImageView searchIcon;
    private final EditText searchInput;
    private final ImageView foldersToggleBtn;
    private final ImageView settingsCapsuleBtn;

    private boolean collageOpen = false;
    private boolean showOrganize = false;
    private int tabFilter = 0;
    private String searchQuery = "";

    private boolean draggingSheet = false;
    private float downX = 0f, downY = 0f, startTy = 0f;
    private int topInset = 0, bottomInset = 0;

    private List<Clip> lastAllClips = new ArrayList<>();
    private List<FeedStore.FolderEntry> lastFolders = new ArrayList<>();
    private List<FeedStore.Playlist> lastPlaylists = new ArrayList<>();
    private java.util.Map<String, Long> lastResumeMap = new java.util.LinkedHashMap<>();
    private int lastMode = FeedStore.MODE_ALL;
    private String lastActiveFolder = "";
    private String lastActivePlaylistId = "";
    private String activeClipKey = "";
    private int glassLevel = FeedStore.GLASS_BALANCED;
    private int theme = FeedStore.THEME_EDITORIAL_LIGHT;
    private int motionMode = FeedStore.MOTION_FLUID;

    public LibraryPage(Context ctx, ExecutorService io, Callbacks cb) {
        super(ctx);
        this.io = io;
        this.cb = cb;
        this.density = ctx.getResources().getDisplayMetrics().density;
        this.touchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop();
        setClickable(true);

        // Layer 1: Hero Poster Deck (visible by default)
        heroLayer = new FrameLayout(ctx);
        addView(heroLayer, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // Layer 2: Infinite Collage + Folders/Playlists sheet (slides up over Hero)
        collageLayer = new LinearLayout(ctx);
        collageLayer.setOrientation(LinearLayout.VERTICAL);
        collageLayer.setClickable(true);
        collageLayer.setElevation(dp(10));

        grabWrap = new LinearLayout(ctx);
        grabWrap.setOrientation(LinearLayout.VERTICAL);
        grabWrap.setGravity(Gravity.CENTER_HORIZONTAL);
        grabWrap.setPadding(dp(16), dp(10), dp(16), dp(8));
        grabWrap.setOnClickListener(v -> setCollageOpen(false, true));
        grabBar = new View(ctx);
        grabWrap.addView(grabBar, new LinearLayout.LayoutParams(dp(40), dp(4)));
        sheetHint = new TextView(ctx);
        sheetHint.setTextSize(11f);
        sheetHint.setGravity(Gravity.CENTER);
        sheetHint.setPadding(0, dp(6), 0, 0);
        grabWrap.addView(sheetHint);
        collageLayer.addView(grabWrap);

        FrameLayout contentWrap = new FrameLayout(ctx);
        collageScroll = new ScrollView(ctx);
        collageScroll.setVerticalScrollBarEnabled(false);
        collageBody = new LinearLayout(ctx);
        collageBody.setOrientation(LinearLayout.VERTICAL);
        collageBody.setPadding(dp(8), dp(2), dp(8), dp(148));
        collageScroll.addView(collageBody);
        contentWrap.addView(collageScroll, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // Floating bottom search/folders/settings capsule (Img 3 exact)
        searchCapsule = new LinearLayout(ctx);
        searchCapsule.setOrientation(LinearLayout.HORIZONTAL);
        searchCapsule.setGravity(Gravity.CENTER_VERTICAL);
        searchCapsule.setPadding(dp(14), dp(4), dp(6), dp(4));
        searchCapsule.setElevation(dp(8));

        searchIcon = new ImageView(ctx);
        IgIcons.hideDecorative(searchIcon);
        searchCapsule.addView(searchIcon, new LinearLayout.LayoutParams(dp(16), dp(16)));

        searchInput = new EditText(ctx);
        searchInput.setBackground(null);
        searchInput.setHint("Find clip or folder");
        searchInput.setTextSize(13f);
        searchInput.setSingleLine(true);
        searchInput.setPadding(dp(10), dp(8), dp(6), dp(8));
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                String next = s == null ? "" : s.toString().trim();
                if (!next.equals(searchQuery)) {
                    searchQuery = next;
                    rebuildCollageContent();
                }
            }
        });
        searchCapsule.addView(searchInput, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        foldersToggleBtn = new ImageView(ctx);
        foldersToggleBtn.setContentDescription("Folders and playlists");
        foldersToggleBtn.setPadding(dp(9), dp(9), dp(9), dp(9));
        foldersToggleBtn.setOnClickListener(v -> {
            showOrganize = !showOrganize;
            styleCapsule();
            rebuildCollageContent();
            collageScroll.scrollTo(0, 0);
        });
        LiquidGlass.attachSpringPress(foldersToggleBtn, () -> Spring.forMotion(motionMode));
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(dp(36), dp(36));
        fLp.rightMargin = dp(5);
        searchCapsule.addView(foldersToggleBtn, fLp);

        settingsCapsuleBtn = new ImageView(ctx);
        settingsCapsuleBtn.setContentDescription("Back to hero deck");
        settingsCapsuleBtn.setPadding(dp(9), dp(9), dp(9), dp(9));
        settingsCapsuleBtn.setOnClickListener(v -> setCollageOpen(false, true));
        LiquidGlass.attachSpringPress(settingsCapsuleBtn, () -> Spring.forMotion(motionMode));
        searchCapsule.addView(settingsCapsuleBtn, new LinearLayout.LayoutParams(dp(36), dp(36)));

        LayoutParams capLp = new LayoutParams(LayoutParams.MATCH_PARENT, dp(48), Gravity.BOTTOM);
        capLp.leftMargin = dp(14);
        capLp.rightMargin = dp(14);
        capLp.bottomMargin = dp(76);
        contentWrap.addView(searchCapsule, capLp);

        collageLayer.addView(contentWrap, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, 0, 1f));
        addView(collageLayer, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        post(() -> collageLayer.setTranslationY(collageOpen ? 0f : Math.max(1f, getHeight())));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (h > 0 && !draggingSheet) {
            collageLayer.setTranslationY(collageOpen ? 0f : h);
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        int h = getHeight();
        if (h <= 0) return false;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                startTy = collageLayer.getTranslationY();
                draggingSheet = false;
                break;
            case MotionEvent.ACTION_MOVE: {
                float dx = ev.getX() - downX;
                float dy = ev.getY() - downY;
                if (Math.abs(dy) > touchSlop && Math.abs(dy) > Math.abs(dx) * 1.25f) {
                    boolean canOpen = !collageOpen && dy < 0f;
                    boolean canClose = collageOpen && dy > 0f && collageScroll.getScrollY() <= 0;
                    if (canOpen || canClose) {
                        draggingSheet = true;
                        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                        return true;
                    }
                }
                break;
            }
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        int h = Math.max(1, getHeight());
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                if (draggingSheet) {
                    float dy = ev.getY() - downY;
                    float ty = Math.max(0f, Math.min(h, startTy + dy));
                    collageLayer.setTranslationY(ty);
                    heroLayer.setScaleX(0.95f + 0.05f * (ty / h));
                    heroLayer.setScaleY(0.95f + 0.05f * (ty / h));
                    return true;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (draggingSheet) {
                    draggingSheet = false;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                    float ty = collageLayer.getTranslationY();
                    float dy = ev.getY() - downY;
                    boolean open;
                    if (!collageOpen) open = (ty < h * 0.80f || dy < -dp(64));
                    else open = (ty < h * 0.22f && dy < dp(64));
                    setCollageOpen(open, true);
                    return true;
                }
                break;
        }
        return super.onTouchEvent(ev);
    }

    public void setCollageOpen(boolean open, boolean animated) {
        this.collageOpen = open;
        float h = Math.max(1f, getHeight());
        float targetY = open ? 0f : h;
        float targetScale = open ? 0.95f : 1f;
        collageLayer.animate().cancel();
        heroLayer.animate().cancel();
        if (!animated || motionMode == FeedStore.MOTION_REDUCED) {
            collageLayer.setTranslationY(targetY);
            heroLayer.setScaleX(targetScale);
            heroLayer.setScaleY(targetScale);
        } else {
            long dur = motionMode == FeedStore.MOTION_SNAPPY ? 180L : 260L;
            DecelerateInterpolator interp = new DecelerateInterpolator(1.6f);
            collageLayer.animate().translationY(targetY).setDuration(dur).setInterpolator(interp).start();
            heroLayer.animate().scaleX(targetScale).scaleY(targetScale).setDuration(dur).setInterpolator(interp).start();
        }
    }

    public boolean isCollageOpen() { return collageOpen; }

    public void setInsets(int topInset, int bottomInset) {
        this.topInset = topInset;
        this.bottomInset = bottomInset;
        grabWrap.setPadding(dp(16), topInset + dp(10), dp(16), dp(8));
        collageBody.setPadding(dp(8), dp(2), dp(8), bottomInset + dp(148));
        LayoutParams capLp = (LayoutParams) searchCapsule.getLayoutParams();
        capLp.bottomMargin = bottomInset + dp(76);
        searchCapsule.setLayoutParams(capLp);
    }

    public void setActiveClipKey(String key) {
        this.activeClipKey = key == null ? "" : key;
    }

    public void setResumeMap(java.util.Map<String, Long> map) {
        this.lastResumeMap = map == null ? new java.util.LinkedHashMap<>() : map;
    }

    public void render(List<Clip> allClips, List<FeedStore.FolderEntry> folders,
                       List<FeedStore.Playlist> playlists, int mode,
                       String activeFolder, String activePlaylistId,
                       int glassLevel, int theme, int motionMode) {
        this.lastAllClips = allClips == null ? new ArrayList<>() : allClips;
        this.lastFolders = folders == null ? new ArrayList<>() : folders;
        this.lastPlaylists = playlists == null ? new ArrayList<>() : playlists;
        this.lastMode = mode;
        this.lastActiveFolder = activeFolder == null ? "" : activeFolder;
        this.lastActivePlaylistId = activePlaylistId == null ? "" : activePlaylistId;
        this.glassLevel = glassLevel;
        this.theme = theme;
        this.motionMode = motionMode;

        boolean light = FeedStore.isLightTheme(theme);
        setBackground(LiquidGlass.ambientWallpaper(theme, glassLevel));

        GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setColor(light ? 0xFFF8F7F4 : 0xFF090B10);
        sheetBg.setCornerRadii(new float[]{dp(26), dp(26), dp(26), dp(26), 0, 0, 0, 0});
        collageLayer.setBackground(sheetBg);

        GradientDrawable gb = new GradientDrawable();
        gb.setColor(light ? 0x441C1917 : 0x44FFFFFF);
        gb.setCornerRadius(dp(99));
        grabBar.setBackground(gb);
        sheetHint.setTextColor(IgIcons.textSecondary(theme));

        styleCapsule();
        rebuildHero();
        rebuildCollageContent();
    }

    private void styleCapsule() {
        boolean light = FeedStore.isLightTheme(theme);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(light ? 0xF2FFFFFF : 0xE6141923);
        bg.setCornerRadius(dp(999));
        bg.setStroke(Math.max(1, dp(1)), light ? 0x1F1C1917 : 0x30E5DFD3);
        searchCapsule.setBackground(bg);

        int tp = IgIcons.textPrimary(theme);
        int ts = IgIcons.textSecondary(theme);
        searchIcon.setImageDrawable(IgIcons.of(IgIcons.Kind.SEARCH, ts, 2.0f, density));
        searchInput.setTextColor(tp);
        searchInput.setHintTextColor(ts);

        GradientDrawable fBg = new GradientDrawable();
        fBg.setShape(GradientDrawable.OVAL);
        fBg.setColor(showOrganize ? IgIcons.accentFill(theme) : (light ? 0xFFECEAE4 : 0x24FFFFFF));
        foldersToggleBtn.setBackground(fBg);
        foldersToggleBtn.setImageDrawable(IgIcons.of(IgIcons.Kind.FOLDER,
                showOrganize ? IgIcons.accentOnFill(theme) : tp, 1.85f, density));

        GradientDrawable sBg = new GradientDrawable();
        sBg.setShape(GradientDrawable.OVAL);
        sBg.setColor(light ? 0xFF1C1917 : 0xFFF4F1EA);
        settingsCapsuleBtn.setBackground(sBg);
        settingsCapsuleBtn.setImageDrawable(IgIcons.of(IgIcons.Kind.CHEVRON_DOWN,
                light ? 0xFFF8F7F4 : 0xFF090B10, 2.0f, density));

        sheetHint.setText(showOrganize ? "Folders & Playlists · Pull down for Hero" : "All clips · Pull down for Hero");
    }

    private Clip pickHeroClip() {
        if (!activeClipKey.isEmpty()) {
            for (Clip c : lastAllClips) if (activeClipKey.equals(c.key)) return c;
        }
        List<Clip> verts = FeedStore.filterByOrientation(lastAllClips, FeedStore.ORIENT_VERTICAL);
        if (!verts.isEmpty()) return verts.get(0);
        return lastAllClips.isEmpty() ? null : lastAllClips.get(0);
    }

    private void rebuildHero() {
        heroLayer.removeAllViews();
        Context ctx = getContext();
        Clip heroClip = pickHeroClip();
        boolean light = FeedStore.isLightTheme(theme);
        int tp = IgIcons.textPrimary(theme);
        int ts = IgIcons.textSecondary(theme);

        if (!light) {
            // Cinema Vault exact replica (Img 7): Full-bleed atmospheric poster fade into seamless #090B10 obsidian
            heroLayer.setBackgroundColor(0xFF090B10);
            if (heroClip != null) {
                ImageView bg = new ImageView(ctx);
                bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
                bindThumb(bg, heroClip, 480);
                heroLayer.addView(bg, new LayoutParams(LayoutParams.MATCH_PARENT, dp(480), Gravity.TOP));
            }
            View fade = new View(ctx);
            fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x99090B10, 0x18090B10, 0xD8090B10, 0xFF090B10}));
            heroLayer.addView(fade, new LayoutParams(LayoutParams.MATCH_PARENT, dp(480), Gravity.TOP));

            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(16), topInset + dp(12), dp(16), bottomInset + dp(86));

            LinearLayout topRow = new LinearLayout(ctx);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);
            topRow.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));
            TextView libTitle = new TextView(ctx);
            libTitle.setText("Library");
            libTitle.setTextColor(0xFFF4F1EA);
            libTitle.setTextSize(17f);
            libTitle.setTypeface(IgIcons.titleTypeface(theme));
            topRow.addView(libTitle);
            topRow.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));
            col.addView(topRow);

            col.addView(new View(ctx), new LinearLayout.LayoutParams(1, 0, 1f));

            TextView eyebrow = new TextView(ctx);
            String spec = heroClip != null ? (heroClip.specBadge() + " · " + heroClip.codecLabel() + " · Cinema Vault") : "Cinema Vault";
            eyebrow.setText(spec);
            eyebrow.setTextColor(0xFFDFD5C0);
            eyebrow.setTextSize(12f);
            eyebrow.setGravity(Gravity.CENTER);
            eyebrow.setPadding(0, 0, 0, dp(6));
            col.addView(eyebrow);

            TextView hTitle = new TextView(ctx);
            hTitle.setText(heroClip != null ? heroClip.cleanCaption() : "No videos yet");
            hTitle.setTextColor(0xFFF4F1EA);
            hTitle.setTextSize(26f);
            hTitle.setGravity(Gravity.CENTER);
            hTitle.setSingleLine(true);
            hTitle.setEllipsize(TextUtils.TruncateAt.END);
            hTitle.setTypeface(IgIcons.titleTypeface(theme));
            hTitle.setPadding(dp(12), 0, dp(12), dp(14));
            col.addView(hTitle);

            LinearLayout ctaRow = new LinearLayout(ctx);
            ctaRow.setOrientation(LinearLayout.HORIZONTAL);
            ctaRow.setGravity(Gravity.CENTER);
            ctaRow.addView(heroCta(ctx, "Play", true, () -> {
                if (heroClip != null) cb.onPlayClip(heroClip);
                else cb.onPlayAllVertical();
            }));
            View gap = new View(ctx);
            ctaRow.addView(gap, new LinearLayout.LayoutParams(dp(10), 1));
            ctaRow.addView(heroCta(ctx, "Queue", false, () -> {
                showOrganize = true;
                styleCapsule();
                rebuildCollageContent();
                setCollageOpen(true, true);
            }));
            col.addView(ctaRow);

            // 3 portrait shelf cards (Samples / Horizontal / Favorites or Playlists)
            LinearLayout shelf = new LinearLayout(ctx);
            shelf.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams shLp = new LinearLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            shLp.topMargin = dp(24);
            List<Clip> verts = FeedStore.filterByOrientation(lastAllClips, FeedStore.ORIENT_VERTICAL);
            List<Clip> horiz = FeedStore.filterByOrientation(lastAllClips, FeedStore.ORIENT_HORIZONTAL);
            Clip favThumb = !lastPlaylists.isEmpty() ? findFirstClipInPlaylist(lastPlaylists.get(0)) : (lastAllClips.size() > 1 ? lastAllClips.get(1) : heroClip);
            shelf.addView(posterShelfCard(ctx, verts.isEmpty() ? heroClip : verts.get(0),
                    "Shorts", verts.size() + " clips", cb::onPlayAllVertical), weightedLp(0));
            shelf.addView(posterShelfCard(ctx, horiz.isEmpty() ? heroClip : horiz.get(0),
                    "Wide", horiz.size() + " clips", cb::onPlayAllHorizontal), weightedLp(dp(10)));
            String pLabel = !lastPlaylists.isEmpty() ? lastPlaylists.get(0).name : "Playlists";
            String pSub = !lastPlaylists.isEmpty() ? lastPlaylists.get(0).clipKeys.size() + " items" : "+ Create";
            shelf.addView(posterShelfCard(ctx, favThumb, pLabel, pSub, () -> {
                if (!lastPlaylists.isEmpty()) cb.onPlayPlaylist(lastPlaylists.get(0).id);
                else cb.onCreatePlaylist();
            }), weightedLp(dp(10)));
            col.addView(shelf, shLp);

            col.addView(pullUpHint(ctx, false));
            heroLayer.addView(col, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            return;
        }

        // Editorial Light exact replica (Img 2 + Img 6): Alabaster paper, serif Library, stacked rounded poster card
        heroLayer.setBackgroundColor(0xFFF8F7F4);
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(18), topInset + dp(10), dp(18), bottomInset + dp(86));

        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(ctx);
        title.setText("Library");
        title.setTextColor(tp);
        title.setTextSize(28f);
        title.setTypeface(IgIcons.titleTypeface(theme));
        hdr.addView(title, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        TextView addPl = new TextView(ctx);
        addPl.setText("+ Playlist");
        addPl.setTextColor(0xFFFFFFFF);
        addPl.setTextSize(12.5f);
        addPl.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        addPl.setGravity(Gravity.CENTER);
        addPl.setPadding(dp(16), dp(9), dp(16), dp(9));
        addPl.setBackground(LiquidGlass.accentPill(theme, 999, density));
        addPl.setOnClickListener(v -> cb.onCreatePlaylist());
        LiquidGlass.attachSpringPress(addPl, () -> Spring.forMotion(motionMode));
        hdr.addView(addPl);
        col.addView(hdr);

        // Stacked poster deck
        FrameLayout deckBox = new FrameLayout(ctx);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f);
        dLp.topMargin = dp(14);
        dLp.bottomMargin = dp(12);

        Clip peekClip = lastAllClips.size() > 1 ? lastAllClips.get(1) : heroClip;
        if (peekClip != null) {
            FrameLayout peek = roundedPhotoFrame(ctx, dp(24), peekClip, 360);
            peek.setAlpha(0.45f);
            peek.setRotation(3.5f);
            LayoutParams pLp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
            pLp.setMargins(dp(16), dp(10), dp(4), dp(4));
            deckBox.addView(peek, pLp);
        }

        FrameLayout front = roundedPhotoFrame(ctx, dp(24), heroClip, 480);
        front.setElevation(dp(12));
        View scrim = new View(ctx);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0x00000000, 0xCC1C1917}));
        front.addView(scrim, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        LinearLayout info = new LinearLayout(ctx);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(20), dp(16), dp(20), dp(22));
        TextView ey = new TextView(ctx);
        ey.setText(heroClip != null ? ("Continue · " + heroClip.sourceName + " · " + heroClip.specBadge()) : "Samples ready");
        ey.setTextColor(0xFFFDE68A);
        ey.setTextSize(11.5f);
        ey.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        info.addView(ey);

        TextView ht = new TextView(ctx);
        ht.setText(heroClip != null ? heroClip.cleanCaption() : "Add videos to begin");
        ht.setTextColor(0xFFF8F7F4);
        ht.setTextSize(28f);
        ht.setMaxLines(2);
        ht.setEllipsize(TextUtils.TruncateAt.END);
        ht.setTypeface(IgIcons.titleTypeface(theme));
        ht.setPadding(0, dp(3), 0, dp(14));
        info.addView(ht);

        LinearLayout ctaRow = new LinearLayout(ctx);
        ctaRow.setOrientation(LinearLayout.HORIZONTAL);
        ctaRow.addView(heroCtaLight(ctx, "Play", true, () -> {
            if (heroClip != null) cb.onPlayClip(heroClip);
            else cb.onPlayAllVertical();
        }));
        View gap = new View(ctx);
        ctaRow.addView(gap, new LinearLayout.LayoutParams(dp(10), 1));
        ctaRow.addView(heroCtaLight(ctx, "Queue", false, () -> {
            showOrganize = true;
            styleCapsule();
            rebuildCollageContent();
            setCollageOpen(true, true);
        }));
        info.addView(ctaRow);

        front.addView(info, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        front.setOnClickListener(v -> {
            if (heroClip != null) cb.onPlayClip(heroClip);
        });
        LayoutParams fLp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
        fLp.setMargins(0, 0, dp(10), 0);
        deckBox.addView(front, fLp);
        col.addView(deckBox, dLp);

        col.addView(pullUpHint(ctx, true));
        heroLayer.addView(col, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    private View pullUpHint(Context ctx, boolean light) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setPadding(dp(12), dp(12), dp(12), dp(6));
        row.setOnClickListener(v -> {
            showOrganize = false;
            styleCapsule();
            rebuildCollageContent();
            setCollageOpen(true, true);
        });
        TextView tv = new TextView(ctx);
        tv.setText("Swipe up for all clips  (" + lastAllClips.size() + ")");
        tv.setTextColor(light ? 0xFF57534E : 0xFFA7ACB8);
        tv.setTextSize(12f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        row.addView(tv);
        return row;
    }

    private TextView heroCta(Context ctx, String label, boolean primary, Runnable onClick) {
        TextView tv = new TextView(ctx);
        tv.setText(primary ? "▶  " + label : label);
        tv.setTextSize(13.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setGravity(Gravity.CENTER);
        tv.setMinimumHeight(dp(44));
        tv.setPadding(dp(primary ? 24 : 20), dp(10), dp(primary ? 24 : 20), dp(10));
        if (primary) {
            GradientDrawable gd = new GradientDrawable();
            gd.setColor(0xFFF4F1EA);
            gd.setCornerRadius(dp(999));
            tv.setBackground(gd);
            tv.setTextColor(0xFF090B10);
        } else {
            tv.setBackground(LiquidGlass.glassPill(glassLevel, 999, density, theme));
            tv.setTextColor(0xFFF4F1EA);
        }
        tv.setOnClickListener(v -> onClick.run());
        LiquidGlass.attachSpringPress(tv, () -> Spring.forMotion(motionMode));
        return tv;
    }

    private TextView heroCtaLight(Context ctx, String label, boolean primary, Runnable onClick) {
        TextView tv = new TextView(ctx);
        tv.setText(primary ? "▶  " + label : label);
        tv.setTextSize(13.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setGravity(Gravity.CENTER);
        tv.setMinimumHeight(dp(44));
        tv.setPadding(dp(primary ? 22 : 18), dp(10), dp(primary ? 22 : 18), dp(10));
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(999));
        if (primary) {
            gd.setColor(0xFFF8F7F4);
            tv.setTextColor(0xFF1C1917);
        } else {
            gd.setColor(0x38FFFFFF);
            gd.setStroke(dp(1), 0x55FFFFFF);
            tv.setTextColor(0xFFFFFFFF);
        }
        tv.setBackground(gd);
        tv.setOnClickListener(v -> onClick.run());
        LiquidGlass.attachSpringPress(tv, () -> Spring.forMotion(motionMode));
        return tv;
    }

    private LinearLayout.LayoutParams weightedLp(int leftMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = leftMargin;
        return lp;
    }

    private View posterShelfCard(Context ctx, Clip thumb, String title, String sub, Runnable onClick) {
        LinearLayout c = new LinearLayout(ctx);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setOnClickListener(v -> onClick.run());
        LiquidGlass.attachSpringPress(c, () -> Spring.forMotion(motionMode));
        FrameLayout box = roundedPhotoFrame(ctx, dp(12), thumb, 280);
        c.addView(box, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(136)));
        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(0xFFF4F1EA);
        t.setTextSize(12.5f);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setPadding(dp(2), dp(6), 0, 0);
        c.addView(t);
        TextView s = new TextView(ctx);
        s.setText(sub);
        s.setTextColor(0xFFA7ACB8);
        s.setTextSize(10.5f);
        s.setPadding(dp(2), dp(1), 0, 0);
        c.addView(s);
        return c;
    }

    private void rebuildCollageContent() {
        collageBody.removeAllViews();
        Context ctx = getContext();
        String q = searchQuery.toLowerCase(Locale.US);

        if (showOrganize) {
            collageBody.setPadding(dp(14), dp(4), dp(14), bottomInset + dp(148));
            renderOrganize(ctx, q);
            return;
        }
        collageBody.setPadding(dp(6), dp(2), dp(6), bottomInset + dp(148));

        // Continue Watching horizontal rail when per-video resume history exists
        if (q.isEmpty()) {
            List<Clip> cw = FeedStore.continueWatching(lastAllClips, lastResumeMap, 6);
            if (!cw.isEmpty()) {
                TextView cwh = new TextView(ctx);
                cwh.setText("Continue watching");
                cwh.setTextColor(IgIcons.textSecondary(theme));
                cwh.setTextSize(11.5f);
                cwh.setTypeface(IgIcons.titleTypeface(theme));
                cwh.setPadding(dp(6), dp(2), dp(6), dp(6));
                collageBody.addView(cwh);

                HorizontalScrollView hs = new HorizontalScrollView(ctx);
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(dp(4), 0, dp(4), dp(10));
                for (Clip c : cw) {
                    LinearLayout item = new LinearLayout(ctx);
                    item.setOrientation(LinearLayout.VERTICAL);
                    item.setOnClickListener(v -> cb.onPlayClip(c));
                    FrameLayout th = roundedPhotoFrame(ctx, dp(10), c, 240);
                    long pos = lastResumeMap.containsKey(c.key) ? lastResumeMap.get(c.key) : 0L;
                    float frac = c.durationMs > 0L ? Math.max(0.05f, Math.min(1f, (float) pos / c.durationMs)) : 0f;
                    View pTrack = new View(ctx);
                    pTrack.setBackgroundColor(0x66000000);
                    th.addView(pTrack, new LayoutParams(LayoutParams.MATCH_PARENT, dp(3), Gravity.BOTTOM));
                    View pFill = new View(ctx);
                    pFill.setBackgroundColor(FeedStore.isLightTheme(theme) ? 0xFFE60023 : 0xFFF4F1EA);
                    th.addView(pFill, new LayoutParams(Math.round(dp(132) * frac), dp(3), Gravity.BOTTOM | Gravity.START));
                    item.addView(th, new LinearLayout.LayoutParams(dp(132), dp(74)));
                    TextView cl = new TextView(ctx);
                    cl.setText(c.cleanCaption());
                    cl.setTextColor(IgIcons.textPrimary(theme));
                    cl.setTextSize(11f);
                    cl.setSingleLine(true);
                    cl.setEllipsize(TextUtils.TruncateAt.END);
                    cl.setPadding(dp(2), dp(3), dp(2), 0);
                    item.addView(cl, new LinearLayout.LayoutParams(dp(132), LayoutParams.WRAP_CONTENT));
                    LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
                    ilp.rightMargin = dp(8);
                    row.addView(item, ilp);
                }
                hs.addView(row);
                collageBody.addView(hs);
            }
        }

        // Zero-text Infinite Collage wall (Img 3 exact!)
        List<Clip> filtered = new ArrayList<>();
        for (Clip c : lastAllClips) {
            if (q.isEmpty() || c.cleanCaption().toLowerCase(Locale.US).contains(q)
                    || c.sourceName.toLowerCase(Locale.US).contains(q)) {
                filtered.add(c);
            }
        }
        if (filtered.isEmpty()) {
            TextView emp = new TextView(ctx);
            emp.setText(q.isEmpty() ? "No clips yet. Open Settings to add folders." : "No matching clips for \"" + searchQuery + "\"");
            emp.setTextColor(IgIcons.textSecondary(theme));
            emp.setTextSize(13.5f);
            emp.setGravity(Gravity.CENTER);
            emp.setPadding(dp(24), dp(48), dp(24), dp(48));
            collageBody.addView(emp);
            return;
        }

        LinearLayout cols = new LinearLayout(ctx);
        cols.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout left = new LinearLayout(ctx);
        left.setOrientation(LinearLayout.VERTICAL);
        LinearLayout right = new LinearLayout(ctx);
        right.setOrientation(LinearLayout.VERTICAL);
        int leftH = 0, rightH = 0;

        for (Clip c : filtered) {
            boolean isVert = c.displayHeight() >= c.displayWidth();
            int hDp = isVert ? 228 : 124;
            FrameLayout tile = roundedPhotoFrame(ctx, dp(12), c, 320);
            tile.setContentDescription(c.cleanCaption());
            tile.setOnClickListener(v -> cb.onPlayClip(c));
            LiquidGlass.attachSpringPress(tile, () -> Spring.forMotion(motionMode));
            if (c.key.equals(activeClipKey)) {
                View dot = new View(ctx);
                GradientDrawable dd = new GradientDrawable();
                dd.setShape(GradientDrawable.OVAL);
                dd.setColor(0xFFE60023);
                dd.setStroke(dp(2), 0xFFFFFFFF);
                dot.setBackground(dd);
                LayoutParams dlp = new LayoutParams(dp(11), dp(11), Gravity.TOP | Gravity.START);
                dlp.setMargins(dp(8), dp(8), 0, 0);
                tile.addView(dot, dlp);
            }
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(hDp));
            tlp.bottomMargin = dp(6);
            if (leftH <= rightH) { left.addView(tile, tlp); leftH += hDp; }
            else { right.addView(tile, tlp); rightH += hDp; }
        }
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        llp.rightMargin = dp(3);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        rlp.leftMargin = dp(3);
        cols.addView(left, llp);
        cols.addView(right, rlp);
        collageBody.addView(cols);
    }

    private void renderOrganize(Context ctx, String q) {
        int tp = IgIcons.textPrimary(theme);
        int ts = IgIcons.textSecondary(theme);

        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(dp(2), dp(4), dp(2), dp(10));
        TextView t = new TextView(ctx);
        t.setText("Folders & Playlists");
        t.setTextColor(tp);
        t.setTextSize(22f);
        t.setTypeface(IgIcons.titleTypeface(theme));
        hdr.addView(t, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        TextView np = new TextView(ctx);
        np.setText("+ Playlist");
        np.setTextColor(IgIcons.accentOnFill(theme));
        np.setTextSize(12f);
        np.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        np.setPadding(dp(14), dp(8), dp(14), dp(8));
        np.setBackground(LiquidGlass.accentPill(theme, 999, density));
        np.setOnClickListener(v -> cb.onCreatePlaylist());
        hdr.addView(np);
        collageBody.addView(hdr);

        HorizontalScrollView tabs = new HorizontalScrollView(ctx);
        tabs.setHorizontalScrollBarEnabled(false);
        LinearLayout tabRow = new LinearLayout(ctx);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabRow.setPadding(0, 0, 0, dp(10));
        String[] tabNames = {"All", "Folders (" + lastFolders.size() + ")", "Playlists (" + lastPlaylists.size() + ")"};
        for (int i = 0; i < tabNames.length; i++) {
            final int ti = i;
            boolean active = tabFilter == i;
            TextView chip = new TextView(ctx);
            chip.setText(tabNames[i]);
            chip.setTextSize(12f);
            chip.setPadding(dp(14), dp(8), dp(14), dp(8));
            chip.setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));
            chip.setTextColor(active ? IgIcons.accentOnFill(theme) : tp);
            chip.setBackground(active
                    ? LiquidGlass.accentPill(theme, 999, density)
                    : LiquidGlass.glassPill(glassLevel, 999, density, theme));
            chip.setOnClickListener(v -> { tabFilter = ti; rebuildCollageContent(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(8);
            tabRow.addView(chip, lp);
        }
        tabs.addView(tabRow);
        collageBody.addView(tabs);

        if (tabFilter == 0 || tabFilter == 1) {
            section(ctx, "Folders");
            for (FeedStore.FolderEntry f : lastFolders) {
                if (!q.isEmpty() && !f.name.toLowerCase(Locale.US).contains(q)) continue;
                Clip thumb = null;
                int vc = 0, hc = 0;
                for (Clip c : lastAllClips) {
                    if (f.name.equals(c.sourceName)) {
                        if (thumb == null) thumb = c;
                        if (c.displayHeight() >= c.displayWidth()) vc++; else hc++;
                    }
                }
                String sub = (vc > 0 && hc > 0) ? (vc + " vertical · " + hc + " wide")
                        : (hc > 0 ? hc + " wide 16:9" : vc + " vertical");
                boolean active = lastMode == FeedStore.MODE_FOLDER && f.name.equals(lastActiveFolder);
                collageBody.addView(mediaCard(ctx, thumb, f.name, sub, IgIcons.Kind.FOLDER,
                        active, null, () -> cb.onPlayFolder(f.name)));
            }
        }
        if (tabFilter == 0 || tabFilter == 2) {
            section(ctx, "Playlists");
            for (FeedStore.Playlist p : lastPlaylists) {
                if (!q.isEmpty() && !p.name.toLowerCase(Locale.US).contains(q)) continue;
                Clip thumb = findFirstClipInPlaylist(p);
                boolean active = lastMode == FeedStore.MODE_PLAYLIST && p.id.equals(lastActivePlaylistId);
                String meta = p.clipKeys.size() + (p.clipKeys.size() == 1 ? " video" : " videos");
                collageBody.addView(mediaCard(ctx, thumb, p.name, meta, IgIcons.Kind.PLAYLIST,
                        active, () -> cb.onDeletePlaylist(p.id), () -> cb.onPlayPlaylist(p.id)));
            }
            if (lastPlaylists.isEmpty()) {
                TextView empty = new TextView(ctx);
                empty.setText("No playlists yet. Tap + Playlist above.");
                empty.setTextColor(ts);
                empty.setTextSize(13f);
                empty.setPadding(dp(6), dp(8), dp(6), dp(8));
                collageBody.addView(empty);
            }
        }
    }

    private Clip findFirstClipInPlaylist(FeedStore.Playlist p) {
        if (p == null) return null;
        for (Clip c : lastAllClips) if (p.clipKeys.contains(c.key)) return c;
        return null;
    }

    private FrameLayout roundedPhotoFrame(Context ctx, int radiusPx, Clip clip, int reqSize) {
        FrameLayout box = new FrameLayout(ctx);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(FeedStore.isLightTheme(theme) ? 0xFFE7E5E4 : 0xFF171B24);
        bg.setCornerRadius(radiusPx);
        box.setBackground(bg);
        box.setClipToOutline(true);
        box.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
            }
        });
        if (clip != null) {
            ImageView iv = new ImageView(ctx);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            bindThumb(iv, clip, reqSize);
            box.addView(iv, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        }
        return box;
    }

    private void bindThumb(ImageView iv, Clip clip, int reqSize) {
        iv.setTag(clip.key);
        Bitmap cached = Catalog.getCachedThumbnail(clip.key, reqSize);
        if (cached != null && !cached.isRecycled()) {
            iv.setImageBitmap(cached);
        } else {
            io.execute(() -> {
                Bitmap b = Catalog.loadThumbnail(getContext().getApplicationContext(), clip, reqSize);
                if (b != null) main.post(() -> {
                    if (clip.key.equals(iv.getTag())) iv.setImageBitmap(b);
                });
            });
        }
    }

    private View mediaCard(Context ctx, Clip thumbClip, String title, String subtitle,
                           IgIcons.Kind fallbackIcon, boolean active, Runnable onDelete, Runnable onClick) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setMinimumHeight(dp(70));
        card.setPadding(dp(10), dp(10), dp(10), dp(10));
        card.setBackground(LiquidGlass.card(glassLevel, 16, density, theme));
        card.setOnClickListener(v -> onClick.run());
        LiquidGlass.attachSpringPress(card, () -> Spring.forMotion(motionMode));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = dp(8);
        card.setLayoutParams(clp);

        FrameLayout tBox = roundedPhotoFrame(ctx, dp(10), thumbClip, 240);
        if (thumbClip == null) {
            ImageView icon = new ImageView(ctx);
            icon.setImageDrawable(IgIcons.of(fallbackIcon, IgIcons.accentText(theme), 1.9f, density));
            icon.setPadding(dp(14), dp(14), dp(14), dp(14));
            IgIcons.hideDecorative(icon);
            tBox.addView(icon, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        }
        card.addView(tBox, new LinearLayout.LayoutParams(dp(52), dp(52)));

        LinearLayout texts = new LinearLayout(ctx);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextColor(active ? IgIcons.accentText(theme) : IgIcons.textPrimary(theme));
        tv.setTextSize(15f);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setTypeface(IgIcons.titleTypeface(theme));
        texts.addView(tv);
        TextView sv = new TextView(ctx);
        sv.setText(subtitle);
        sv.setTextColor(IgIcons.textSecondary(theme));
        sv.setTextSize(12f);
        texts.addView(sv);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(12);
        card.addView(texts, tlp);

        if (onDelete != null) {
            ImageView del = new ImageView(ctx);
            del.setImageDrawable(IgIcons.of(IgIcons.Kind.TRASH, 0xFFDC2626, 1.9f, density));
            del.setContentDescription("Delete " + title);
            del.setBackground(LiquidGlass.rowRipple(999, density, theme));
            del.setPadding(dp(13), dp(13), dp(13), dp(13));
            del.setOnClickListener(v -> onDelete.run());
            LiquidGlass.attachSpringPress(del, () -> Spring.forMotion(motionMode));
            card.addView(del, new LinearLayout.LayoutParams(dp(48), dp(48)));
        } else if (active) {
            ImageView ck = new ImageView(ctx);
            ck.setImageDrawable(IgIcons.of(IgIcons.Kind.CHECK, IgIcons.accentText(theme), 2.1f, density));
            IgIcons.hideDecorative(ck);
            card.addView(ck, new LinearLayout.LayoutParams(dp(22), dp(22)));
        }
        return card;
    }

    private void section(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(IgIcons.textSecondary(theme));
        tv.setTextSize(12f);
        tv.setTypeface(IgIcons.titleTypeface(theme));
        tv.setPadding(dp(4), dp(12), dp(4), dp(6));
        collageBody.addView(tv);
    }

    private int dp(int v) { return Math.round(v * density); }
}
