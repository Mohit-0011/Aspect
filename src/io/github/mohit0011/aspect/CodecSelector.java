package io.github.mohit0011.aspect;

import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.os.Build;
import android.util.Range;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class CodecSelector {
    public static final class Candidate {
        public final String name;
        public final String mime;
        public final boolean hardware;
        public final boolean softwareOnly;
        public final int maxW;
        public final int maxH;
        public final double maxBlocksPerSec;
        public final int maxFrameRate;

        public Candidate(String name, String mime, boolean hardware, boolean softwareOnly,
                         int maxW, int maxH, double maxBlocksPerSec, int maxFrameRate) {
            this.name = name;
            this.mime = mime;
            this.hardware = hardware;
            this.softwareOnly = softwareOnly;
            this.maxW = maxW;
            this.maxH = maxH;
            this.maxBlocksPerSec = maxBlocksPerSec;
            this.maxFrameRate = maxFrameRate;
        }

        public boolean supportsResolution(int w, int h) {
            if (w <= 0 || h <= 0) return true;
            return (w <= maxW && h <= maxH) || (h <= maxW && w <= maxH);
        }

        public boolean supports(int w, int h, float fps) {
            if (!supportsResolution(w, h)) return false;
            float targetFps = fps > 0f ? fps : 30f;
            if (maxFrameRate > 0 && targetFps > maxFrameRate + 1f) return false;
            double blocksNeeded = ((w + 15) / 16) * (double) ((h + 15) / 16) * targetFps;
            return maxBlocksPerSec <= 0 || maxBlocksPerSec >= blocksNeeded * 0.90;
        }
    }

    private CodecSelector() {}

    public static List<Candidate> rank(List<Candidate> all, String mime, int w, int h, float fps) {
        List<Candidate> matching = new ArrayList<>();
        if (all == null || mime == null) return matching;
        for (Candidate c : all) {
            if (mime.equalsIgnoreCase(c.mime)) matching.add(c);
        }
        Collections.sort(matching, (a, b) -> {
            int sa = score(a, w, h, fps);
            int sb = score(b, w, h, fps);
            return Integer.compare(sb, sa);
        });
        return matching;
    }

    private static int score(Candidate c, int w, int h, float fps) {
        int s = 0;
        if (c.supports(w, h, fps)) s += 200;
        if (c.supportsResolution(w, h)) s += 80;
        if (c.hardware) s += 30;
        else if (!c.softwareOnly) s += 10;
        // Slight preference for explicit Codec2 (c2.*) over legacy OMX
        if (c.name != null && c.name.startsWith("c2.")) s += 5;
        return s;
    }

    public static List<Candidate> queryDeviceDecoders(String mime, int w, int h, float fps) {
        List<Candidate> found = new ArrayList<>();
        MediaCodecList list = new MediaCodecList(MediaCodecList.REGULAR_CODECS);
        for (MediaCodecInfo info : list.getCodecInfos()) {
            if (info.isEncoder()) continue;
            String[] types = info.getSupportedTypes();
            for (String type : types) {
                if (!type.equalsIgnoreCase(mime)) continue;
                boolean hw = false;
                boolean sw = false;
                if (Build.VERSION.SDK_INT >= 29) {
                    hw = info.isHardwareAccelerated();
                    sw = info.isSoftwareOnly();
                } else {
                    String n = info.getName().toLowerCase();
                    sw = n.startsWith("omx.google.") || n.startsWith("c2.android.") || n.contains(".sw.");
                    hw = !sw;
                }
                int maxW = 0;
                int maxH = 0;
                int maxFps = 0;
                double maxBps = 0;
                try {
                    MediaCodecInfo.CodecCapabilities caps = info.getCapabilitiesForType(type);
                    MediaCodecInfo.VideoCapabilities vc = caps.getVideoCapabilities();
                    if (vc != null) {
                        Range<Integer> wr = vc.getSupportedWidths();
                        Range<Integer> hr = vc.getSupportedHeights();
                        Range<Integer> fr = vc.getSupportedFrameRates();
                        maxW = wr.getUpper();
                        maxH = hr.getUpper();
                        maxFps = fr.getUpper();
                        try {
                            int mbW = (Math.min(Math.max(w, 16), maxW) + 15) / 16;
                            int mbH = (Math.min(Math.max(h, 16), maxH) + 15) / 16;
                            Range<Double> ar = vc.getAchievableFrameRatesFor(
                                    Math.min(Math.max(w, 16), maxW),
                                    Math.min(Math.max(h, 16), maxH));
                            if (ar != null && ar.getUpper() > 0) {
                                maxBps = mbW * (double) mbH * Math.max(ar.getUpper(), maxFps);
                            }
                        } catch (Throwable ignored) {
                            // Fall through with maxW/maxH/maxFps
                        }
                    }
                } catch (Throwable ignored) {
                    // Use defaults
                }
                found.add(new Candidate(info.getName(), type, hw, sw, maxW, maxH, maxBps, maxFps));
            }
        }
        return rank(found, mime, w, h, fps);
    }
}
