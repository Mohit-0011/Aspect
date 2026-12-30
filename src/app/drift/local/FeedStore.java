package app.drift.local;

import android.content.Context;
import android.content.SharedPreferences;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public final class FeedStore {
    public static final int MODE_ALL = 0;
    public static final int MODE_FOLDER = 1;
    public static final int MODE_PLAYLIST = 2;

    public static final int VFILTER_OFF = 0;
    public static final int VFILTER_HD = 1;
    public static final int VFILTER_VIVID = 2;
    public static final int VFILTER_HD_VIVID = 3;

    public static final int PAGE_SETTINGS = 0;
    public static final int PAGE_VERTICAL = 1;
    public static final int PAGE_HORIZONTAL = 2;
    public static final int PAGE_LIBRARY = 3;

    public static final int[] DISPLAY_SCALES = {75, 85, 90, 100, 110, 120};
    public static final float[] PLAYBACK_SPEEDS = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
    public static final int MAX_RESUME_ENTRIES = 100;

    public static final class RecSection {
        public final String title;
        public final List<Clip> clips;

        public RecSection(String title, List<Clip> clips) {
            this.title = title;
            this.clips = clips;
        }
    }

    public static final int ORIENT_ALL = 0;
    public static final int ORIENT_VERTICAL = 1;
    public static final int ORIENT_HORIZONTAL = 2;

    public static final int LAUNCH_VERTICAL = 0;
    public static final int LAUNCH_HORIZONTAL = 1;
    public static final int LAUNCH_LAST = 2;

    public static final int DOCK_AUTO = 0;
    public static final int DOCK_ALWAYS = 1;
    public static final int DOCK_HIDDEN = 2;

    public static final int GLASS_TRANSLUCENT = 0;
    public static final int GLASS_BALANCED = 1;
    public static final int GLASS_FROSTED = 2;
    public static final int GLASS_SOLID = 3;

    public static final int MOTION_BOUNCY = 0;
    public static final int MOTION_FLUID = 1;
    public static final int MOTION_SNAPPY = 2;
    public static final int MOTION_REDUCED = 3;

    public static final int THEME_CRIMSON = 0;
    public static final int THEME_BLUE = 1;
    public static final int THEME_EMERALD = 2;
    public static final int THEME_MONO = 3;
    public static final int THEME_CINEMA_VAULT = 4;
    public static final int THEME_VISION_GLASS = 5;
    public static final int THEME_EDITORIAL_LIGHT = 6;
    public static final int THEME_COUNT = 7;

    public static boolean isLightTheme(int theme) {
        return theme == THEME_EDITORIAL_LIGHT;
    }

    /** Quick Light/Dark switch pairing Editorial Light ↔ Cinema Vault. */
    public static int toggleLightDarkTheme(int curTheme) {
        return isLightTheme(curTheme) ? THEME_CINEMA_VAULT : THEME_EDITORIAL_LIGHT;
    }

    public static String[] themeLabels() {
        String[] out = new String[THEME_COUNT];
        for (int i = 0; i < THEME_COUNT; i++) out[i] = themeLabel(i);
        return out;
    }

    public static final class Playlist {
        public final String id;
        public final String name;
        public final List<String> clipKeys;

        public Playlist(String id, String name, List<String> clipKeys) {
            this.id = id;
            this.name = name;
            this.clipKeys = new ArrayList<>(clipKeys == null ? Collections.emptyList() : clipKeys);
        }
    }

    public static final class FolderEntry {
        public final String name;
        public final int count;

        public FolderEntry(String name, int count) {
            this.name = name;
            this.count = count;
        }
    }

    private static final String PREFS = "shorts_prefs";
    private static final String K_SOURCES = "sources";
    private static final String K_PLAYLISTS = "playlists_json";
    private static final String K_MODE = "mode";
    private static final String K_FOLDER = "folder";
    private static final String K_PLAYLIST_ID = "playlist_id";
    private static final String K_MUTED = "muted";
    private static final String K_SHUFFLE = "shuffle";
    private static final String K_LOOP = "loop";
    private static final String K_VFILTER = "vfilter";
    private static final String K_SMOOTH60 = "smooth60";
    private static final String K_HORIZONTAL = "horizontal_mode";
    private static final String K_INCLUDE_SAMPLES = "include_samples";
    private static final String K_LAST_KEY = "last_key";
    private static final String K_LAST_POS = "last_pos";
    private static final String K_SWAP_PAGES = "swap_pages";
    private static final String K_LAUNCH_PAGE = "launch_page";
    private static final String K_AUTO_SPLIT = "auto_split_orient";
    private static final String K_DOCK_MODE = "dock_mode";
    private static final String K_GLASS_LEVEL = "glass_level";
    private static final String K_MOTION_MODE = "motion_mode";
    private static final String K_ACCENT_THEME = "accent_theme";
    private static final String K_HAPTICS = "haptics_enabled";
    private static final String K_LAST_PAGE = "last_page";
    private static final String K_DISPLAY_SCALE = "display_scale_pct";
    private static final String K_BG_PLAY = "bg_play_enabled";
    private static final String K_PIP = "pip_enabled";
    private static final String K_RESUME_MAP = "resume_map";
    private static final String K_SPEED = "playback_speed";
    private static final String K_SHORTS_COVER = "shorts_cover";
    private static final String K_WIDE_COVER = "wide_cover";
    private static final String K_MEDIA_STORE = "media_store_scan";

    private final SharedPreferences prefs;

    public FeedStore(Context context) {
        this.prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String filterLabel(int vfilter) {
        switch (vfilter) {
            case VFILTER_HD: return "HD";
            case VFILTER_VIVID: return "High Sat";
            case VFILTER_HD_VIVID: return "HD + Sat";
            default: return "Off";
        }
    }

    public static String glassLabel(int level) {
        switch (level) {
            case GLASS_TRANSLUCENT: return "Translucent";
            case GLASS_FROSTED: return "Frosted";
            case GLASS_SOLID: return "Solid";
            default: return "Balanced";
        }
    }

    public static String motionLabel(int mode) {
        switch (mode) {
            case MOTION_BOUNCY: return "Bouncy";
            case MOTION_SNAPPY: return "Snappy";
            case MOTION_REDUCED: return "Reduced";
            default: return "Fluid";
        }
    }

    public static String themeLabel(int theme) {
        switch (theme) {
            case THEME_BLUE: return "iOS Blue";
            case THEME_EMERALD: return "Emerald";
            case THEME_MONO: return "Mono";
            case THEME_CINEMA_VAULT: return "Cinema Vault";
            case THEME_VISION_GLASS: return "visionOS Glass";
            case THEME_EDITORIAL_LIGHT: return "Editorial Light";
            default: return "Crimson";
        }
    }

    public static String launchLabel(int mode) {
        switch (mode) {
            case LAUNCH_HORIZONTAL: return "Horizontal";
            case LAUNCH_LAST: return "Remember last";
            default: return "Vertical";
        }
    }

    public static String dockLabel(int mode) {
        switch (mode) {
            case DOCK_ALWAYS: return "Always";
            case DOCK_HIDDEN: return "Hidden";
            default: return "Auto";
        }
    }

    public static List<Clip> filterByOrientation(List<Clip> clips, int orient) {
        List<Clip> out = new ArrayList<>();
        if (clips == null) return out;
        if (orient == ORIENT_ALL) {
            out.addAll(clips);
            return out;
        }
        for (Clip c : clips) {
            boolean isVertical = c.displayHeight() >= c.displayWidth();
            if (orient == ORIENT_VERTICAL && isVertical) out.add(c);
            else if (orient == ORIENT_HORIZONTAL && !isVertical) out.add(c);
        }
        return out;
    }

    /** Maps visual pager slots [0..3] to logical pages. Default: Library | Vertical | Horizontal | Settings. */
    public static int[] resolvePageOrder(boolean swap) {
        return swap
                ? new int[]{PAGE_SETTINGS, PAGE_HORIZONTAL, PAGE_VERTICAL, PAGE_LIBRARY}
                : new int[]{PAGE_LIBRARY, PAGE_VERTICAL, PAGE_HORIZONTAL, PAGE_SETTINGS};
    }

    public static int slotOfPage(int page, boolean swap) {
        int[] order = resolvePageOrder(swap);
        for (int i = 0; i < order.length; i++) {
            if (order[i] == page) return i;
        }
        return swap ? 2 : 1;
    }

    public static int effectiveLaunchPage(int launchPref, int lastPage) {
        if (launchPref == LAUNCH_HORIZONTAL) return PAGE_HORIZONTAL;
        if (launchPref == LAUNCH_LAST && lastPage == PAGE_HORIZONTAL) return PAGE_HORIZONTAL;
        return PAGE_VERTICAL;
    }

    /** Horizontal recommendations ordered strictly: (1) Same playlist, (2) Same folder, (3) Next folders. */
    public static List<RecSection> buildHorizontalRecommendations(
            Clip current, List<Clip> allClips, List<Playlist> playlists, String activePlaylistId) {
        List<RecSection> sections = new ArrayList<>();
        List<Clip> horiz = filterByOrientation(allClips, ORIENT_HORIZONTAL);
        if (horiz.isEmpty()) return sections;

        Set<String> used = new HashSet<>();
        if (current != null) used.add(current.key);
        Map<String, Clip> byKey = new LinkedHashMap<>();
        for (Clip c : horiz) byKey.put(c.key, c);

        // 1. Same playlist (active playlist if matches, otherwise first playlist containing current clip)
        Playlist matched = null;
        if (playlists != null) {
            if (activePlaylistId != null && !activePlaylistId.isEmpty()) {
                for (Playlist p : playlists) {
                    if (activePlaylistId.equals(p.id)) { matched = p; break; }
                }
            }
            if (matched == null && current != null) {
                for (Playlist p : playlists) {
                    if (p.clipKeys.contains(current.key)) { matched = p; break; }
                }
            }
        }
        if (matched != null) {
            List<Clip> plClips = new ArrayList<>();
            for (String k : matched.clipKeys) {
                Clip c = byKey.get(k);
                if (c != null && used.add(c.key)) plClips.add(c);
            }
            if (!plClips.isEmpty()) sections.add(new RecSection("Same playlist · " + matched.name, plClips));
        }

        // 2. Same folder
        if (current != null && !current.sourceName.isEmpty()) {
            List<Clip> folderClips = new ArrayList<>();
            for (Clip c : horiz) {
                if (current.sourceName.equals(c.sourceName) && used.add(c.key)) folderClips.add(c);
            }
            if (!folderClips.isEmpty()) sections.add(new RecSection("More from " + current.sourceName, folderClips));
        }

        // 3. Remaining horizontal clips from next folders (sorted alpha by folder)
        List<Clip> otherClips = new ArrayList<>();
        for (Clip c : horiz) {
            if (used.add(c.key)) otherClips.add(c);
        }
        Collections.sort(otherClips, (a, b) -> a.sourceName.compareToIgnoreCase(b.sourceName));
        if (!otherClips.isEmpty()) sections.add(new RecSection("More folders", otherClips));
        return sections;
    }

    public static boolean shouldInterpolate(boolean enabled, float sourceFps) {
        return enabled && sourceFps > 1f && sourceFps < 50f;
    }

    public static float computeBlendAlpha(long elapsedNs, float sourceFps) {
        if (elapsedNs <= 0L || sourceFps <= 1f) return 1f;
        double periodNs = 1_000_000_000.0 / Math.max(15f, Math.min(49f, sourceFps));
        double a = elapsedNs / periodNs;
        return (float) Math.max(0.0, Math.min(1.0, a));
    }

    public static List<FolderEntry> listFolders(List<Clip> all) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        if (all != null) {
            for (Clip c : all) {
                counts.put(c.sourceName, counts.getOrDefault(c.sourceName, 0) + 1);
            }
        }
        List<FolderEntry> out = new ArrayList<>();
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            out.add(new FolderEntry(e.getKey(), e.getValue()));
        }
        Collections.sort(out, (a, b) -> a.name.compareToIgnoreCase(b.name));
        return out;
    }

    public static List<Clip> buildQueue(List<Clip> all, int mode, String folder,
                                        Playlist playlist, boolean shuffle, long seed) {
        List<Clip> out = new ArrayList<>();
        if (all == null) return out;
        if (mode == MODE_FOLDER && folder != null && !folder.isEmpty()) {
            for (Clip c : all) {
                if (folder.equals(c.sourceName)) out.add(c);
            }
        } else if (mode == MODE_PLAYLIST && playlist != null) {
            Map<String, Clip> byKey = new LinkedHashMap<>();
            for (Clip c : all) byKey.put(c.key, c);
            for (String k : playlist.clipKeys) {
                Clip match = byKey.get(k);
                if (match != null) out.add(match);
            }
        } else {
            out.addAll(all);
        }
        if (shuffle && out.size() > 1) {
            Collections.shuffle(out, new Random(seed));
        }
        return out;
    }

    public static String serializePlaylists(List<Playlist> list) {
        StringBuilder sb = new StringBuilder();
        if (list != null) {
            for (Playlist p : list) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(enc(p.id)).append('\t').append(enc(p.name)).append('\t');
                for (int i = 0; i < p.clipKeys.size(); i++) {
                    if (i > 0) sb.append(',');
                    sb.append(enc(p.clipKeys.get(i)));
                }
            }
        }
        return sb.toString();
    }

    public static List<Playlist> parsePlaylists(String raw) {
        List<Playlist> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n")) {
            if (line.isEmpty()) continue;
            String[] parts = line.split("\t", -1);
            if (parts.length < 2) continue;
            String id = dec(parts[0]);
            String name = dec(parts[1]);
            if (id.isEmpty()) continue;
            List<String> keys = new ArrayList<>();
            if (parts.length >= 3 && !parts[2].isEmpty()) {
                for (String k : parts[2].split(",")) {
                    String dk = dec(k);
                    if (!dk.isEmpty()) keys.add(dk);
                }
            }
            out.add(new Playlist(id, name.isEmpty() ? "Playlist" : name, keys));
        }
        return out;
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s == null ? "" : s, "UTF-8"); }
        catch (Throwable ignored) { return ""; }
    }

    private static String dec(String s) {
        try { return URLDecoder.decode(s == null ? "" : s, "UTF-8"); }
        catch (Throwable ignored) { return ""; }
    }

    public List<String> getSources() {
        Set<String> set = prefs.getStringSet(K_SOURCES, Collections.emptySet());
        List<String> list = new ArrayList<>(set == null ? Collections.emptySet() : set);
        Collections.sort(list);
        return list;
    }

    public void addSource(String uriString) {
        if (uriString == null || uriString.isEmpty()) return;
        Set<String> next = new HashSet<>(getSources());
        next.add(uriString);
        prefs.edit().putStringSet(K_SOURCES, next).apply();
    }

    public void clearAll() {
        prefs.edit()
                .remove(K_SOURCES)
                .remove(K_PLAYLISTS)
                .remove(K_FOLDER)
                .remove(K_PLAYLIST_ID)
                .remove(K_LAST_KEY)
                .remove(K_LAST_POS)
                .putInt(K_MODE, MODE_ALL)
                .putBoolean(K_INCLUDE_SAMPLES, true)
                .apply();
    }

    public List<Playlist> getPlaylists() {
        return parsePlaylists(prefs.getString(K_PLAYLISTS, ""));
    }

    public Playlist findPlaylist(String id) {
        if (id == null || id.isEmpty()) return null;
        for (Playlist p : getPlaylists()) {
            if (id.equals(p.id)) return p;
        }
        return null;
    }

    public Playlist createPlaylist(String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) name = "Playlist " + (getPlaylists().size() + 1);
        List<Playlist> all = getPlaylists();
        Playlist p = new Playlist("pl_" + System.currentTimeMillis() + "_" + all.size(), name, Collections.emptyList());
        all.add(p);
        prefs.edit().putString(K_PLAYLISTS, serializePlaylists(all)).apply();
        return p;
    }

    public void deletePlaylist(String id) {
        List<Playlist> all = getPlaylists();
        all.removeIf(p -> p.id.equals(id));
        SharedPreferences.Editor ed = prefs.edit().putString(K_PLAYLISTS, serializePlaylists(all));
        if (id != null && id.equals(getActivePlaylistId())) {
            ed.putInt(K_MODE, MODE_ALL).remove(K_PLAYLIST_ID);
        }
        ed.apply();
    }

    public boolean toggleClipInPlaylist(String playlistId, String clipKey) {
        List<Playlist> all = getPlaylists();
        boolean added = false;
        for (Playlist p : all) {
            if (p.id.equals(playlistId)) {
                if (p.clipKeys.contains(clipKey)) {
                    p.clipKeys.remove(clipKey);
                    added = false;
                } else {
                    p.clipKeys.add(clipKey);
                    added = true;
                }
                break;
            }
        }
        prefs.edit().putString(K_PLAYLISTS, serializePlaylists(all)).apply();
        return added;
    }

    public int getMode() { return prefs.getInt(K_MODE, MODE_ALL); }
    public String getActiveFolder() { return prefs.getString(K_FOLDER, ""); }
    public String getActivePlaylistId() { return prefs.getString(K_PLAYLIST_ID, ""); }

    public void selectAll() {
        prefs.edit().putInt(K_MODE, MODE_ALL).apply();
    }

    public void selectFolder(String folder) {
        prefs.edit().putInt(K_MODE, MODE_FOLDER).putString(K_FOLDER, folder == null ? "" : folder).apply();
    }

    public void selectPlaylist(String id) {
        prefs.edit().putInt(K_MODE, MODE_PLAYLIST).putString(K_PLAYLIST_ID, id == null ? "" : id).apply();
    }

    public boolean isMuted() { return prefs.getBoolean(K_MUTED, false); }
    public void setMuted(boolean v) { prefs.edit().putBoolean(K_MUTED, v).apply(); }

    public boolean isShuffle() { return prefs.getBoolean(K_SHUFFLE, false); }
    public void setShuffle(boolean v) { prefs.edit().putBoolean(K_SHUFFLE, v).apply(); }

    public boolean isLoopCurrent() { return prefs.getBoolean(K_LOOP, true); }
    public void setLoopCurrent(boolean v) { prefs.edit().putBoolean(K_LOOP, v).apply(); }

    public int getVideoFilter() { return prefs.getInt(K_VFILTER, VFILTER_OFF); }
    public void setVideoFilter(int f) { prefs.edit().putInt(K_VFILTER, f).apply(); }

    public boolean isSmooth60() { return prefs.getBoolean(K_SMOOTH60, false); }
    public void setSmooth60(boolean v) { prefs.edit().putBoolean(K_SMOOTH60, v).apply(); }

    public boolean isHorizontalMode() { return prefs.getBoolean(K_HORIZONTAL, false); }
    public void setHorizontalMode(boolean v) { prefs.edit().putBoolean(K_HORIZONTAL, v).apply(); }

    public boolean includeSamples() { return prefs.getBoolean(K_INCLUDE_SAMPLES, true); }
    public void setIncludeSamples(boolean v) { prefs.edit().putBoolean(K_INCLUDE_SAMPLES, v).apply(); }

    public String getLastKey() { return prefs.getString(K_LAST_KEY, ""); }
    public long getLastPosMs() { return prefs.getLong(K_LAST_POS, 0L); }
    public void savePosition(String key, long posMs) {
        prefs.edit().putString(K_LAST_KEY, key == null ? "" : key).putLong(K_LAST_POS, Math.max(0L, posMs)).apply();
    }

    public boolean isSwapPages() { return prefs.getBoolean(K_SWAP_PAGES, false); }
    public void setSwapPages(boolean v) { prefs.edit().putBoolean(K_SWAP_PAGES, v).apply(); }

    public int getLaunchPage() { return prefs.getInt(K_LAUNCH_PAGE, LAUNCH_VERTICAL); }
    public void setLaunchPage(int v) { prefs.edit().putInt(K_LAUNCH_PAGE, v).apply(); }

    public boolean isAutoSplitOrient() { return prefs.getBoolean(K_AUTO_SPLIT, true); }
    public void setAutoSplitOrient(boolean v) { prefs.edit().putBoolean(K_AUTO_SPLIT, v).apply(); }

    public int getDockMode() { return prefs.getInt(K_DOCK_MODE, DOCK_AUTO); }
    public void setDockMode(int v) { prefs.edit().putInt(K_DOCK_MODE, v).apply(); }

    public int getGlassLevel() { return prefs.getInt(K_GLASS_LEVEL, GLASS_BALANCED); }
    public void setGlassLevel(int v) { prefs.edit().putInt(K_GLASS_LEVEL, v).apply(); }

    public int getMotionMode() { return prefs.getInt(K_MOTION_MODE, MOTION_FLUID); }
    public void setMotionMode(int v) { prefs.edit().putInt(K_MOTION_MODE, v).apply(); }

    public int getAccentTheme() { return prefs.getInt(K_ACCENT_THEME, THEME_EDITORIAL_LIGHT); }
    public void setAccentTheme(int v) { prefs.edit().putInt(K_ACCENT_THEME, v).apply(); }

    public boolean isHapticsEnabled() { return prefs.getBoolean(K_HAPTICS, true); }
    public void setHapticsEnabled(boolean v) { prefs.edit().putBoolean(K_HAPTICS, v).apply(); }

    public int getLastPage() { return prefs.getInt(K_LAST_PAGE, PAGE_VERTICAL); }
    public void setLastPage(int v) { prefs.edit().putInt(K_LAST_PAGE, v).apply(); }

    public int getDisplayScalePct() { return prefs.getInt(K_DISPLAY_SCALE, 100); }
    public void setDisplayScalePct(int pct) { prefs.edit().putInt(K_DISPLAY_SCALE, pct).apply(); }

    public static String speedLabel(float speed) {
        if (Math.abs(speed - Math.round(speed)) < 0.01f) return Math.round(speed) + "×";
        if (Math.abs(speed - 0.75f) < 0.01f || Math.abs(speed - 1.25f) < 0.01f) return String.format(java.util.Locale.US, "%.2f×", speed);
        return String.format(java.util.Locale.US, "%.1f×", speed);
    }

    public static String serializeResumeMap(Map<String, Long> map) {
        StringBuilder sb = new StringBuilder();
        if (map != null) {
            for (Map.Entry<String, Long> e : map.entrySet()) {
                if (e.getKey() == null || e.getKey().isEmpty() || e.getValue() == null || e.getValue() <= 0L) continue;
                if (sb.length() > 0) sb.append('\n');
                sb.append(enc(e.getKey())).append('\t').append(e.getValue());
            }
        }
        return sb.toString();
    }

    public static Map<String, Long> parseResumeMap(String raw) {
        Map<String, Long> out = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n")) {
            if (line.isEmpty()) continue;
            String[] parts = line.split("\t", -1);
            if (parts.length < 2) continue;
            String k = dec(parts[0]);
            if (k.isEmpty()) continue;
            try {
                long v = Long.parseLong(parts[1]);
                if (v > 0L) out.put(k, v);
            } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    public static Map<String, Long> updateResumeMap(Map<String, Long> existing, String key, long posMs, long durMs) {
        Map<String, Long> next = new LinkedHashMap<>();
        if (existing != null) next.putAll(existing);
        if (key == null || key.isEmpty()) return next;
        next.remove(key); // Move to most-recent end on re-insert
        boolean finished = durMs > 2000L && posMs >= Math.round(durMs * 0.92);
        if (posMs >= 1000L && !finished) {
            next.put(key, posMs);
        }
        while (next.size() > MAX_RESUME_ENTRIES) {
            String firstKey = next.keySet().iterator().next();
            next.remove(firstKey);
        }
        return next;
    }

    public static List<Clip> continueWatching(List<Clip> allClips, Map<String, Long> resumeMap, int maxCount) {
        List<Clip> out = new ArrayList<>();
        if (allClips == null || resumeMap == null || resumeMap.isEmpty() || maxCount <= 0) return out;
        Map<String, Clip> byKey = new LinkedHashMap<>();
        for (Clip c : allClips) byKey.put(c.key, c);
        List<String> keys = new ArrayList<>(resumeMap.keySet());
        for (int i = keys.size() - 1; i >= 0 && out.size() < maxCount; i--) {
            Clip c = byKey.get(keys.get(i));
            if (c != null) out.add(c);
        }
        return out;
    }

    public boolean isBgPlayEnabled() { return prefs.getBoolean(K_BG_PLAY, true); }
    public void setBgPlayEnabled(boolean v) { prefs.edit().putBoolean(K_BG_PLAY, v).apply(); }

    public boolean isPipEnabled() { return prefs.getBoolean(K_PIP, true); }
    public void setPipEnabled(boolean v) { prefs.edit().putBoolean(K_PIP, v).apply(); }

    public Map<String, Long> getResumeMap() {
        return parseResumeMap(prefs.getString(K_RESUME_MAP, ""));
    }

    public long getClipPosition(String key) {
        if (key == null || key.isEmpty()) return 0L;
        Long v = getResumeMap().get(key);
        return v == null ? 0L : v;
    }

    public void saveClipPosition(String key, long posMs, long durMs) {
        Map<String, Long> updated = updateResumeMap(getResumeMap(), key, posMs, durMs);
        prefs.edit()
                .putString(K_RESUME_MAP, serializeResumeMap(updated))
                .putString(K_LAST_KEY, key == null ? "" : key)
                .putLong(K_LAST_POS, Math.max(0L, posMs))
                .apply();
    }

    public float getPlaybackSpeed() { return prefs.getFloat(K_SPEED, 1.0f); }
    public void setPlaybackSpeed(float s) { prefs.edit().putFloat(K_SPEED, Math.max(0.5f, Math.min(2.5f, s))).apply(); }

    public boolean isShortsCover() { return prefs.getBoolean(K_SHORTS_COVER, true); }
    public void setShortsCover(boolean v) { prefs.edit().putBoolean(K_SHORTS_COVER, v).apply(); }

    public boolean isWideCover() { return prefs.getBoolean(K_WIDE_COVER, false); }
    public void setWideCover(boolean v) { prefs.edit().putBoolean(K_WIDE_COVER, v).apply(); }

    public boolean isMediaStoreScanEnabled() { return prefs.getBoolean(K_MEDIA_STORE, false); }
    public void setMediaStoreScanEnabled(boolean v) { prefs.edit().putBoolean(K_MEDIA_STORE, v).apply(); }
}
