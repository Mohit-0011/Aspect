/*
 * TODO Checklist — Shorts v5.0 Requirements (keep updated for clean resume):
 * [x] Save global rule in ~/.gemini/config/GEMINI.md (always add TODO checklist first)
 * [x] Rich saturated aurora gradients & higher-transparency Liquid Glass surfaces
 * [x] Strict orientation visibility (all vertical in Vertical, all horizontal in Horizontal)
 * [x] 4-pane bouncy pager: 1. Library (Playlists/Folders/All), 2. Vertical, 3. Horizontal, 4. Settings
 * [x] Display size % setting in Settings (75%..120% via attachBaseContext densityDpi scaling)
 * [x] Single active video guarantee + Background playback & PiP (ON by default for Horizontal)
 * [x] Horizontal recommendations with separators: (1) Same playlist, (2) Same folder, (3) Next folders
 * [x] YouTube gestures & keyboard shortcuts on Horizontal (double-tap -10/+10/play, long-press 2x,
 *     swipe up/down fullscreen, fullscreen brightness/volume drags, Space/K/J/L/F/M/N/P keys)
 * [x] Run CoreUnitTests, build Shorts.apk, install, verify all 4 panes + gestures + PiP + audit PNGs
 *
 * TODO v5.1 — New Themes (keep all existing features functional):
 * [x] Add THEME_CINEMA_VAULT (05 Apple TV/Infuse), THEME_VISION_GLASS (01 visionOS), THEME_EDITORIAL_LIGHT (02 Pinterest Light)
 * [x] Centralize light/dark/serif tokens in IgIcons + theme-aware LiquidGlass cards/pills/dock/scrim/wallpaper
 * [x] Update LibraryPage, SettingsPage, YouTubePage, ControlsOverlay, Sheets, and system bar appearance
 * TODO v8.0 — Editorial Light & Cinema Vault Exact Builds:
 * [x] Editorial Light (default) + Cinema Vault themes w/ compact Light/Dark toggle in Settings
 * [x] Library Hero Poster Deck swipes up smoothly into zero-text Infinite Collage + Folders/Playlists capsule
 * [x] Shorts Minimal Glass paused controls (clean translucent glass over blurred video)
 * [x] Compact Icon Pill bottom dock (4 crisp icons, active highlight circle, zero label bloat)
 * [x] Remove redundant "Shorts Wide" top header on Wide 16:9 player
 * TODO v9.0 — Tier 1 Necessary Gaps Pack (approved roadmap):
 * [x] T1-A: MediaPlaybackService foreground audio + MediaSession notification (Prev/Play-Pause/Next)
 * [x] T1-B: ACTION_VIEW video/* external Open-With intent handling (onCreate + onNewIntent)
 * [x] T1-C: Per-video resume map (LRU 100 entries) + Continue Watching rail in Library Collage
 * [x] T1-D: Persistent playback speed picker (0.5x..2.0x) on Shorts & Wide
 * [x] T1-E: Pinch-to-zoom (ScaleGestureDetector) + Fit/Cover toggle on Shorts & Wide
 * [x] T1-F: External .srt/.vtt subtitle parser/overlay + audio track switcher
 * [x] T1-G: Optional MediaStore auto-scan toggle w/ runtime permission request
 * [x] T1-H: versionCode=8/8.0, Open-Drift.cmd -> Shorts.apk, hero fade seam fix, Settings inset buffer,
 *           API 26-29 light status bar fallback, Library dock reset to Hero, Collage chevron button
 * [ ] Run CoreUnitTests, build Shorts.apk v9.0, install & verify live on emulator-5580
 */
package app.drift.local;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Rational;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import android.Manifest;
import android.content.pm.PackageManager;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int REQ_TREE = 1001;
    private static final int REQ_FILES = 1002;
    private static final int REQ_SUBTITLE = 1003;
    private static final int REQ_MEDIA_PERM = 1004;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    private FeedStore store;
    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;
    private float density;

    private List<Clip> allClips = new ArrayList<>();
    private List<Clip> verticalQueue = new ArrayList<>();
    private List<Clip> horizontalQueue = new ArrayList<>();
    private int verticalIdx = 0;
    private int horizontalIdx = 0;
    private int activePage = FeedStore.PAGE_VERTICAL;
    private int mediaPage = FeedStore.PAGE_VERTICAL;
    private long shuffleSeed = 1L;
    private boolean pausedByUser = false;
    private boolean ytFullscreen = false;
    private boolean inPipMode = false;
    private boolean enteringPip = false;
    private PlaybackStats.Snapshot latestStats;

    private FrameLayout root;
    private GlassPager pager;
    private LibraryPage libraryPage;
    private FrameLayout verticalPane;
    private VideoGlView glView;
    private ReelsDeckView deckView;
    private ControlsOverlay overlay;
    private TextView verticalSubtitleView;
    private List<SubtitleParser.Cue> activeSubtitles = new ArrayList<>();
    private String activeSubClipKey = "";
    private Uri pendingViewUri = null;
    private YouTubePage youtubePage;
    private SettingsPage settingsPage;
    private LinearLayout emptyState;
    private TextView emptyText;
    private TextView errorBanner;
    private View dockScrim;
    private LinearLayout dockBar;
    private UltraPlayer player;

    private int topInset = 0, bottomInset = 0;

    private final BroadcastReceiver noisyReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction()) && !store.isMuted()) {
                toggleMute();
            }
        }
    };

    private final AudioManager.OnAudioFocusChangeListener focusListener = change -> {
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            if (player != null) player.setMuted(true);
        } else if (change == AudioManager.AUDIOFOCUS_GAIN) {
            if (player != null && !store.isMuted()) player.setMuted(false);
        }
    };

    @Override
    protected void attachBaseContext(Context newBase) {
        try {
            SharedPreferences sp = newBase.getSharedPreferences("shorts_prefs", Context.MODE_PRIVATE);
            int pct = sp.getInt("display_scale_pct", 100);
            if (pct != 100 && pct >= 65 && pct <= 140) {
                Configuration cfg = new Configuration(newBase.getResources().getConfiguration());
                cfg.densityDpi = Math.max(120, Math.round(cfg.densityDpi * (pct / 100f)));
                super.attachBaseContext(newBase.createConfigurationContext(cfg));
                return;
            }
        } catch (Throwable ignored) {}
        super.attachBaseContext(newBase);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        density = getResources().getDisplayMetrics().density;
        store = new FeedStore(this);
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        shuffleSeed = System.currentTimeMillis();

        int launch = FeedStore.effectiveLaunchPage(store.getLaunchPage(), store.getLastPage());
        activePage = launch;
        mediaPage = launch;

        configureWindow();
        buildUi();
        setContentView(root);
        applyInsets();
        updateSystemBarsAppearance();
        assignPagerSlots();
        attachGlToPage(mediaPage);
        rebuildDock();
        pager.snapToSlot(FeedStore.slotOfPage(activePage, store.isSwapPages()), false);
        updateDockVisibility(false);
        registerNoisyReceiver();
        wireMediaServiceBridge();
        pendingViewUri = extractViewUri(getIntent());
        refreshCatalog(true);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        Uri viewUri = extractViewUri(intent);
        if (viewUri != null) handleExternalViewUri(viewUri);
    }

    private Uri extractViewUri(Intent intent) {
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction())) return null;
        return intent.getData();
    }

    private void handleExternalViewUri(Uri uri) {
        if (uri == null) return;
        io.execute(() -> {
            Clip ext = Catalog.probeExternalUri(getApplicationContext(), uri);
            if (ext == null) return;
            main.post(() -> {
                allClips.removeIf(c -> ext.key.equals(c.key));
                allClips.add(0, ext);
                playSpecificClip(ext);
                Toast.makeText(this, "Opened: " + ext.cleanCaption(), Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void wireMediaServiceBridge() {
        MediaPlaybackService.setBridge(new MediaPlaybackService.ActionBridge() {
            @Override public void onServicePlayPause() {
                main.post(() -> {
                    pausedByUser = !pausedByUser;
                    if (pausedByUser) player.pause(); else player.play();
                    youtubePage.setPlayingVisual(!pausedByUser);
                    updateMediaNotification();
                });
            }
            @Override public void onServicePrev() { main.post(() -> { advanceBy(-1); updateMediaNotification(); }); }
            @Override public void onServiceNext() { main.post(() -> { advanceBy(1); updateMediaNotification(); }); }
        });
    }

    private void updateMediaNotification() {
        Clip c = currentClip();
        if (c == null) return;
        MediaPlaybackService.startOrUpdate(this, c.cleanCaption(), c.sourceName, !pausedByUser);
    }

    private void configureWindow() {
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
        } else {
            applyLegacySystemBars(false);
        }
    }

    private void updateSystemBarsAppearance() {
        if (getWindow().peekDecorView() == null) return;
        boolean lightBars = FeedStore.isLightTheme(store.getAccentTheme())
                && activePage != FeedStore.PAGE_VERTICAL && !ytFullscreen && !inPipMode;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(lightBars ? mask : 0, mask);
            }
        } else {
            applyLegacyLightBars(lightBars);
        }
    }

    @SuppressWarnings("deprecation")
    private void applyLegacyLightBars(boolean lightBars) {
        View decor = getWindow().getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (lightBars) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        else flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        decor.setSystemUiVisibility(flags);
    }

    @SuppressWarnings("deprecation")
    private void applyLegacySystemBars(boolean hide) {
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
        if (hide) {
            flags |= View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private void setImmersiveBars(boolean hide) {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                if (hide) {
                    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    c.hide(WindowInsets.Type.systemBars());
                } else {
                    c.show(WindowInsets.Type.systemBars());
                }
            }
        } else {
            applyLegacySystemBars(hide);
        }
    }

    private void applyInsets() {
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                topInset = insets.getInsets(WindowInsets.Type.statusBars()).top;
                bottomInset = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
            } else {
                @SuppressWarnings("deprecation") int t = insets.getSystemWindowInsetTop();
                @SuppressWarnings("deprecation") int b = insets.getSystemWindowInsetBottom();
                topInset = t;
                bottomInset = b;
            }
            libraryPage.setInsets(topInset, bottomInset);
            overlay.setInsets(topInset, bottomInset);
            settingsPage.setInsets(topInset, bottomInset);
            youtubePage.setInsets(topInset, bottomInset);
            FrameLayout.LayoutParams dlp = (FrameLayout.LayoutParams) dockBar.getLayoutParams();
            dlp.bottomMargin = bottomInset + dp(14);
            dockBar.setLayoutParams(dlp);
            return insets;
        });
    }

    private Spring.Params motionParams() {
        return Spring.forMotion(store.getMotionMode());
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(IgIcons.BG_VOID);

        glView = new VideoGlView(this);
        glView.setFilter(store.getVideoFilter());
        glView.setSmooth60(store.isSmooth60());
        glView.setCoverMode(mediaPage == FeedStore.PAGE_VERTICAL ? store.isShortsCover() : store.isWideCover());

        player = new UltraPlayer(this, glView, new UltraPlayer.Listener() {
            @Override public void onFirstFrame(Clip clip) {
                deckView.hideActivePoster();
                youtubePage.hidePoster();
                errorBanner.setVisibility(View.GONE);
            }
            @Override public void onPosition(long posMs, long durMs) {
                String cue = activeSubtitles.isEmpty() ? "" : SubtitleParser.findCueText(activeSubtitles, posMs);
                if (activePage == FeedStore.PAGE_HORIZONTAL) {
                    youtubePage.updatePosition(posMs, durMs);
                    youtubePage.setSubtitleText(cue);
                } else {
                    overlay.updatePosition(posMs, durMs);
                    if (cue.isEmpty()) verticalSubtitleView.setVisibility(View.GONE);
                    else {
                        verticalSubtitleView.setText(cue);
                        verticalSubtitleView.setVisibility(View.VISIBLE);
                    }
                }
            }
            @Override public void onCompleted(Clip clip) {
                if (clip != null) store.saveClipPosition(clip.key, clip.durationMs, clip.durationMs);
                if (!store.isLoopCurrent() && activeQueue().size() > 1) advanceBy(1);
            }
            @Override public void onStats(PlaybackStats.Snapshot s) { latestStats = s; }
            @Override public void onError(Clip clip, String reason) {
                errorBanner.setText("Can't play video\n" + reason + "\nTap to retry or swipe");
                errorBanner.setVisibility(View.VISIBLE);
            }
        });
        player.setPlaybackSpeed(store.getPlaybackSpeed());

        // Pane: Library (Hero Poster Deck swiping up to Infinite Collage + Folders/Playlists)
        libraryPage = new LibraryPage(this, io, new LibraryPage.Callbacks() {
            @Override public void onPlayClip(Clip clip) { playSpecificClip(clip); }
            @Override public void onPlayAllVertical() { store.selectAll(); closeToTarget(FeedStore.PAGE_VERTICAL); }
            @Override public void onPlayAllHorizontal() { store.selectAll(); closeToTarget(FeedStore.PAGE_HORIZONTAL); }
            @Override public void onPlayFolder(String folder) {
                store.selectFolder(folder);
                closeToTarget(preferredPageForFolder(folder));
            }
            @Override public void onPlayPlaylist(String id) {
                store.selectPlaylist(id);
                closeToTarget(preferredPageForPlaylist(id));
            }
            @Override public void onCreatePlaylist() { createPlaylistPrompt(null); }
            @Override public void onDeletePlaylist(String id) {
                store.deletePlaylist(id);
                rebuildQueues(false, false);
                refreshLibrary();
                refreshSettingsPage();
            }
            @Override public void onOpenSettings() { navigateToPage(FeedStore.PAGE_SETTINGS, true); }
        });

        // Pane: Vertical center
        verticalPane = new FrameLayout(this);
        verticalPane.setBackgroundColor(IgIcons.BG_VOID);
        deckView = new ReelsDeckView(this, glView, this::motionParams, new ReelsDeckView.Callbacks() {
            @Override public boolean canSwipe(int delta) {
                return verticalQueue.size() > 1 && verticalIdx + delta >= 0 && verticalIdx + delta < verticalQueue.size();
            }
            @Override public void onSwipeCommitted(int delta) {
                if (activePage != FeedStore.PAGE_VERTICAL) return;
                int next = Math.max(0, Math.min(verticalQueue.size() - 1, verticalIdx + delta));
                if (next == verticalIdx) return;
                verticalIdx = next;
                LiquidGlass.maybeHaptic(deckView, store.isHapticsEnabled(), HapticFeedbackConstants.CLOCK_TICK);
                bindCurrent(0L);
            }
            @Override public void onCenterTap() {
                if (verticalQueue.isEmpty()) { navigateToPage(FeedStore.PAGE_LIBRARY, true); return; }
                pausedByUser = !pausedByUser;
                LiquidGlass.maybeHaptic(deckView, store.isHapticsEnabled(), HapticFeedbackConstants.KEYBOARD_TAP);
                applyPauseState();
            }
        });
        verticalPane.addView(deckView, full());

        overlay = new ControlsOverlay(this, new ControlsOverlay.Callbacks() {
            @Override public void onResumeTap() { pausedByUser = false; applyPauseState(); }
            @Override public void onPrevTap() { advanceBy(-1); }
            @Override public void onNextTap() { advanceBy(1); }
            @Override public void onFilterTap() { openFilterSheet(); }
            @Override public void onSmooth60Tap() { toggleSmooth60(); }
            @Override public void onMuteTap() { toggleMute(); }
            @Override public void onAssignPlaylistTap() { openAssignPlaylistSheet(currentClip()); }
            @Override public void onLoopTap() { toggleLoop(); }
            @Override public void onOpenSettings() { navigateToPage(FeedStore.PAGE_SETTINGS, true); }
            @Override public void onSpeedTap() { openSpeedSheet(); }
            @Override public void onToggleFit() { toggleFitCover(); }
            @Override public void onSubtitleTap() { openSubtitlePicker(); }
            @Override public void onSeek(long targetMs) {
                player.seekTo(targetMs);
                overlay.updatePosition(targetMs, currentClip() != null ? currentClip().durationMs : 0L);
            }
        });
        overlay.applyStyle(store.getGlassLevel(), store.getAccentTheme(), store.getMotionMode());
        overlay.setSpeedAndFit(store.getPlaybackSpeed(), store.isShortsCover());
        verticalPane.addView(overlay, full());

        verticalSubtitleView = new TextView(this);
        verticalSubtitleView.setTextColor(0xFFFFFFFF);
        verticalSubtitleView.setTextSize(14f);
        verticalSubtitleView.setGravity(Gravity.CENTER);
        verticalSubtitleView.setShadowLayer(dp(4), 0, dp(1), 0xEE000000);
        verticalSubtitleView.setPadding(dp(12), dp(5), dp(12), dp(5));
        verticalSubtitleView.setBackgroundColor(0x66000000);
        verticalSubtitleView.setVisibility(View.GONE);
        FrameLayout.LayoutParams vsLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        vsLp.bottomMargin = dp(180);
        vsLp.leftMargin = dp(20);
        vsLp.rightMargin = dp(20);
        verticalPane.addView(verticalSubtitleView, vsLp);

        errorBanner = new TextView(this);
        errorBanner.setTextColor(IgIcons.TEXT_PRIMARY);
        errorBanner.setTextSize(14f);
        errorBanner.setGravity(Gravity.CENTER);
        errorBanner.setPadding(dp(20), dp(14), dp(20), dp(14));
        errorBanner.setBackground(LiquidGlass.card(store.getGlassLevel(), 16, density));
        errorBanner.setVisibility(View.GONE);
        errorBanner.setOnClickListener(v -> bindCurrent(0L));
        verticalPane.addView(errorBanner, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        emptyState = new LinearLayout(this);
        emptyState.setOrientation(LinearLayout.VERTICAL);
        emptyState.setGravity(Gravity.CENTER);
        emptyState.setBackgroundColor(IgIcons.BG_VOID);
        emptyState.setVisibility(View.GONE);
        emptyText = new TextView(this);
        emptyText.setTextColor(IgIcons.TEXT_SECONDARY);
        emptyText.setTextSize(14.5f);
        emptyText.setGravity(Gravity.CENTER);
        emptyText.setPadding(dp(24), 0, dp(24), 0);
        emptyState.addView(emptyText);
        TextView emptyBtn = new TextView(this);
        emptyBtn.setText("Open Library");
        emptyBtn.setTextColor(IgIcons.accentOnFill(store.getAccentTheme()));
        emptyBtn.setTextSize(14f);
        emptyBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        emptyBtn.setMinimumHeight(dp(48));
        emptyBtn.setGravity(Gravity.CENTER);
        emptyBtn.setPadding(dp(20), dp(12), dp(20), dp(12));
        emptyBtn.setBackground(LiquidGlass.accentPill(store.getAccentTheme(), 999, density));
        emptyBtn.setOnClickListener(v -> navigateToPage(FeedStore.PAGE_LIBRARY, true));
        LinearLayout.LayoutParams ebLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ebLp.topMargin = dp(16);
        emptyState.addView(emptyBtn, ebLp);
        verticalPane.addView(emptyState, full());

        // Pane: Horizontal YouTube-style
        youtubePage = new YouTubePage(this, io, new YouTubePage.Callbacks() {
            @Override public void onSelectClip(Clip clip) {
                int idx = horizontalQueue.indexOf(clip);
                if (idx < 0) {
                    // Selecting a recommended clip outside the filtered queue switches cleanly to full horizontal list
                    horizontalQueue = FeedStore.filterByOrientation(allClips, FeedStore.ORIENT_HORIZONTAL);
                    idx = findKeepIndex(horizontalQueue, clip.key);
                }
                if (idx >= 0 && idx < horizontalQueue.size()) {
                    horizontalIdx = idx;
                    pausedByUser = false;
                    bindCurrent(0L);
                    refreshYouTube();
                }
            }
            @Override public void onTogglePlay() {
                pausedByUser = !pausedByUser;
                if (pausedByUser) player.pause();
                else player.play();
                youtubePage.setPlayingVisual(!pausedByUser);
            }
            @Override public void onPrev() { advanceBy(-1); }
            @Override public void onNext() { advanceBy(1); }
            @Override public void onSeek(long targetMs) { player.seekTo(targetMs); }
            @Override public void onSeekBy(long deltaMs) {
                Clip c = currentClip();
                long dur = c != null ? c.durationMs : 0L;
                long cur = player.getPositionMs();
                long target = Math.max(0L, dur > 0L ? Math.min(dur, cur + deltaMs) : cur + deltaMs);
                player.seekTo(target);
                youtubePage.updatePosition(target, dur);
            }
            @Override public void onSpeedHold(float speed) { player.setPlaybackSpeed(speed); }
            @Override public void onSpeedTap() { openSpeedSheet(); }
            @Override public void onToggleFit() { toggleFitCover(); }
            @Override public void onSubtitleTap() { openSubtitlePicker(); }
            @Override public void onAudioTrackTap() { openAudioTrackSheet(); }
            @Override public void onZoomScale(float scale) { glView.setZoomScale(scale); }
            @Override public void onToggleFullscreen() { toggleYouTubeFullscreen(); }
            @Override public void onSelectAll() { store.selectAll(); rebuildQueues(false, false); }
            @Override public void onSelectFolder(String f) { store.selectFolder(f); rebuildQueues(false, false); }
            @Override public void onSelectPlaylist(String id) { store.selectPlaylist(id); rebuildQueues(false, false); }
            @Override public void onCreatePlaylist() { createPlaylistPrompt(null); }
            @Override public void onAssignPlaylist(Clip c) { openAssignPlaylistSheet(c); }
            @Override public void onFilterTap() { openFilterSheet(); }
            @Override public void onToggleSmooth60() { toggleSmooth60(); }
            @Override public void onToggleMute() { toggleMute(); }
            @Override public void onToggleLoop() { toggleLoop(); }
            @Override public void onToggleShuffle() { toggleShuffle(); }
            @Override public void onShare() { shareClip(currentClip()); }
            @Override public void onAddSource() { navigateToPage(FeedStore.PAGE_LIBRARY, true); }
            @Override public void onOpenSettings() { navigateToPage(FeedStore.PAGE_SETTINGS, true); }
        });

        // Pane: Settings
        settingsPage = new SettingsPage(this, new SettingsPage.Callbacks() {
            @Override public void onClose() { navigateToPage(mediaPage, true); }
            @Override public void onToggleLightDark() {
                int next = FeedStore.toggleLightDarkTheme(store.getAccentTheme());
                store.setAccentTheme(next);
                applyThemeEverywhere();
                LiquidGlass.maybeHaptic(settingsPage, store.isHapticsEnabled(), HapticFeedbackConstants.CLOCK_TICK);
            }
            @Override public void onToggleSwapPages() {
                boolean next = !store.isSwapPages();
                store.setSwapPages(next);
                assignPagerSlots();
                rebuildDock();
                pager.snapToSlot(FeedStore.slotOfPage(FeedStore.PAGE_SETTINGS, next), false);
                refreshSettingsPage();
                LiquidGlass.maybeHaptic(settingsPage, store.isHapticsEnabled(), HapticFeedbackConstants.CLOCK_TICK);
            }
            @Override public void onPickLaunchPage() {
                Sheets.showChoiceSheet(MainActivity.this, "Default launch page",
                        new String[]{"Vertical (Shorts)", "Horizontal (Wide)", "Remember last"},
                        store.getLaunchPage(), store.getGlassLevel(), store.getAccentTheme(), store.getMotionMode(),
                        idx -> { store.setLaunchPage(idx); refreshSettingsPage(); });
            }
            @Override public void onToggleAutoSplit() {
                store.setAutoSplitOrient(!store.isAutoSplitOrient());
                rebuildQueues(false, false);
                refreshSettingsPage();
            }
            @Override public void onPickDockMode() {
                Sheets.showChoiceSheet(MainActivity.this, "Glass dock pill",
                        new String[]{"Auto (drag & paused)", "Always visible", "Hidden"},
                        store.getDockMode(), store.getGlassLevel(), store.getAccentTheme(), store.getMotionMode(),
                        idx -> { store.setDockMode(idx); updateDockVisibility(false); refreshSettingsPage(); });
            }
            @Override public void onPickGlassLevel() {
                Sheets.showChoiceSheet(MainActivity.this, "Glass opacity",
                        new String[]{"Translucent", "Balanced", "Frosted", "Solid (high contrast)"},
                        store.getGlassLevel(), store.getGlassLevel(), store.getAccentTheme(), store.getMotionMode(),
                        idx -> { store.setGlassLevel(idx); applyThemeEverywhere(); });
            }
            @Override public void onPickMotionMode() {
                Sheets.showChoiceSheet(MainActivity.this, "Animation feel",
                        new String[]{"Bouncy", "Fluid (default)", "Snappy", "Reduced motion"},
                        store.getMotionMode(), store.getGlassLevel(), store.getAccentTheme(), store.getMotionMode(),
                        idx -> { store.setMotionMode(idx); applyThemeEverywhere(); });
            }
            @Override public void onPickAccentTheme() {
                Sheets.showChoiceSheet(MainActivity.this, "Appearance theme",
                        FeedStore.themeLabels(),
                        store.getAccentTheme(), store.getGlassLevel(), store.getAccentTheme(), store.getMotionMode(),
                        idx -> { store.setAccentTheme(idx); applyThemeEverywhere(); });
            }
            @Override public void onToggleHaptics() {
                boolean next = !store.isHapticsEnabled();
                store.setHapticsEnabled(next);
                LiquidGlass.maybeHaptic(settingsPage, next, HapticFeedbackConstants.CLOCK_TICK);
                refreshSettingsPage();
            }
            @Override public void onPickDisplayScale() {
                String[] labels = new String[FeedStore.DISPLAY_SCALES.length];
                int curIdx = 3;
                int curPct = store.getDisplayScalePct();
                for (int i = 0; i < labels.length; i++) {
                    labels[i] = FeedStore.DISPLAY_SCALES[i] + "%";
                    if (FeedStore.DISPLAY_SCALES[i] == curPct) curIdx = i;
                }
                Sheets.showChoiceSheet(MainActivity.this, "Display size %", labels, curIdx,
                        store.getGlassLevel(), store.getAccentTheme(), store.getMotionMode(), idx -> {
                            int chosen = FeedStore.DISPLAY_SCALES[idx];
                            if (chosen != store.getDisplayScalePct()) {
                                store.setDisplayScalePct(chosen);
                                store.setLastPage(mediaPage);
                                recreate();
                            }
                        });
            }
            @Override public void onToggleBgPlay() {
                store.setBgPlayEnabled(!store.isBgPlayEnabled());
                refreshSettingsPage();
            }
            @Override public void onTogglePip() {
                store.setPipEnabled(!store.isPipEnabled());
                refreshSettingsPage();
            }
            @Override public void onPlayAll() { store.selectAll(); closeToTarget(mediaPage); }
            @Override public void onPlayFolder(String folder) {
                store.selectFolder(folder);
                closeToTarget(preferredPageForFolder(folder));
            }
            @Override public void onPlayPlaylist(String id) {
                store.selectPlaylist(id);
                closeToTarget(preferredPageForPlaylist(id));
            }
            @Override public void onCreatePlaylist() { createPlaylistPrompt(null); }
            @Override public void onDeletePlaylist(String id) {
                store.deletePlaylist(id);
                rebuildQueues(false, false);
                refreshLibrary();
                refreshSettingsPage();
            }
            @Override public void onChooseFolder() { openFolderPicker(); }
            @Override public void onSelectVideos() { openFilesPicker(); }
            @Override public void onToggleMediaStore() { toggleMediaStoreScan(); }
            @Override public void onToggleSamples() {
                store.setIncludeSamples(!store.includeSamples());
                refreshCatalog(false);
            }
            @Override public void onRefresh() { refreshCatalog(true); }
            @Override public void onFilterTap() { openFilterSheet(); }
            @Override public void onToggleSmooth60() { toggleSmooth60(); }
            @Override public void onToggleLoop() { toggleLoop(); }
            @Override public void onToggleShuffle() { toggleShuffle(); }
            @Override public void onToggleMute() { toggleMute(); }
            @Override public void onShareCurrent() { shareClip(currentClip()); }
            @Override public void onResetAll() {
                store.clearAll();
                refreshCatalog(false);
            }
        });

        pager = new GlassPager(this, this::motionParams);
        pager.setListener(new GlassPager.Listener() {
            @Override public void onDragStart(int fromSlot) {
                updateDockVisibility(true);
                Clip hc = currentClipOf(FeedStore.PAGE_HORIZONTAL);
                if (hc != null) youtubePage.setPoster(Catalog.getCachedThumbnail(hc.key, 320));
                Clip vc = currentClipOf(FeedStore.PAGE_VERTICAL);
                if (vc != null && activePage != FeedStore.PAGE_VERTICAL) {
                    deckView.setActivePoster(Catalog.getCachedThumbnail(vc.key, 320));
                }
            }
            @Override public void onDragProgress(float slotPos) {}
            @Override public void onPageSettled(int slot, int prevSlot) {
                int targetPage = FeedStore.resolvePageOrder(store.isSwapPages())[slot];
                onArrivedAtPage(targetPage, slot != prevSlot);
            }
        });
        root.addView(pager, full());

        dockScrim = new View(this);
        dockScrim.setBackground(LiquidGlass.bottomScrim(store.getAccentTheme()));
        dockScrim.setClickable(false);
        dockScrim.setFocusable(false);
        root.addView(dockScrim, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(104), Gravity.BOTTOM));

        dockBar = new LinearLayout(this);
        dockBar.setOrientation(LinearLayout.HORIZONTAL);
        dockBar.setGravity(Gravity.CENTER);
        dockBar.setPadding(dp(6), dp(5), dp(6), dp(5));
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        dlp.bottomMargin = dp(14);
        root.addView(dockBar, dlp);
    }

    private void assignPagerSlots() {
        int[] order = FeedStore.resolvePageOrder(store.isSwapPages());
        pager.setSlotViews(viewForPage(order[0]), viewForPage(order[1]),
                viewForPage(order[2]), viewForPage(order[3]));
    }

    private View viewForPage(int page) {
        if (page == FeedStore.PAGE_LIBRARY) return libraryPage;
        if (page == FeedStore.PAGE_SETTINGS) return settingsPage;
        if (page == FeedStore.PAGE_HORIZONTAL) return youtubePage;
        return verticalPane;
    }

    private void navigateToPage(int page, boolean animated) {
        pager.snapToSlot(FeedStore.slotOfPage(page, store.isSwapPages()), animated);
    }

    private void closeToTarget(int targetPage) {
        pausedByUser = false;
        overlay.show(false);
        rebuildQueues(false, false);
        navigateToPage(targetPage, true);
    }

    private int preferredPageForFolder(String folder) {
        int v = 0, h = 0;
        for (Clip c : allClips) {
            if (folder.equals(c.sourceName)) {
                if (c.displayHeight() >= c.displayWidth()) v++;
                else h++;
            }
        }
        if (h > 0 && v == 0) return FeedStore.PAGE_HORIZONTAL;
        if (v > 0 && h == 0) return FeedStore.PAGE_VERTICAL;
        return mediaPage;
    }

    private int preferredPageForPlaylist(String playlistId) {
        FeedStore.Playlist p = store.findPlaylist(playlistId);
        if (p == null) return mediaPage;
        int v = 0, h = 0;
        for (Clip c : allClips) {
            if (p.clipKeys.contains(c.key)) {
                if (c.displayHeight() >= c.displayWidth()) v++;
                else h++;
            }
        }
        if (h > 0 && v == 0) return FeedStore.PAGE_HORIZONTAL;
        if (v > 0 && h == 0) return FeedStore.PAGE_VERTICAL;
        return mediaPage;
    }

    private void onArrivedAtPage(int page, boolean changed) {
        activePage = page;
        if (changed) {
            LiquidGlass.maybeHaptic(pager, store.isHapticsEnabled(), HapticFeedbackConstants.CLOCK_TICK);
        }
        // Single active video guarantee: pause when viewing Library or Settings
        if (page == FeedStore.PAGE_SETTINGS || page == FeedStore.PAGE_LIBRARY) {
            player.pause();
            if (page == FeedStore.PAGE_LIBRARY) refreshLibrary();
            else refreshSettingsPage();
            rebuildDock();
            updateDockVisibility(false);
            updateSystemBarsAppearance();
            return;
        }
        store.setLastPage(page);
        boolean switchedMedia = (mediaPage != page);
        mediaPage = page;
        if (switchedMedia) {
            pausedByUser = false;
            player.setPlaybackSpeed(1f);
            attachGlToPage(page);
            Clip cur = currentClip();
            if (cur == null) {
                player.stopKeepAlive();
                youtubePage.setPoster(null);
            } else {
                bindCurrent(0L);
            }
        } else if (!pausedByUser && currentClip() != null) {
            player.play();
        }
        glView.setBlurAmount(pausedByUser && page == FeedStore.PAGE_VERTICAL && LiquidGlass.blurAllowed(store.getGlassLevel())
                ? LiquidGlass.blurStrength(store.getGlassLevel()) : 0f);
        if (page == FeedStore.PAGE_HORIZONTAL) {
            overlay.show(false);
            refreshYouTube();
        } else if (pausedByUser) {
            overlay.bind(currentClip(), activeQueueTitle(), verticalIdx, verticalQueue.size(),
                    store.isMuted(), store.isLoopCurrent(), store.getVideoFilter(),
                    store.isSmooth60(), player.getPositionMs());
            overlay.show(true);
        }
        rebuildDock();
        updateDockVisibility(false);
        updateSystemBarsAppearance();
    }

    private void attachGlToPage(int page) {
        ViewGroup oldParent = (ViewGroup) glView.getParent();
        if (page == FeedStore.PAGE_HORIZONTAL) {
            if (oldParent != null) oldParent.removeView(glView);
            glView.setCoverMode(store.isWideCover());
            youtubePage.resetZoom();
            glView.setBlurAmount(0f);
            youtubePage.attachGlView(glView);
        } else {
            ViewGroup stage = deckView.getStage();
            if (oldParent != null && oldParent != stage) oldParent.removeView(glView);
            glView.setCoverMode(store.isShortsCover());
            if (stage.indexOfChild(glView) < 0) stage.addView(glView, 0, full());
        }
    }

    private void playSpecificClip(Clip clip) {
        if (clip == null) return;
        Clip outgoing = currentClip();
        if (outgoing != null && !outgoing.key.equals(clip.key)) {
            store.saveClipPosition(outgoing.key, player.getPositionMs(), outgoing.durationMs);
        }
        store.selectAll();
        pausedByUser = false;
        overlay.show(false);
        rebuildQueues(false, false);
        boolean isVert = clip.displayHeight() >= clip.displayWidth();
        int target = isVert ? FeedStore.PAGE_VERTICAL : FeedStore.PAGE_HORIZONTAL;
        if (isVert) {
            int idx = findKeepIndex(verticalQueue, clip.key);
            if (idx >= 0) verticalIdx = idx;
        } else {
            int idx = findKeepIndex(horizontalQueue, clip.key);
            if (idx >= 0) horizontalIdx = idx;
        }
        mediaPage = target;
        attachGlToPage(target);
        bindCurrent(0L);
        libraryPage.setCollageOpen(false, false);
        navigateToPage(target, true);
    }

    private void rebuildDock() {
        dockBar.removeAllViews();
        int glass = store.getGlassLevel();
        int theme = store.getAccentTheme();
        int motion = store.getMotionMode();
        dockBar.setBackground(LiquidGlass.dockBar(glass, density, theme));
        dockBar.setPadding(dp(8), dp(6), dp(8), dp(6));

        // Compact Icon Pill dock (4 clean icons, zero text label bloat)
        int[] order = FeedStore.resolvePageOrder(store.isSwapPages());
        for (int i = 0; i < order.length; i++) {
            final int page = order[i];
            boolean active = (page == activePage);
            IgIcons.Kind kind;
            String label;
            if (page == FeedStore.PAGE_LIBRARY) { kind = IgIcons.Kind.PLAYLIST; label = "Library"; }
            else if (page == FeedStore.PAGE_SETTINGS) { kind = IgIcons.Kind.SETTINGS; label = "Settings"; }
            else if (page == FeedStore.PAGE_HORIZONTAL) { kind = IgIcons.Kind.LANDSCAPE_MODE; label = "Wide"; }
            else { kind = IgIcons.Kind.VERTICAL_MODE; label = "Shorts"; }

            FrameLayout item = new FrameLayout(this);
            item.setContentDescription(label + " page");
            if (active) item.setBackground(LiquidGlass.accentPill(theme, 999, density));
            else item.setBackground(LiquidGlass.rowRipple(999, density, theme));

            int fg = active ? IgIcons.accentOnFill(theme) : IgIcons.dockFgInactive(theme);
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(IgIcons.of(kind, fg, active ? 2.1f : 1.85f, density));
            IgIcons.hideDecorative(iv);
            item.addView(iv, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
            item.setOnClickListener(v -> {
                if (page == FeedStore.PAGE_LIBRARY && activePage != FeedStore.PAGE_LIBRARY) {
                    libraryPage.setCollageOpen(false, false);
                }
                navigateToPage(page, true);
            });
            LiquidGlass.attachSpringPress(item, () -> Spring.forMotion(motion));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(48), dp(42));
            if (i > 0) lp.leftMargin = dp(4);
            dockBar.addView(item, lp);
        }
    }

    private void updateDockVisibility(boolean dragging) {
        int mode = store.getDockMode();
        boolean show;
        if (inPipMode || ytFullscreen || mode == FeedStore.DOCK_HIDDEN) show = false;
        else if (mode == FeedStore.DOCK_ALWAYS || dragging) show = true;
        else show = (activePage != FeedStore.PAGE_VERTICAL) || pausedByUser || verticalQueue.isEmpty();

        dockBar.animate().cancel();
        dockScrim.animate().cancel();
        boolean showScrim = show && activePage != FeedStore.PAGE_VERTICAL;
        if (show) {
            dockBar.setVisibility(View.VISIBLE);
            dockBar.animate().alpha(1f).setDuration(140).start();
        } else {
            dockBar.animate().alpha(0f).setDuration(120).withEndAction(() -> dockBar.setVisibility(View.GONE)).start();
        }
        if (showScrim) {
            dockScrim.setVisibility(View.VISIBLE);
            dockScrim.animate().alpha(1f).setDuration(140).start();
        } else {
            dockScrim.animate().alpha(0f).setDuration(120).withEndAction(() -> dockScrim.setVisibility(View.GONE)).start();
        }
    }

    private void applyThemeEverywhere() {
        int g = store.getGlassLevel();
        int t = store.getAccentTheme();
        int m = store.getMotionMode();
        overlay.applyStyle(g, t, m);
        errorBanner.setBackground(LiquidGlass.card(g, 16, density, t));
        errorBanner.setTextColor(IgIcons.textPrimary(t));
        dockScrim.setBackground(LiquidGlass.bottomScrim(t));
        if (activePage == FeedStore.PAGE_VERTICAL && pausedByUser) {
            glView.setBlurAmount(LiquidGlass.blurAllowed(g) ? LiquidGlass.blurStrength(g) : 0f);
        }
        rebuildDock();
        updateDockVisibility(false);
        updateSystemBarsAppearance();
        refreshLibrary();
        refreshYouTube();
        refreshSettingsPage();
    }

    private void toggleYouTubeFullscreen() {
        ytFullscreen = !ytFullscreen;
        youtubePage.setFullscreen(ytFullscreen);
        pager.setDragEnabled(!ytFullscreen);
        setImmersiveBars(ytFullscreen);
        setRequestedOrientation(ytFullscreen
                ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        updateDockVisibility(false);
    }

    private FrameLayout.LayoutParams full() {
        return new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
    }

    private void refreshLibrary() {
        Clip cur = currentClip();
        libraryPage.setActiveClipKey(cur != null ? cur.key : "");
        libraryPage.setResumeMap(store.getResumeMap());
        libraryPage.render(allClips, FeedStore.listFolders(allClips), store.getPlaylists(),
                store.getMode(), store.getActiveFolder(), store.getActivePlaylistId(),
                store.getGlassLevel(), store.getAccentTheme(), store.getMotionMode());
    }

    private void refreshSettingsPage() {
        settingsPage.render(store.isSwapPages(), store.getLaunchPage(), store.isAutoSplitOrient(),
                store.getDockMode(), store.getGlassLevel(), store.getMotionMode(), store.getAccentTheme(),
                store.isHapticsEnabled(), store.getDisplayScalePct(), store.isBgPlayEnabled(), store.isPipEnabled(),
                store.getMode(), store.getActiveFolder(), store.getActivePlaylistId(),
                allClips, FeedStore.listFolders(allClips), store.getPlaylists(),
                store.getSources().size(), store.includeSamples(), store.isMediaStoreScanEnabled(), store.getVideoFilter(),
                store.isSmooth60(), store.isLoopCurrent(), store.isShuffle(), store.isMuted(),
                currentClip(), latestStats, glView.getOutputFps());
    }

    private void refreshYouTube() {
        int ytMode = store.getMode();
        if (ytMode == FeedStore.MODE_FOLDER && !horizontalQueue.isEmpty()
                && !store.getActiveFolder().equals(horizontalQueue.get(0).sourceName)) {
            ytMode = FeedStore.MODE_ALL;
        }
        Clip curH = currentClipOf(FeedStore.PAGE_HORIZONTAL);
        List<FeedStore.RecSection> recs = FeedStore.buildHorizontalRecommendations(
                curH, allClips, store.getPlaylists(),
                ytMode == FeedStore.MODE_PLAYLIST ? store.getActivePlaylistId() : "");
        youtubePage.render(curH, recs, FeedStore.listFolders(allClips), store.getPlaylists(),
                ytMode, store.getActiveFolder(), store.getActivePlaylistId(),
                store.getVideoFilter(), store.isSmooth60(), store.isMuted(),
                store.isLoopCurrent(), store.isShuffle(), !pausedByUser,
                store.getPlaybackSpeed(), store.isWideCover(), !activeSubtitles.isEmpty(),
                player.getAudioTracks().size(),
                store.getGlassLevel(), store.getAccentTheme(), store.getMotionMode());
    }

    private void applyPauseState() {
        if (pausedByUser) {
            player.pause();
            if (activePage == FeedStore.PAGE_VERTICAL) {
                glView.setBlurAmount(LiquidGlass.blurAllowed(store.getGlassLevel())
                        ? LiquidGlass.blurStrength(store.getGlassLevel()) : 0f);
                overlay.bind(currentClip(), activeQueueTitle(), verticalIdx, verticalQueue.size(),
                        store.isMuted(), store.isLoopCurrent(), store.getVideoFilter(),
                        store.isSmooth60(), player.getPositionMs());
                overlay.show(true);
            }
        } else {
            glView.setBlurAmount(0f);
            overlay.show(false);
            player.play();
        }
        updateDockVisibility(false);
    }

    private String activeQueueTitle() {
        int mode = store.getMode();
        if (mode == FeedStore.MODE_FOLDER && !store.getActiveFolder().isEmpty()) return store.getActiveFolder();
        if (mode == FeedStore.MODE_PLAYLIST) {
            FeedStore.Playlist p = store.findPlaylist(store.getActivePlaylistId());
            if (p != null) return p.name;
        }
        return "Vertical";
    }

    private void refreshCatalog(boolean restoreLast) {
        List<String> sources = store.getSources();
        boolean includeSamples = store.includeSamples() || sources.isEmpty();
        boolean includeMs = store.isMediaStoreScanEnabled();
        io.execute(() -> {
            Catalog.ScanResult res = Catalog.scanSources(getApplicationContext(), sources, includeSamples, includeMs);
            main.post(() -> {
                allClips = res.clips;
                if (res.skipped > 0) Toast.makeText(this, res.skipped + " file(s) skipped", Toast.LENGTH_SHORT).show();
                rebuildQueues(restoreLast, true);
                refreshLibrary();
                if (activePage == FeedStore.PAGE_SETTINGS) refreshSettingsPage();
                if (pendingViewUri != null) {
                    Uri u = pendingViewUri;
                    pendingViewUri = null;
                    handleExternalViewUri(u);
                }
            });
        });
    }

    private void rebuildQueues(boolean restoreLast, boolean bindNow) {
        int mode = store.getMode();
        FeedStore.Playlist pl = mode == FeedStore.MODE_PLAYLIST ? store.findPlaylist(store.getActivePlaylistId()) : null;
        if (mode == FeedStore.MODE_PLAYLIST && pl == null) { mode = FeedStore.MODE_ALL; store.selectAll(); }
        List<Clip> base = FeedStore.buildQueue(allClips, mode, store.getActiveFolder(), pl, store.isShuffle(), shuffleSeed);

        // Guarantee: all vertical videos stay visible in Vertical, all horizontal in Horizontal
        if (store.isAutoSplitOrient()) {
            verticalQueue = FeedStore.filterByOrientation(base, FeedStore.ORIENT_VERTICAL);
            horizontalQueue = FeedStore.filterByOrientation(base, FeedStore.ORIENT_HORIZONTAL);
            if (verticalQueue.isEmpty()) verticalQueue = FeedStore.filterByOrientation(allClips, FeedStore.ORIENT_VERTICAL);
            if (horizontalQueue.isEmpty()) horizontalQueue = FeedStore.filterByOrientation(allClips, FeedStore.ORIENT_HORIZONTAL);
        } else {
            verticalQueue = FeedStore.filterByOrientation(allClips, FeedStore.ORIENT_VERTICAL);
            if (verticalQueue.isEmpty()) verticalQueue = new ArrayList<>(base);
            horizontalQueue = FeedStore.filterByOrientation(allClips, FeedStore.ORIENT_HORIZONTAL);
            if (horizontalQueue.isEmpty()) horizontalQueue = new ArrayList<>(base);
        }

        verticalIdx = findKeepIndex(verticalQueue, restoreLast ? store.getLastKey() : keyOf(verticalQueue, verticalIdx));
        horizontalIdx = findKeepIndex(horizontalQueue, restoreLast ? store.getLastKey() : keyOf(horizontalQueue, horizontalIdx));

        if (verticalQueue.isEmpty()) {
            emptyText.setText("No vertical clips found.\nOpen Library or Settings to add videos.");
            emptyState.setVisibility(View.VISIBLE);
        } else {
            emptyState.setVisibility(View.GONE);
        }

        refreshYouTube();
        if (bindNow || (activePage != FeedStore.PAGE_SETTINGS && activePage != FeedStore.PAGE_LIBRARY)) {
            Clip cur = currentClip();
            if (cur == null) player.stopKeepAlive();
            else bindCurrent(restoreLast && cur.key.equals(store.getLastKey()) ? store.getLastPosMs() : 0L);
        }
        updateDockVisibility(false);
    }

    private int findKeepIndex(List<Clip> list, String key) {
        if (list.isEmpty() || key == null || key.isEmpty()) return 0;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).key.equals(key)) return i;
        }
        return 0;
    }

    private String keyOf(List<Clip> list, int idx) {
        return (idx >= 0 && idx < list.size()) ? list.get(idx).key : "";
    }

    private List<Clip> activeQueue() {
        return mediaPage == FeedStore.PAGE_HORIZONTAL ? horizontalQueue : verticalQueue;
    }

    private Clip currentClipOf(int page) {
        List<Clip> q = page == FeedStore.PAGE_HORIZONTAL ? horizontalQueue : verticalQueue;
        int idx = page == FeedStore.PAGE_HORIZONTAL ? horizontalIdx : verticalIdx;
        return (idx >= 0 && idx < q.size()) ? q.get(idx) : null;
    }

    private Clip currentClip() { return currentClipOf(mediaPage); }

    private void advanceBy(int delta) {
        List<Clip> q = activeQueue();
        if (q.isEmpty()) return;
        Clip outgoing = currentClip();
        if (outgoing != null) store.saveClipPosition(outgoing.key, player.getPositionMs(), outgoing.durationMs);
        if (mediaPage == FeedStore.PAGE_HORIZONTAL) {
            int next = Math.max(0, Math.min(q.size() - 1, horizontalIdx + delta));
            if (next == horizontalIdx) return;
            horizontalIdx = next;
        } else {
            int next = Math.max(0, Math.min(q.size() - 1, verticalIdx + delta));
            if (next == verticalIdx) return;
            verticalIdx = next;
        }
        bindCurrent(0L);
        if (mediaPage == FeedStore.PAGE_HORIZONTAL) refreshYouTube();
    }

    private void bindCurrent(long startMs) {
        Clip clip = currentClip();
        if (clip == null) return;
        if (!activeSubClipKey.equals(clip.key)) {
            activeSubtitles = new ArrayList<>();
            activeSubClipKey = clip.key;
            verticalSubtitleView.setVisibility(View.GONE);
            youtubePage.setSubtitleText("");
        }
        long resumeMs = startMs > 0L ? startMs : store.getClipPosition(clip.key);
        if (resumeMs > 0L && clip.durationMs > 0L && resumeMs >= Math.round(clip.durationMs * 0.92)) resumeMs = 0L;
        errorBanner.setVisibility(View.GONE);
        boolean muted = store.isMuted();
        if (!muted) requestAudioFocus();

        if (mediaPage == FeedStore.PAGE_VERTICAL) {
            deckView.setActivePoster(Catalog.getCachedThumbnail(clip.key, 320));
            overlay.setSpeedAndFit(store.getPlaybackSpeed(), store.isShortsCover());
            overlay.bind(clip, activeQueueTitle(), verticalIdx, verticalQueue.size(),
                    muted, store.isLoopCurrent(), store.getVideoFilter(), store.isSmooth60(), resumeMs);
            final int idx = verticalIdx;
            io.execute(() -> {
                Bitmap prev = idx > 0 ? Catalog.loadThumbnail(getApplicationContext(), verticalQueue.get(idx - 1), 240) : null;
                Bitmap next = idx + 1 < verticalQueue.size() ? Catalog.loadThumbnail(getApplicationContext(), verticalQueue.get(idx + 1), 240) : null;
                main.post(() -> { if (verticalIdx == idx) deckView.setNeighborPosters(prev, next); });
            });
        } else {
            youtubePage.setPoster(Catalog.getCachedThumbnail(clip.key, 320));
        }

        boolean autoPlay = !pausedByUser && activePage != FeedStore.PAGE_SETTINGS && activePage != FeedStore.PAGE_LIBRARY;
        player.setPlaybackSpeed(store.getPlaybackSpeed());
        player.load(clip, resumeMs, autoPlay, muted, store.isLoopCurrent());
    }

    private void toggleMute() {
        boolean next = !store.isMuted();
        store.setMuted(next);
        if (!next) requestAudioFocus();
        player.setMuted(next);
        overlay.setMuted(next);
        refreshYouTube();
        if (activePage == FeedStore.PAGE_SETTINGS) refreshSettingsPage();
    }

    private void toggleLoop() {
        boolean v = !store.isLoopCurrent();
        store.setLoopCurrent(v);
        player.setLooping(v);
        overlay.setLoop(v);
        refreshYouTube();
        if (activePage == FeedStore.PAGE_SETTINGS) refreshSettingsPage();
    }

    private void toggleShuffle() {
        store.setShuffle(!store.isShuffle());
        shuffleSeed = System.currentTimeMillis();
        rebuildQueues(false, false);
        if (activePage == FeedStore.PAGE_SETTINGS) refreshSettingsPage();
    }

    private void toggleSmooth60() {
        boolean v = !store.isSmooth60();
        store.setSmooth60(v);
        glView.setSmooth60(v);
        overlay.setSmooth60(v);
        refreshYouTube();
        if (activePage == FeedStore.PAGE_SETTINGS) refreshSettingsPage();
    }

    private void createPlaylistPrompt(Clip autoAddClip) {
        Sheets.showCreatePlaylistDialog(this, store.getGlassLevel(), store.getAccentTheme(),
                store.getMotionMode(), name -> {
                    FeedStore.Playlist p = store.createPlaylist(name);
                    if (autoAddClip != null) store.toggleClipInPlaylist(p.id, autoAddClip.key);
                    Toast.makeText(this, (autoAddClip != null ? "Added to " : "Created: ") + p.name, Toast.LENGTH_SHORT).show();
                    refreshLibrary();
                    refreshYouTube();
                    if (activePage == FeedStore.PAGE_SETTINGS) refreshSettingsPage();
                });
    }

    private void openAssignPlaylistSheet(Clip clip) {
        if (clip == null) return;
        Sheets.showPlaylistAssignSheet(this, clip, store.getPlaylists(),
                store.getGlassLevel(), store.getAccentTheme(), store.getMotionMode(),
                new Sheets.PlaylistAssignCallbacks() {
                    @Override public void onTogglePlaylist(String playlistId) {
                        boolean added = store.toggleClipInPlaylist(playlistId, clip.key);
                        Toast.makeText(MainActivity.this, added ? "Added to playlist" : "Removed from playlist", Toast.LENGTH_SHORT).show();
                        if (store.getMode() == FeedStore.MODE_PLAYLIST && !added) rebuildQueues(false, false);
                        refreshLibrary();
                        refreshYouTube();
                    }
                    @Override public void onCreateAndAdd() { createPlaylistPrompt(clip); }
                });
    }

    private void openFilterSheet() {
        Sheets.showFilterSheet(this, store.getVideoFilter(),
                store.getGlassLevel(), store.getAccentTheme(), store.getMotionMode(), mode -> {
                    store.setVideoFilter(mode);
                    glView.setFilter(mode);
                    overlay.setFilterMode(mode);
                    refreshYouTube();
                    if (activePage == FeedStore.PAGE_SETTINGS) refreshSettingsPage();
                });
    }

    private void openSpeedSheet() {
        float cur = store.getPlaybackSpeed();
        String[] labels = new String[FeedStore.PLAYBACK_SPEEDS.length];
        int sel = 2;
        for (int i = 0; i < labels.length; i++) {
            float s = FeedStore.PLAYBACK_SPEEDS[i];
            labels[i] = FeedStore.speedLabel(s) + (Math.abs(s - 1f) < 0.01f ? " (Normal)" : "");
            if (Math.abs(s - cur) < 0.02f) sel = i;
        }
        Sheets.showChoiceSheet(this, "Playback speed", labels, sel,
                store.getGlassLevel(), store.getAccentTheme(), store.getMotionMode(), idx -> {
                    float chosen = FeedStore.PLAYBACK_SPEEDS[idx];
                    store.setPlaybackSpeed(chosen);
                    player.setPlaybackSpeed(chosen);
                    overlay.setSpeedAndFit(chosen, store.isShortsCover());
                    refreshYouTube();
                });
    }

    private void toggleFitCover() {
        if (mediaPage == FeedStore.PAGE_HORIZONTAL) {
            boolean next = !store.isWideCover();
            store.setWideCover(next);
            glView.setCoverMode(next);
            youtubePage.resetZoom();
            refreshYouTube();
        } else {
            boolean next = !store.isShortsCover();
            store.setShortsCover(next);
            glView.setCoverMode(next);
            overlay.setSpeedAndFit(store.getPlaybackSpeed(), next);
        }
    }

    private void openSubtitlePicker() {
        if (!activeSubtitles.isEmpty()) {
            Sheets.showChoiceSheet(this, "Subtitles", new String[]{"Load .srt / .vtt file", "Turn off subtitles"}, 0,
                    store.getGlassLevel(), store.getAccentTheme(), store.getMotionMode(), idx -> {
                        if (idx == 0) launchSubtitleDocumentPicker();
                        else {
                            activeSubtitles = new ArrayList<>();
                            verticalSubtitleView.setVisibility(View.GONE);
                            youtubePage.setSubtitleText("");
                            refreshYouTube();
                        }
                    });
        } else {
            launchSubtitleDocumentPicker();
        }
    }

    private void launchSubtitleDocumentPicker() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_LOCAL_ONLY, true);
        try { startActivityForResult(i, REQ_SUBTITLE); }
        catch (Throwable t) { Toast.makeText(this, "Picker unavailable", Toast.LENGTH_SHORT).show(); }
    }

    private void loadSubtitleUri(Uri uri) {
        io.execute(() -> {
            try (InputStream is = getContentResolver().openInputStream(uri);
                 BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append('\n');
                List<SubtitleParser.Cue> parsed = SubtitleParser.parse(sb.toString());
                main.post(() -> {
                    activeSubtitles = parsed;
                    Toast.makeText(this, parsed.isEmpty() ? "No cues found in file" : "Loaded " + parsed.size() + " cues",
                            Toast.LENGTH_SHORT).show();
                    refreshYouTube();
                });
            } catch (Throwable t) {
                main.post(() -> Toast.makeText(this, "Could not read subtitles", Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void openAudioTrackSheet() {
        List<UltraPlayer.AudioTrackInfo> tracks = player.getAudioTracks();
        if (tracks.size() <= 1) {
            Toast.makeText(this, "Only 1 audio track in video", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[tracks.size()];
        int sel = 0;
        int curIdx = player.getSelectedAudioTrack();
        for (int i = 0; i < tracks.size(); i++) {
            labels[i] = tracks.get(i).label;
            if (tracks.get(i).index == curIdx) sel = i;
        }
        Sheets.showChoiceSheet(this, "Audio track", labels, sel,
                store.getGlassLevel(), store.getAccentTheme(), store.getMotionMode(), idx -> {
                    player.selectAudioTrack(tracks.get(idx).index);
                    Toast.makeText(this, "Audio: " + tracks.get(idx).label, Toast.LENGTH_SHORT).show();
                });
    }

    private void toggleMediaStoreScan() {
        boolean next = !store.isMediaStoreScanEnabled();
        if (!next) {
            store.setMediaStoreScanEnabled(false);
            refreshCatalog(false);
            return;
        }
        String perm = Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_VIDEO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
        if (checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) {
            store.setMediaStoreScanEnabled(true);
            refreshCatalog(false);
        } else {
            requestPermissions(new String[]{perm}, REQ_MEDIA_PERM);
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] grants) {
        super.onRequestPermissionsResult(req, perms, grants);
        if (req == REQ_MEDIA_PERM) {
            boolean ok = grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED;
            store.setMediaStoreScanEnabled(ok);
            Toast.makeText(this, ok ? "Scanning device videos" : "Video permission denied", Toast.LENGTH_SHORT).show();
            refreshCatalog(false);
        }
    }

    private void openFolderPicker() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(i, REQ_TREE); }
        catch (Throwable t) { Toast.makeText(this, "Picker unavailable", Toast.LENGTH_SHORT).show(); }
    }

    private void openFilesPicker() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("video/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        i.putExtra(Intent.EXTRA_LOCAL_ONLY, true);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(i, REQ_FILES); }
        catch (Throwable t) { Toast.makeText(this, "Picker unavailable", Toast.LENGTH_SHORT).show(); }
    }

    private void shareClip(Clip clip) {
        if (clip == null) return;
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("video/*");
            send.putExtra(Intent.EXTRA_STREAM, SampleProvider.getShareUri(this, clip));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(send, "Share video"));
        } catch (Throwable t) {
            Toast.makeText(this, "Could not share video", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (activePage == FeedStore.PAGE_HORIZONTAL && currentClip() != null) {
            switch (keyCode) {
                case KeyEvent.KEYCODE_SPACE:
                case KeyEvent.KEYCODE_K:
                    pausedByUser = !pausedByUser;
                    if (pausedByUser) player.pause(); else player.play();
                    youtubePage.setPlayingVisual(!pausedByUser);
                    return true;
                case KeyEvent.KEYCODE_J:
                case KeyEvent.KEYCODE_DPAD_LEFT: {
                    long dur = currentClip().durationMs;
                    long t = Math.max(0L, player.getPositionMs() - 10_000L);
                    player.seekTo(t); youtubePage.updatePosition(t, dur);
                    return true;
                }
                case KeyEvent.KEYCODE_L:
                case KeyEvent.KEYCODE_DPAD_RIGHT: {
                    long dur = currentClip().durationMs;
                    long t = dur > 0L ? Math.min(dur, player.getPositionMs() + 10_000L) : player.getPositionMs() + 10_000L;
                    player.seekTo(t); youtubePage.updatePosition(t, dur);
                    return true;
                }
                case KeyEvent.KEYCODE_F:
                    toggleYouTubeFullscreen(); return true;
                case KeyEvent.KEYCODE_M:
                    toggleMute(); return true;
                case KeyEvent.KEYCODE_N:
                    advanceBy(1); return true;
                case KeyEvent.KEYCODE_P:
                    advanceBy(-1); return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (Build.VERSION.SDK_INT >= 26 && store.isPipEnabled()
                && activePage == FeedStore.PAGE_HORIZONTAL && !pausedByUser && currentClip() != null) {
            try {
                enteringPip = true;
                youtubePage.setPipMode(true);
                PictureInPictureParams params = new PictureInPictureParams.Builder()
                        .setAspectRatio(new Rational(16, 9)).build();
                if (!enterPictureInPictureMode(params)) {
                    enteringPip = false;
                    youtubePage.setPipMode(false);
                }
            } catch (Throwable ignored) {
                enteringPip = false;
                youtubePage.setPipMode(false);
            }
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
        this.inPipMode = isInPictureInPictureMode;
        this.enteringPip = false;
        if (activePage == FeedStore.PAGE_HORIZONTAL) {
            youtubePage.setPipMode(isInPictureInPictureMode);
            pager.setDragEnabled(!isInPictureInPictureMode && !ytFullscreen);
        }
        updateDockVisibility(false);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (ytFullscreen) { toggleYouTubeFullscreen(); return; }
        if (activePage == FeedStore.PAGE_LIBRARY && libraryPage.isCollageOpen()) {
            libraryPage.setCollageOpen(false, true);
            return;
        }
        if (activePage != FeedStore.PAGE_VERTICAL) { navigateToPage(FeedStore.PAGE_VERTICAL, true); return; }
        super.onBackPressed();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        if (req == REQ_SUBTITLE && data.getData() != null) {
            loadSubtitleUri(data.getData());
            return;
        }
        if (req == REQ_TREE && data.getData() != null) persistAndAdd(data.getData());
        else if (req == REQ_FILES) {
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                    persistAndAdd(data.getClipData().getItemAt(i).getUri());
                }
            } else if (data.getData() != null) persistAndAdd(data.getData());
        }
        store.selectAll();
        refreshCatalog(false);
    }

    private void persistAndAdd(Uri uri) {
        try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
        catch (Throwable ignored) {}
        store.addSource(uri.toString());
    }

    private void requestAudioFocus() {
        if (audioManager == null || focusRequest != null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
                    .setOnAudioFocusChangeListener(focusListener).build();
            audioManager.requestAudioFocus(focusRequest);
        }
    }

    private void abandonAudioFocus() {
        if (audioManager != null && focusRequest != null && Build.VERSION.SDK_INT >= 26) {
            audioManager.abandonAudioFocusRequest(focusRequest);
            focusRequest = null;
        }
    }

    private void registerNoisyReceiver() {
        IntentFilter f = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(noisyReceiver, f, RECEIVER_NOT_EXPORTED);
        else registerReceiver(noisyReceiver, f);
    }

    @Override protected void onPause() {
        super.onPause();
        Clip c = currentClip();
        if (c != null) store.saveClipPosition(c.key, player.getPositionMs(), c.durationMs);
        boolean keepPlaying = inPipMode || enteringPip
                || (store.isBgPlayEnabled() && activePage == FeedStore.PAGE_HORIZONTAL && !pausedByUser && c != null);
        if (!keepPlaying) {
            player.pause();
            glView.onPause();
            abandonAudioFocus();
            MediaPlaybackService.stopService(this);
        } else if (!inPipMode && !enteringPip) {
            glView.onPause();
            if (store.isBgPlayEnabled() && c != null) updateMediaNotification();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        MediaPlaybackService.stopService(this);
        glView.onResume();
        if (!pausedByUser && activePage != FeedStore.PAGE_SETTINGS && activePage != FeedStore.PAGE_LIBRARY
                && currentClip() != null) {
            if (!store.isMuted()) requestAudioFocus();
            player.play();
        }
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        try { unregisterReceiver(noisyReceiver); } catch (Throwable ignored) {}
        MediaPlaybackService.setBridge(null);
        MediaPlaybackService.stopService(this);
        abandonAudioFocus();
        player.release();
        io.shutdownNow();
    }

    private int dp(int v) { return Math.round(v * density); }
}
