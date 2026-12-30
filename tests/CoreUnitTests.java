import io.github.mohit0011.aspect.Clip;
import io.github.mohit0011.aspect.CodecSelector;
import io.github.mohit0011.aspect.FeedStore;
import io.github.mohit0011.aspect.SubtitleParser;
import io.github.mohit0011.aspect.PlaybackStats;
import io.github.mohit0011.aspect.Spring;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class CoreUnitTests {
    private static int passed = 0;

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAIL: " + msg);
        passed++;
    }

    private static void checkEq(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("FAIL: " + msg + " | expected=" + expected + " actual=" + actual);
        }
        passed++;
    }

    public static void main(String[] args) {
        testRotated4kClip();
        testCoverAlwaysFillsScreen();
        testSpecBadges();
        testCodecSelectorRanking();
        testPlaybackStats();
        testFoldersAndPlaylistsQueue();
        testFilterLabels();
        testSmooth60Math();
        testSpringPhysics();
        testOrientationAndPagerMapping();
        testHorizontalRecommendations();
        testPlayerWithContent();
        testThemesCatalog();
        testResumeAndSubtitles();
        System.out.println("PASS: " + passed + " assertions passed.");
    }

    private static void testPlayerWithContent() {
        int shorts = FeedStore.PAGE_VERTICAL, wide = FeedStore.PAGE_HORIZONTAL;
        for (int pref : new int[]{shorts, wide}) {
            checkEq(shorts, FeedStore.playerWithContent(pref, false, false), "empty library shows picker");
            checkEq(shorts, FeedStore.playerWithContent(pref, true, false), "portrait only");
            checkEq(wide, FeedStore.playerWithContent(pref, false, true), "landscape only");
            checkEq(pref, FeedStore.playerWithContent(pref, true, true), "honor preferred player");
        }
    }

    private static void testRotated4kClip() {
        Clip c = new Clip("k1", "file:///a.mp4", "4k_rot", "Camera", 10_000_000L, 4000L,
                3840, 2160, 59.94f, 90, "video/avc", true);
        checkEq(2160, c.displayWidth(), "rotation 90 swaps width");
        checkEq(3840, c.displayHeight(), "rotation 90 swaps height");
        checkEq("4K 60", c.specBadge(), "rotated 4K 59.94fps badge");
        check(c.hasAudio, "hasAudio true");
    }

    private static void testCoverAlwaysFillsScreen() {
        Clip land = new Clip("k2", "file:///b.mp4", "wide", "Movies", 1L, 1000L,
                1920, 1080, 30f, 0, "video/avc", false);
        int[] cover = land.computeFittedBounds(540, 1080, true);
        checkEq(1920, cover[0], "landscape cover fills height -> width 1920");
        checkEq(1080, cover[1], "landscape cover fills height -> height 1080");
        check(!land.hasAudio, "silent clip hasAudio false");

        Clip sq = new Clip("k3", "file:///c.mp4", "sq", "Movies", 1L, 1000L,
                720, 720, 30f, 0, "video/avc");
        int[] sqCover = sq.computeFittedBounds(540, 1080, true);
        checkEq(1080, sqCover[0], "square cover width 1080");
        checkEq(1080, sqCover[1], "square cover height 1080");
    }

    private static void testSpecBadges() {
        Clip fhd = new Clip("a", "u", "f", "s", 1L, 1000L, 1080, 1920, 60f, 0, "video/avc");
        checkEq("1080p 60", fhd.specBadge(), "1080p 60 badge");
        Clip hevc = new Clip("c", "u", "e", "s", 1L, 1000L, 2160, 3840, 60f, 0, "video/hevc");
        checkEq("HEVC", hevc.codecLabel(), "HEVC label");
        checkEq("0:04", Clip.formatDuration(4000L), "format 4s");
        checkEq("1:05", Clip.formatDuration(65000L), "format 65s");
    }

    private static void testCodecSelectorRanking() {
        CodecSelector.Candidate sw = new CodecSelector.Candidate(
                "c2.android.avc.decoder", "video/avc", false, true, 4096, 4096, 1000000, 60);
        CodecSelector.Candidate hwSmall = new CodecSelector.Candidate(
                "c2.vendor.avc.1080", "video/avc", true, false, 1920, 1080, 500000, 60);
        CodecSelector.Candidate hw4k = new CodecSelector.Candidate(
                "c2.goldfish.h264.decoder", "video/avc", true, false, 4096, 4096, 2073600, 480);
        List<CodecSelector.Candidate> ranked = CodecSelector.rank(
                Arrays.asList(sw, hwSmall, hw4k), "video/avc", 2160, 3840, 60f);
        checkEq("c2.goldfish.h264.decoder", ranked.get(0).name, "picks HW 4K60 decoder first");
        checkEq("c2.android.avc.decoder", ranked.get(1).name, "prefers 4K SW over under-sized 1080 HW");
        checkEq("c2.vendor.avc.1080", ranked.get(2).name, "keeps fallback candidate last");
    }

    private static void testPlaybackStats() {
        PlaybackStats stats = new PlaybackStats();
        stats.setSource("c2.goldfish.h264.decoder", true, false, 2160, 3840, 60f);
        long t = 1_000_000_000L;
        for (int i = 0; i < 61; i++) stats.recordFrame(t + i * 16_666_667L);
        stats.recordDrop();
        PlaybackStats.Snapshot snap = stats.snapshot();
        check(snap.renderedFps >= 58f && snap.renderedFps <= 62f, "rolling fps near 60");
        checkEq(1, snap.droppedFrames, "drop count 1");
    }

    private static void testFoldersAndPlaylistsQueue() {
        Clip c1 = new Clip("1", "u1", "one", "Camera", 1L, 1000L, 720, 1280, 30f, 0, "video/avc");
        Clip c2 = new Clip("2", "u2", "two", "AspectTest", 1L, 1000L, 720, 1280, 30f, 0, "video/avc");
        Clip c3 = new Clip("3", "u3", "three", "AspectTest", 1L, 1000L, 720, 1280, 30f, 0, "video/avc");
        List<Clip> all = Arrays.asList(c1, c2, c3);

        List<FeedStore.FolderEntry> folders = FeedStore.listFolders(all);
        checkEq(2, folders.size(), "two unique folders");
        checkEq("AspectTest", folders.get(0).name, "folders sorted alpha");
        checkEq(2, folders.get(0).count, "AspectTest count 2");

        List<Clip> allQ = FeedStore.buildQueue(all, FeedStore.MODE_ALL, "", null, false, 1L);
        checkEq(3, allQ.size(), "MODE_ALL returns all 3");

        List<Clip> folderQ = FeedStore.buildQueue(all, FeedStore.MODE_FOLDER, "AspectTest", null, false, 1L);
        checkEq(2, folderQ.size(), "MODE_FOLDER filters to AspectTest");
        checkEq("2", folderQ.get(0).key, "folder order preserved");

        FeedStore.Playlist pl = new FeedStore.Playlist("p1", "Favs", Arrays.asList("3", "missing", "1"));
        List<Clip> plQ = FeedStore.buildQueue(all, FeedStore.MODE_PLAYLIST, "", pl, false, 1L);
        checkEq(2, plQ.size(), "MODE_PLAYLIST ignores missing key");
        checkEq("3", plQ.get(0).key, "playlist keeps user order");

        String json = FeedStore.serializePlaylists(Collections.singletonList(pl));
        List<FeedStore.Playlist> parsed = FeedStore.parsePlaylists(json);
        checkEq(1, parsed.size(), "playlist JSON roundtrip count");
        checkEq("Favs", parsed.get(0).name, "playlist JSON name");
        checkEq(3, parsed.get(0).clipKeys.size(), "playlist JSON keys");
    }

    private static void testFilterLabels() {
        checkEq("Off", FeedStore.filterLabel(FeedStore.VFILTER_OFF), "filter off label");
        checkEq("HD", FeedStore.filterLabel(FeedStore.VFILTER_HD), "filter hd label");
        checkEq("High Sat", FeedStore.filterLabel(FeedStore.VFILTER_VIVID), "filter vivid label");
        checkEq("HD + Sat", FeedStore.filterLabel(FeedStore.VFILTER_HD_VIVID), "filter hd+sat label");
    }

    private static void testSmooth60Math() {
        check(FeedStore.shouldInterpolate(true, 30f), "interpolates 30fps when enabled");
        check(FeedStore.shouldInterpolate(true, 24f), "interpolates 24fps when enabled");
        check(!FeedStore.shouldInterpolate(true, 60f), "skips native 60fps");
        check(!FeedStore.shouldInterpolate(true, 50f), "skips 50fps");
        check(!FeedStore.shouldInterpolate(false, 30f), "skips when disabled");
        checkEq(1f, FeedStore.computeBlendAlpha(0L, 30f), "zero elapsed returns full current frame");
        float mid = FeedStore.computeBlendAlpha(16_666_667L, 30f);
        check(mid > 0.45f && mid < 0.55f, "half-period at 30fps near 0.5: " + mid);
        checkEq(1f, FeedStore.computeBlendAlpha(50_000_000L, 30f), "clamps blend alpha to 1.0");
    }

    private static void testSpringPhysics() {
        Spring.Params bouncy = Spring.forMotion(FeedStore.MOTION_BOUNCY);
        Spring.State s = new Spring.State(0f, 0f);
        float maxSeen = 0f;
        boolean settled = false;
        for (int i = 0; i < 120; i++) {
            settled = Spring.step(s, 1000f, bouncy, 1f / 60f, 0.75f, 18f);
            if (s.pos > maxSeen) maxSeen = s.pos;
            if (settled) break;
        }
        check(settled, "bouncy spring settles within 2s");
        check(maxSeen > 1020f, "bouncy spring overshoots target: " + maxSeen);
        checkEq(1000f, s.pos, "bouncy spring snaps exactly to target");

        Spring.Params snappy = Spring.forMotion(FeedStore.MOTION_SNAPPY);
        Spring.State s2 = new Spring.State(0f, 0f);
        float snappyMax = 0f;
        for (int i = 0; i < 120; i++) {
            boolean done = Spring.step(s2, 1000f, snappy, 1f / 60f, 0.75f, 18f);
            if (s2.pos > snappyMax) snappyMax = s2.pos;
            if (done) break;
        }
        check(snappyMax < maxSeen, "snappy spring overshoots less than bouncy");

        Spring.Params red = Spring.forMotion(FeedStore.MOTION_REDUCED);
        Spring.State s3 = new Spring.State(0f, 500f);
        check(Spring.step(s3, 100f, red, 1f / 60f, 0.5f, 10f), "reduced motion settles instantly");
        checkEq(100f, s3.pos, "reduced motion hits target");

        // Large dt clamp must not explode
        Spring.State s4 = new Spring.State(0f, 0f);
        Spring.step(s4, 100f, bouncy, 5.0f, 0.5f, 10f);
        check(Float.isFinite(s4.pos) && Math.abs(s4.pos) < 500f, "dt clamped prevents explosion");
    }

    private static void testOrientationAndPagerMapping() {
        Clip port = new Clip("p", "u1", "p", "Camera", 1L, 1000L, 1080, 1920, 60f, 0, "video/avc");
        Clip land = new Clip("l", "u2", "l", "Horizontal", 1L, 1000L, 1920, 1080, 60f, 0, "video/avc");
        Clip rot = new Clip("r", "u3", "r", "Camera", 1L, 1000L, 3840, 2160, 60f, 90, "video/avc");
        List<Clip> all = Arrays.asList(port, land, rot);

        List<Clip> verts = FeedStore.filterByOrientation(all, FeedStore.ORIENT_VERTICAL);
        checkEq(2, verts.size(), "vertical includes portrait and 90-rotated 4K");
        List<Clip> horiz = FeedStore.filterByOrientation(all, FeedStore.ORIENT_HORIZONTAL);
        checkEq(1, horiz.size(), "horizontal includes only landscape");
        checkEq("l", horiz.get(0).key, "horizontal clip key");

        int[] defOrder = FeedStore.resolvePageOrder(false);
        checkEq(4, defOrder.length, "4-pane pager");
        checkEq(FeedStore.PAGE_LIBRARY, defOrder[0], "default slot 0 is Library");
        checkEq(FeedStore.PAGE_VERTICAL, defOrder[1], "default slot 1 is Vertical");
        checkEq(FeedStore.PAGE_HORIZONTAL, defOrder[2], "default slot 2 is Horizontal");
        checkEq(FeedStore.PAGE_SETTINGS, defOrder[3], "default slot 3 is Settings");
        checkEq(0, FeedStore.slotOfPage(FeedStore.PAGE_LIBRARY, false), "Library slot 0 default");
        checkEq(3, FeedStore.slotOfPage(FeedStore.PAGE_SETTINGS, false), "Settings slot 3 default");

        int[] swapOrder = FeedStore.resolvePageOrder(true);
        checkEq(FeedStore.PAGE_SETTINGS, swapOrder[0], "swapped slot 0 is Settings");
        checkEq(FeedStore.PAGE_HORIZONTAL, swapOrder[1], "swapped slot 1 is Horizontal");
        checkEq(FeedStore.PAGE_VERTICAL, swapOrder[2], "swapped slot 2 is Vertical");
        checkEq(FeedStore.PAGE_LIBRARY, swapOrder[3], "swapped slot 3 is Library");
        checkEq(0, FeedStore.slotOfPage(FeedStore.PAGE_SETTINGS, true), "Settings slot 0 swapped");

        checkEq(FeedStore.PAGE_VERTICAL, FeedStore.effectiveLaunchPage(FeedStore.LAUNCH_VERTICAL, FeedStore.PAGE_HORIZONTAL), "launch vertical");
        checkEq(FeedStore.PAGE_HORIZONTAL, FeedStore.effectiveLaunchPage(FeedStore.LAUNCH_HORIZONTAL, FeedStore.PAGE_VERTICAL), "launch horizontal");
        checkEq(FeedStore.PAGE_HORIZONTAL, FeedStore.effectiveLaunchPage(FeedStore.LAUNCH_LAST, FeedStore.PAGE_HORIZONTAL), "launch remember horizontal");
        checkEq(FeedStore.PAGE_VERTICAL, FeedStore.effectiveLaunchPage(FeedStore.LAUNCH_LAST, FeedStore.PAGE_SETTINGS), "never launch stuck on settings");
    }

    private static void testHorizontalRecommendations() {
        Clip h1 = new Clip("h1", "u1", "h1", "Alpha", 1L, 1000L, 1920, 1080, 60f, 0, "video/avc");
        Clip h2 = new Clip("h2", "u2", "h2", "Alpha", 1L, 1000L, 1920, 1080, 60f, 0, "video/avc");
        Clip h3 = new Clip("h3", "u3", "h3", "Beta", 1L, 1000L, 1920, 1080, 60f, 0, "video/avc");
        Clip h4 = new Clip("h4", "u4", "h4", "Gamma", 1L, 1000L, 1920, 1080, 60f, 0, "video/avc");
        Clip v1 = new Clip("v1", "u5", "v1", "Alpha", 1L, 1000L, 1080, 1920, 60f, 0, "video/avc");
        List<Clip> all = Arrays.asList(h1, h2, h3, h4, v1);

        FeedStore.Playlist pl = new FeedStore.Playlist("p1", "WideMix", Arrays.asList("h1", "h3", "v1"));
        List<FeedStore.RecSection> recs = FeedStore.buildHorizontalRecommendations(h1, all, Collections.singletonList(pl), "p1");
        checkEq(3, recs.size(), "3 rec sections: playlist, folder, other folders");
        check(recs.get(0).title.startsWith("Same playlist"), "section 0 is same playlist");
        checkEq(1, recs.get(0).clips.size(), "playlist excludes current h1 and vertical v1");
        checkEq("h3", recs.get(0).clips.get(0).key, "playlist includes h3");
        checkEq("More from Alpha", recs.get(1).title, "section 1 is same folder");
        checkEq("h2", recs.get(1).clips.get(0).key, "same folder includes h2");
        checkEq("More folders", recs.get(2).title, "section 2 is other folders");
        checkEq("h4", recs.get(2).clips.get(0).key, "other folders includes h4 without duplicates");
    }

    private static void testThemesCatalog() {
        checkEq(7, FeedStore.THEME_COUNT, "7 themes total");
        String[] labels = FeedStore.themeLabels();
        checkEq(7, labels.length, "themeLabels count matches THEME_COUNT");
        checkEq("Cinema Vault", FeedStore.themeLabel(FeedStore.THEME_CINEMA_VAULT), "Cinema Vault label");
        checkEq("visionOS Glass", FeedStore.themeLabel(FeedStore.THEME_VISION_GLASS), "visionOS Glass label");
        checkEq("Editorial Light", FeedStore.themeLabel(FeedStore.THEME_EDITORIAL_LIGHT), "Editorial Light label");
        check(FeedStore.isLightTheme(FeedStore.THEME_EDITORIAL_LIGHT), "Editorial Light is light theme");
        check(!FeedStore.isLightTheme(FeedStore.THEME_CINEMA_VAULT), "Cinema Vault is dark theme");
        check(!FeedStore.isLightTheme(FeedStore.THEME_VISION_GLASS), "visionOS Glass is dark theme");
        checkEq(FeedStore.THEME_CINEMA_VAULT, FeedStore.toggleLightDarkTheme(FeedStore.THEME_EDITORIAL_LIGHT), "Light toggles to Cinema Vault");
        checkEq(FeedStore.THEME_EDITORIAL_LIGHT, FeedStore.toggleLightDarkTheme(FeedStore.THEME_CINEMA_VAULT), "Cinema Vault toggles to Editorial Light");
        checkEq(FeedStore.THEME_EDITORIAL_LIGHT, FeedStore.toggleLightDarkTheme(FeedStore.THEME_CRIMSON), "Other dark themes toggle to Editorial Light");
    }

    private static void testResumeAndSubtitles() {
        java.util.Map<String, Long> map = new java.util.LinkedHashMap<>();
        map = FeedStore.updateResumeMap(map, "c1", 5000L, 60000L);
        map = FeedStore.updateResumeMap(map, "c2", 12000L, 60000L);
        map = FeedStore.updateResumeMap(map, "c1", 8000L, 60000L);
        String raw = FeedStore.serializeResumeMap(map);
        java.util.Map<String, Long> parsed = FeedStore.parseResumeMap(raw);
        checkEq(2, parsed.size(), "resume map keeps 2 entries");
        checkEq(8000L, parsed.get("c1"), "resume map updates c1");
        parsed = FeedStore.updateResumeMap(parsed, "c2", 59000L, 60000L);
        checkEq(1, parsed.size(), "finished clip (>=92%) evicted from resume map");
        checkEq("1×", FeedStore.speedLabel(1.0f), "speed 1x label");
        checkEq("1.5×", FeedStore.speedLabel(1.5f), "speed 1.5x label");
        checkEq("0.75×", FeedStore.speedLabel(0.75f), "speed 0.75x label");

        Clip c1 = new Clip("c1", "u1", "One", "Camera", 1L, 60000L, 1080, 1920, 60f, 0, "video/avc");
        Clip c2 = new Clip("c2", "u2", "Two", "Camera", 1L, 60000L, 1080, 1920, 60f, 0, "video/avc");
        java.util.Map<String, Long> rm = FeedStore.updateResumeMap(null, "c2", 9000L, 60000L);
        rm = FeedStore.updateResumeMap(rm, "c1", 4000L, 60000L);
        List<Clip> cw = FeedStore.continueWatching(Arrays.asList(c1, c2), rm, 4);
        checkEq(2, cw.size(), "continue watching count");
        checkEq("c1", cw.get(0).key, "continue watching returns most recent first");

        String srt = "1\n00:00:01,500 --> 00:00:03,000\n<i>Hello</i> world\n\n2\n00:00:04,000 --> 00:00:06,500\nLine two\n";
        List<SubtitleParser.Cue> cues = SubtitleParser.parse(srt);
        checkEq(2, cues.size(), "SRT parses 2 cues");
        checkEq("Hello world", SubtitleParser.findCueText(cues, 2000L), "SRT strips HTML and matches midpoint");
        checkEq("", SubtitleParser.findCueText(cues, 3500L), "SRT returns empty between cues");

        String vtt = "WEBVTT\n\n00:01.000 --> 00:02.500\nShort VTT\n";
        List<SubtitleParser.Cue> vCues = SubtitleParser.parse(vtt);
        checkEq(1, vCues.size(), "VTT parses short MM:SS.mmm cue");
        checkEq("Short VTT", SubtitleParser.findCueText(vCues, 1500L), "VTT lookup matches");
    }
}
