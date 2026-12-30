package io.github.mohit0011.aspect;

import java.util.Locale;

public final class PlaybackStats {
    public static final class Snapshot {
        public final String decoderName;
        public final boolean hardware;
        public final boolean fallback;
        public final int width;
        public final int height;
        public final float sourceFps;
        public final float renderedFps;
        public final int droppedFrames;
        public final int totalFrames;

        public Snapshot(String decoderName, boolean hardware, boolean fallback,
                        int width, int height, float sourceFps,
                        float renderedFps, int droppedFrames, int totalFrames) {
            this.decoderName = decoderName;
            this.hardware = hardware;
            this.fallback = fallback;
            this.width = width;
            this.height = height;
            this.sourceFps = sourceFps;
            this.renderedFps = renderedFps;
            this.droppedFrames = droppedFrames;
            this.totalFrames = totalFrames;
        }

        public String hudLine() {
            String mode = fallback ? "MP" : (hardware ? "HW" : "SW");
            return String.format(Locale.US, "%dx%d · %.1f / %.0f fps · drop %d · %s",
                    width, height, renderedFps, sourceFps, droppedFrames, mode);
        }
    }

    private static final int RING_SIZE = 128;
    private static final long WINDOW_NS = 1_000_000_000L;

    private final long[] frameTimes = new long[RING_SIZE];
    private int head = 0;
    private int count = 0;
    private int dropped = 0;
    private int total = 0;
    private String decoderName = "—";
    private boolean hardware = false;
    private boolean fallback = false;
    private int width = 0;
    private int height = 0;
    private float sourceFps = 0f;

    public synchronized void setSource(String decoderName, boolean hardware, boolean fallback,
                                       int width, int height, float sourceFps) {
        this.decoderName = decoderName == null ? "—" : decoderName;
        this.hardware = hardware;
        this.fallback = fallback;
        this.width = width;
        this.height = height;
        this.sourceFps = sourceFps;
        this.head = 0;
        this.count = 0;
        this.dropped = 0;
        this.total = 0;
    }

    public synchronized void recordFrame(long nowNs) {
        frameTimes[head] = nowNs;
        head = (head + 1) % RING_SIZE;
        if (count < RING_SIZE) count++;
        total++;
    }

    public synchronized void recordDrop() {
        dropped++;
    }

    public synchronized Snapshot snapshot() {
        float fps = 0f;
        if (count >= 2) {
            int newestIdx = (head - 1 + RING_SIZE) % RING_SIZE;
            long newest = frameTimes[newestIdx];
            long earliest = newest;
            int inWindow = 0;
            for (int i = 0; i < count; i++) {
                int idx = (newestIdx - i + RING_SIZE) % RING_SIZE;
                long ts = frameTimes[idx];
                if (newest - ts <= WINDOW_NS || i < 2) {
                    earliest = ts;
                    inWindow++;
                } else {
                    break;
                }
            }
            long span = newest - earliest;
            if (span > 0 && inWindow >= 2) {
                fps = (float) ((inWindow - 1) * 1_000_000_000.0 / span);
            }
        }
        return new Snapshot(decoderName, hardware, fallback, width, height,
                sourceFps, fps, dropped, total);
    }
}
