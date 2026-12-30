/*
 * TODO Checklist — SubtitleParser (.srt & .vtt sidecar subtitles):
 * [x] Parse SRT (HH:MM:SS,mmm --> HH:MM:SS,mmm) and WebVTT (HH:MM:SS.mmm or MM:SS.mmm)
 * [x] Strip basic inline HTML tags (<i>, <b>, <u>, <font>)
 * [x] O(log n) binary-search cue lookup by playback timestamp (ms)
 */
package io.github.mohit0011.aspect;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SubtitleParser {
    public static final class Cue {
        public final long startMs;
        public final long endMs;
        public final String text;

        public Cue(long startMs, long endMs, String text) {
            this.startMs = startMs;
            this.endMs = endMs;
            this.text = text;
        }
    }

    private static final Pattern TIME_LINE = Pattern.compile(
            "(?:(\\d+):)?(\\d{2}):(\\d{2})[,.](\\d{3})\\s*-->\\s*(?:(\\d+):)?(\\d{2}):(\\d{2})[,.](\\d{3})");
    private static final Pattern TAG_RE = Pattern.compile("<[^>]+>");

    private SubtitleParser() {}

    public static List<Cue> parse(String raw) {
        List<Cue> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return out;
        String norm = raw.replace("\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n');
        String[] blocks = norm.split("\n{2,}");
        for (String block : blocks) {
            String trimmed = block.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("WEBVTT") || trimmed.startsWith("NOTE")) continue;
            String[] lines = trimmed.split("\n");
            int timeIdx = -1;
            Matcher m = null;
            for (int i = 0; i < lines.length; i++) {
                Matcher cand = TIME_LINE.matcher(lines[i]);
                if (cand.find()) {
                    timeIdx = i;
                    m = cand;
                    break;
                }
            }
            if (timeIdx < 0 || m == null) continue;
            long start = toMs(m.group(1), m.group(2), m.group(3), m.group(4));
            long end = toMs(m.group(5), m.group(6), m.group(7), m.group(8));
            if (end <= start) continue;

            StringBuilder text = new StringBuilder();
            for (int i = timeIdx + 1; i < lines.length; i++) {
                String clean = TAG_RE.matcher(lines[i]).replaceAll("").trim();
                if (clean.isEmpty()) continue;
                if (text.length() > 0) text.append('\n');
                text.append(clean);
            }
            if (text.length() > 0) out.add(new Cue(start, end, text.toString()));
        }
        Collections.sort(out, (a, b) -> Long.compare(a.startMs, b.startMs));
        return out;
    }

    public static String findCueText(List<Cue> cues, long posMs) {
        if (cues == null || cues.isEmpty() || posMs < 0L) return "";
        int lo = 0, hi = cues.size() - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            Cue c = cues.get(mid);
            if (posMs < c.startMs) hi = mid - 1;
            else if (posMs > c.endMs) lo = mid + 1;
            else return c.text;
        }
        return "";
    }

    private static long toMs(String hh, String mm, String ss, String ms) {
        long h = (hh == null || hh.isEmpty()) ? 0L : Long.parseLong(hh);
        long m = Long.parseLong(mm);
        long s = Long.parseLong(ss);
        long milli = Long.parseLong(ms);
        return ((h * 60L + m) * 60L + s) * 1000L + milli;
    }
}
