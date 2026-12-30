package app.drift.local;

import java.util.Locale;

public final class Clip {
    public final String key;
    public final String uriString;
    public final String title;
    public final String sourceName;
    public final long sizeBytes;
    public final long durationMs;
    public final int width;
    public final int height;
    public final float fps;
    public final int rotation;
    public final String mimeType;
    public final boolean isSample;
    public final boolean hasAudio;

    public Clip(String key, String uriString, String title, String sourceName,
                long sizeBytes, long durationMs, int width, int height,
                float fps, int rotation, String mimeType, boolean isSample) {
        this(key, uriString, title, sourceName, sizeBytes, durationMs, width, height,
                fps, rotation, mimeType, isSample, true);
    }

    public Clip(String key, String uriString, String title, String sourceName,
                long sizeBytes, long durationMs, int width, int height,
                float fps, int rotation, String mimeType, boolean isSample, boolean hasAudio) {
        this.key = key == null ? "" : key;
        this.uriString = uriString == null ? "" : uriString;
        this.title = title == null ? "Video" : title;
        this.sourceName = sourceName == null || sourceName.isEmpty() ? "local" : sourceName;
        this.sizeBytes = Math.max(0L, sizeBytes);
        this.durationMs = Math.max(0L, durationMs);
        this.width = Math.max(0, width);
        this.height = Math.max(0, height);
        this.fps = fps > 0f ? fps : 0f;
        this.rotation = ((rotation % 360) + 360) % 360;
        this.mimeType = mimeType == null || mimeType.isEmpty() ? "video/avc" : mimeType;
        this.isSample = isSample;
        this.hasAudio = hasAudio;
    }

    public boolean isRotatedQuarterTurn() {
        return rotation == 90 || rotation == 270;
    }

    public int displayWidth() {
        return isRotatedQuarterTurn() ? height : width;
    }

    public int displayHeight() {
        return isRotatedQuarterTurn() ? width : height;
    }

    public boolean is4k() {
        int shortEdge = Math.min(displayWidth(), displayHeight());
        int longEdge = Math.max(displayWidth(), displayHeight());
        return shortEdge >= 2000 || longEdge >= 3600;
    }

    public boolean isHighFps() {
        return fps >= 50f;
    }

    public String shortTag() {
        int shortEdge = Math.min(displayWidth(), displayHeight());
        if (shortEdge >= 2000) return "4K";
        if (shortEdge >= 1400) return "2K";
        if (shortEdge >= 1000) return "1080p";
        if (shortEdge >= 700) return "720p";
        if (shortEdge > 0) return shortEdge + "p";
        return "SD";
    }

    public String specBadge() {
        if (displayWidth() <= 0 || displayHeight() <= 0) {
            return codecLabel();
        }
        if (fps > 0f) {
            int rounded = Math.round(fps);
            if (rounded == 59) rounded = 60;
            else if (rounded == 29) rounded = 30;
            else if (rounded == 23) rounded = 24;
            return shortTag() + " " + rounded;
        }
        return shortTag();
    }

    public String codecLabel() {
        String m = mimeType.toLowerCase(Locale.US);
        if (m.contains("hevc") || m.contains("h265")) return "HEVC";
        if (m.contains("av01") || m.contains("av1")) return "AV1";
        if (m.contains("vp9")) return "VP9";
        if (m.contains("vp8")) return "VP8";
        return "H.264";
    }

    public int[] computeFittedBounds(int viewW, int viewH, boolean fill) {
        if (viewW <= 0 || viewH <= 0) {
            return new int[]{Math.max(1, viewW), Math.max(1, viewH)};
        }
        int dw = displayWidth();
        int dh = displayHeight();
        if (dw <= 0 || dh <= 0) {
            return new int[]{viewW, viewH};
        }
        float scaleX = (float) viewW / dw;
        float scaleY = (float) viewH / dh;
        float scale = fill ? Math.max(scaleX, scaleY) : Math.min(scaleX, scaleY);
        int outW = Math.max(1, Math.round(dw * scale));
        int outH = Math.max(1, Math.round(dh * scale));
        return new int[]{outW, outH};
    }

    public static String formatDuration(long ms) {
        if (ms <= 0L) return "0:00";
        long totalSec = ms / 1000L;
        long sec = totalSec % 60L;
        long min = (totalSec / 60L) % 60L;
        long hr = totalSec / 3600L;
        if (hr > 0L) {
            return String.format(Locale.US, "%d:%02d:%02d", hr, min, sec);
        }
        return String.format(Locale.US, "%d:%02d", min, sec);
    }

    public static String formatSize(long bytes) {
        if (bytes < 1024L) return bytes + " B";
        if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.0f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024L * 1024L) return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
        return String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }

    public String cleanCaption() {
        String name = title;
        int dot = name.lastIndexOf('.');
        if (dot > 0) name = name.substring(0, dot);
        name = name.replace('_', ' ').replace('-', ' ').trim();
        return name.isEmpty() ? title : name;
    }

    public String handle() {
        String s = sourceName.toLowerCase(Locale.US).replaceAll("[^a-z0-9._]", "");
        return s.isEmpty() ? "drift.local" : s;
    }
}
