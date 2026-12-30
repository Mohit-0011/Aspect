package io.github.mohit0011.aspect;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Surface;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public final class UltraPlayer {
    public static final class AudioTrackInfo {
        public final int index;
        public final String label;

        public AudioTrackInfo(int index, String label) {
            this.index = index;
            this.label = label;
        }
    }

    public interface Listener {
        void onFirstFrame(Clip clip);
        void onPosition(long posMs, long durationMs);
        void onCompleted(Clip clip);
        void onStats(PlaybackStats.Snapshot stats);
        void onError(Clip clip, String reason);
    }

    private static final String TAG = "AspectPlayer";
    private static final long TIMEOUT_US = 2_000L;
    private static final long LATE_DROP_US = 50_000L;
    private static final long SEVERE_DRIFT_US = 200_000L;

    private final Context ctx;
    private final VideoGlView glView;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicLong loadGen = new AtomicLong(0);
    private final PlaybackStats stats = new PlaybackStats();
    private final Object stateLock = new Object();

    private volatile Surface surface;
    private volatile Clip activeClip;
    private volatile boolean playing = true;
    private volatile boolean muted = false;
    private volatile boolean loop = true;
    private volatile float playbackSpeed = 1f;
    private volatile boolean speedChanged = false;
    private volatile long positionMs = 0L;
    private volatile long durationMs = 0L;
    private final AtomicLong pendingSeekMs = new AtomicLong(-1L);

    private volatile MediaPlayer fallbackPlayer;
    private volatile AudioTrack activeAudioTrack;
    private volatile boolean released = false;
    private volatile int preferredAudioTrack = -1;
    private volatile List<AudioTrackInfo> audioTracks = java.util.Collections.emptyList();

    public UltraPlayer(Context ctx, VideoGlView glView, Listener listener) {
        this.ctx = ctx.getApplicationContext();
        this.glView = glView;
        this.listener = listener;
        glView.setSurfaceListener(new VideoGlView.SurfaceListener() {
            @Override
            public void onVideoSurfaceReady(Surface s) {
                synchronized (stateLock) {
                    surface = s;
                    stateLock.notifyAll();
                }
                Clip c = activeClip;
                if (c != null && fallbackPlayer == null && !released) {
                    restartInternal(c, positionMs);
                } else if (fallbackPlayer != null) {
                    try { fallbackPlayer.setSurface(s); } catch (Throwable ignored) {}
                }
            }

            @Override
            public void onVideoSurfaceDestroyed() {
                synchronized (stateLock) {
                    surface = null;
                    stateLock.notifyAll();
                }
                loadGen.incrementAndGet();
                releaseFallback();
            }
        });
    }

    public void load(Clip clip, long startMs, boolean startPlaying, boolean muted, boolean loop) {
        if (clip == null || released) return;
        this.activeClip = clip;
        this.playing = startPlaying;
        this.muted = muted;
        this.loop = loop;
        this.positionMs = Math.max(0L, startMs);
        this.durationMs = clip.durationMs;
        this.pendingSeekMs.set(-1L);
        this.preferredAudioTrack = -1;
        this.audioTracks = java.util.Collections.emptyList();
        glView.setVideoInfo(clip.displayWidth(), clip.displayHeight(), clip.fps);
        glView.setPlayingState(startPlaying);
        restartInternal(clip, startMs);
    }

    public List<AudioTrackInfo> getAudioTracks() { return audioTracks; }
    public int getSelectedAudioTrack() { return preferredAudioTrack; }
    public float getPlaybackSpeed() { return playbackSpeed; }

    public void selectAudioTrack(int trackIndex) {
        this.preferredAudioTrack = trackIndex;
        Clip c = activeClip;
        if (c != null && !released) restartInternal(c, getPositionMs());
    }

    private void restartInternal(Clip clip, long startMs) {
        final long gen = loadGen.incrementAndGet();
        synchronized (stateLock) { stateLock.notifyAll(); }
        releaseFallback();
        executor.execute(() -> {
            if (gen != loadGen.get() || released) return;
            runPlayback(clip, startMs, gen);
        });
    }

    public void play() {
        playing = true;
        glView.setPlayingState(true);
        MediaPlayer mp = fallbackPlayer;
        if (mp != null) try { mp.start(); } catch (Throwable ignored) {}
        AudioTrack at = activeAudioTrack;
        if (at != null) try { at.play(); } catch (Throwable ignored) {}
        synchronized (stateLock) { stateLock.notifyAll(); }
    }

    public void pause() {
        playing = false;
        glView.setPlayingState(false);
        MediaPlayer mp = fallbackPlayer;
        if (mp != null) try { if (mp.isPlaying()) mp.pause(); } catch (Throwable ignored) {}
        AudioTrack at = activeAudioTrack;
        if (at != null) try { at.pause(); } catch (Throwable ignored) {}
        synchronized (stateLock) { stateLock.notifyAll(); }
    }

    public boolean isPlaying() { return playing; }

    public void seekTo(long ms) {
        long clamped = Math.max(0L, durationMs > 0 ? Math.min(ms, durationMs) : ms);
        positionMs = clamped;
        MediaPlayer mp = fallbackPlayer;
        if (mp != null) {
            try { mp.seekTo((int) clamped); } catch (Throwable ignored) {}
            return;
        }
        pendingSeekMs.set(clamped);
        synchronized (stateLock) { stateLock.notifyAll(); }
    }

    public void setMuted(boolean muted) {
        this.muted = muted;
        float vol = muted ? 0f : 1f;
        MediaPlayer mp = fallbackPlayer;
        if (mp != null) try { mp.setVolume(vol, vol); } catch (Throwable ignored) {}
        AudioTrack at = activeAudioTrack;
        if (at != null) try { at.setVolume(vol); } catch (Throwable ignored) {}
    }

    public void setLooping(boolean loop) {
        this.loop = loop;
        MediaPlayer mp = fallbackPlayer;
        if (mp != null) try { mp.setLooping(loop); } catch (Throwable ignored) {}
    }

    public void setPlaybackSpeed(float speed) {
        float clamped = Math.max(0.5f, Math.min(2.5f, speed));
        if (Math.abs(clamped - this.playbackSpeed) < 0.02f) return;
        this.playbackSpeed = clamped;
        this.speedChanged = true;
        AudioTrack at = activeAudioTrack;
        if (at != null && Build.VERSION.SDK_INT >= 23) {
            try { at.setPlaybackParams(new PlaybackParams().setSpeed(clamped)); } catch (Throwable ignored) {}
        }
        MediaPlayer mp = fallbackPlayer;
        if (mp != null && Build.VERSION.SDK_INT >= 23) {
            try { mp.setPlaybackParams(mp.getPlaybackParams().setSpeed(clamped)); } catch (Throwable ignored) {}
        }
        synchronized (stateLock) { stateLock.notifyAll(); }
    }

    public long getPositionMs() {
        MediaPlayer mp = fallbackPlayer;
        if (mp != null) try { return mp.getCurrentPosition(); } catch (Throwable ignored) {}
        return positionMs;
    }

    public PlaybackStats.Snapshot getStats() { return stats.snapshot(); }

    public void stopKeepAlive() {
        loadGen.incrementAndGet();
        synchronized (stateLock) { stateLock.notifyAll(); }
        releaseFallback();
    }

    public void release() {
        released = true;
        loadGen.incrementAndGet();
        synchronized (stateLock) { stateLock.notifyAll(); }
        releaseFallback();
        executor.shutdownNow();
    }

    private void runPlayback(Clip clip, long startMs, long gen) {
        Surface targetSurface = waitForSurface(gen);
        if (targetSurface == null || gen != loadGen.get()) return;

        MediaExtractor videoExtractor = null;
        MediaCodec videoCodec = null;
        AudioWorker audioWorker = null;
        boolean usedFallback = false;

        try {
            videoExtractor = new MediaExtractor();
            setExtractorSource(videoExtractor, clip);

            int videoTrack = -1;
            int audioTrack = -1;
            java.util.ArrayList<AudioTrackInfo> foundAudio = new java.util.ArrayList<>();
            for (int i = 0; i < videoExtractor.getTrackCount(); i++) {
                MediaFormat tf = videoExtractor.getTrackFormat(i);
                String m = tf.getString(MediaFormat.KEY_MIME);
                if (m != null && m.startsWith("video/") && videoTrack < 0) {
                    videoTrack = i;
                } else if (m != null && m.startsWith("audio/")) {
                    String lang = tf.containsKey(MediaFormat.KEY_LANGUAGE) ? tf.getString(MediaFormat.KEY_LANGUAGE) : "";
                    int ch = tf.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? tf.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 2;
                    String chStr = ch == 1 ? "Mono" : (ch >= 6 ? ch + "ch" : "Stereo");
                    String lbl = "Track " + (foundAudio.size() + 1)
                            + (lang != null && !lang.isEmpty() && !"und".equals(lang) ? " · " + lang.toUpperCase(java.util.Locale.US) : "")
                            + " · " + chStr;
                    foundAudio.add(new AudioTrackInfo(i, lbl));
                    if (audioTrack < 0) audioTrack = i;
                    if (preferredAudioTrack == i) audioTrack = i;
                }
            }
            this.audioTracks = foundAudio;
            if (preferredAudioTrack < 0 && audioTrack >= 0) this.preferredAudioTrack = audioTrack;
            if (videoTrack < 0) throw new IOException("No video track found");

            videoExtractor.selectTrack(videoTrack);
            MediaFormat vFmt = videoExtractor.getTrackFormat(videoTrack);
            String vMime = vFmt.getString(MediaFormat.KEY_MIME);
            int width = vFmt.containsKey(MediaFormat.KEY_WIDTH) ? vFmt.getInteger(MediaFormat.KEY_WIDTH) : clip.width;
            int height = vFmt.containsKey(MediaFormat.KEY_HEIGHT) ? vFmt.getInteger(MediaFormat.KEY_HEIGHT) : clip.height;
            int rotation = vFmt.containsKey(MediaFormat.KEY_ROTATION) ? vFmt.getInteger(MediaFormat.KEY_ROTATION) : clip.rotation;
            long durUs = vFmt.containsKey(MediaFormat.KEY_DURATION) ? vFmt.getLong(MediaFormat.KEY_DURATION) : clip.durationMs * 1000L;
            float fps = extractFps(vFmt, clip.fps);

            int dispW = (rotation == 90 || rotation == 270) ? height : width;
            int dispH = (rotation == 90 || rotation == 270) ? width : height;
            durationMs = Math.max(0L, durUs / 1000L);
            glView.setVideoInfo(dispW, dispH, fps);

            if (Build.VERSION.SDK_INT >= 30) {
                try { targetSurface.setFrameRate(fps > 0f ? fps : 30f, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE); }
                catch (Throwable ignored) {}
            }

            CodecSelector.Candidate picked = null;
            List<CodecSelector.Candidate> ranked = CodecSelector.queryDeviceDecoders(vMime, width, height, fps);
            for (CodecSelector.Candidate cand : ranked) {
                MediaCodec attempt = null;
                try {
                    attempt = MediaCodec.createByCodecName(cand.name);
                    configureVideoCodec(attempt, vFmt, targetSurface, fps);
                    videoCodec = attempt;
                    picked = cand;
                    break;
                } catch (Throwable t) {
                    Log.w(TAG, "Decoder failed " + cand.name + ": " + t.getMessage());
                    safeReleaseCodec(attempt);
                }
            }
            if (videoCodec == null) {
                videoCodec = MediaCodec.createDecoderByType(vMime);
                configureVideoCodec(videoCodec, vFmt, targetSurface, fps);
                picked = new CodecSelector.Candidate(videoCodec.getName(), vMime, false, false, width, height, 0, Math.round(fps));
            }
            videoCodec.start();
            stats.setSource(picked.name, picked.hardware, false, dispW, dispH, fps);
            Log.i(TAG, "Opened " + clip.title + " | " + dispW + "x" + dispH + " @" + fps + "fps | decoder=" + picked.name + " hw=" + picked.hardware);

            if (startMs > 0L) {
                videoExtractor.seekTo(startMs * 1000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            }

            int videoEpoch = 0;
            if (audioTrack >= 0) {
                audioWorker = new AudioWorker(clip, audioTrack, startMs, videoEpoch, gen);
                audioWorker.start();
            }

            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false;
            boolean outputDone = false;
            boolean firstFrameSent = false;
            int consecutiveDrops = 0;
            long basePtsUs = -1L;
            long baseWallNs = 0L;
            long lastUiNs = 0L;
            long lastLogNs = 0L;

            while (gen == loadGen.get() && !released) {
                if (!playing && firstFrameSent) {
                    long pauseStartNs = System.nanoTime();
                    synchronized (stateLock) {
                        while (!playing && gen == loadGen.get() && !released && pendingSeekMs.get() < 0) {
                            try { stateLock.wait(80); } catch (InterruptedException ignored) { break; }
                        }
                    }
                    if (basePtsUs >= 0L) baseWallNs += (System.nanoTime() - pauseStartNs);
                    if (gen != loadGen.get() || released) break;
                }

                long reqSeek = pendingSeekMs.getAndSet(-1L);
                if (reqSeek >= 0L) {
                    videoEpoch++;
                    videoExtractor.seekTo(reqSeek * 1000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                    videoCodec.flush();
                    inputDone = false;
                    outputDone = false;
                    consecutiveDrops = 0;
                    basePtsUs = -1L;
                    if (audioWorker != null) audioWorker.requestSeek(reqSeek * 1000L, videoEpoch);
                }

                if (!inputDone) {
                    int inIdx = videoCodec.dequeueInputBuffer(TIMEOUT_US);
                    if (inIdx >= 0) {
                        ByteBuffer inBuf = videoCodec.getInputBuffer(inIdx);
                        int n = videoExtractor.readSampleData(inBuf, 0);
                        if (n < 0) {
                            videoCodec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            videoCodec.queueInputBuffer(inIdx, 0, n, Math.max(0L, videoExtractor.getSampleTime()), 0);
                            videoExtractor.advance();
                        }
                    }
                }

                int outIdx = videoCodec.dequeueOutputBuffer(info, TIMEOUT_US);
                if (outIdx >= 0) {
                    boolean eos = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    if (info.size > 0) {
                        long ptsUs = info.presentationTimeUs;
                        long nowNs = System.nanoTime();
                        if (basePtsUs < 0L || speedChanged) {
                            basePtsUs = ptsUs;
                            baseWallNs = nowNs;
                            speedChanged = false;
                        }
                        long monoUs = basePtsUs + Math.round(((nowNs - baseWallNs) / 1000.0) * playbackSpeed);
                        long clockUs = (audioWorker != null && audioWorker.hasAudioClock(videoEpoch))
                                ? audioWorker.getClockUs()
                                : monoUs;
                        long deltaUs = Math.round((ptsUs - clockUs) / Math.max(0.5f, playbackSpeed));

                        if (deltaUs < -SEVERE_DRIFT_US) {
                            basePtsUs = ptsUs;
                            baseWallNs = nowNs;
                            deltaUs = 0L;
                            consecutiveDrops = 0;
                        }

                        if (deltaUs < -LATE_DROP_US && firstFrameSent && consecutiveDrops < 2) {
                            videoCodec.releaseOutputBuffer(outIdx, false);
                            stats.recordDrop();
                            consecutiveDrops++;
                            if (nowNs - lastLogNs >= 1_000_000_000L) {
                                lastLogNs = nowNs;
                                Log.i(TAG, clip.title + " | " + stats.snapshot().hudLine());
                            }
                        } else {
                            consecutiveDrops = 0;
                            if (playing && deltaUs > 2_500L && deltaUs < 500_000L) {
                                long targetNs = System.nanoTime() + (deltaUs - 1_500L) * 1000L;
                                while (System.nanoTime() < targetNs && playing && gen == loadGen.get() && pendingSeekMs.get() < 0) {
                                    long remMs = (targetNs - System.nanoTime()) / 1_000_000L;
                                    if (remMs <= 0) break;
                                    try { Thread.sleep(Math.min(remMs, 5L)); } catch (InterruptedException ignored) { break; }
                                }
                            }
                            if (gen == loadGen.get() && !released) {
                                videoCodec.releaseOutputBuffer(outIdx, true);
                                long renderedAt = System.nanoTime();
                                stats.recordFrame(renderedAt);
                                positionMs = Math.max(0L, ptsUs / 1000L);
                                if (!firstFrameSent) {
                                    firstFrameSent = true;
                                    main.post(() -> {
                                        if (gen == loadGen.get()) listener.onFirstFrame(clip);
                                    });
                                }
                                if (renderedAt - lastUiNs >= 200_000_000L) {
                                    lastUiNs = renderedAt;
                                    long posSnap = positionMs;
                                    long durSnap = durationMs;
                                    PlaybackStats.Snapshot s = stats.snapshot();
                                    main.post(() -> {
                                        if (gen == loadGen.get()) {
                                            listener.onPosition(posSnap, durSnap);
                                            listener.onStats(s);
                                        }
                                    });
                                }
                                if (renderedAt - lastLogNs >= 1_000_000_000L) {
                                    lastLogNs = renderedAt;
                                    Log.i(TAG, clip.title + " | " + stats.snapshot().hudLine());
                                }
                            } else {
                                videoCodec.releaseOutputBuffer(outIdx, false);
                            }
                        }
                    } else {
                        videoCodec.releaseOutputBuffer(outIdx, false);
                    }
                    if (eos) outputDone = true;
                }

                if (outputDone) {
                    PlaybackStats.Snapshot endSnap = stats.snapshot();
                    Log.i(TAG, "EOS " + clip.title + " | " + endSnap.hudLine());
                    if (loop) {
                        videoEpoch++;
                        videoExtractor.seekTo(0L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                        videoCodec.flush();
                        inputDone = false;
                        outputDone = false;
                        consecutiveDrops = 0;
                        basePtsUs = -1L;
                        positionMs = 0L;
                        if (audioWorker != null) audioWorker.requestSeek(0L, videoEpoch);
                    } else {
                        main.post(() -> {
                            if (gen == loadGen.get()) {
                                listener.onStats(endSnap);
                                listener.onCompleted(clip);
                            }
                        });
                        break;
                    }
                }
            }
        } catch (Throwable t) {
            if (gen == loadGen.get() && !released) {
                Log.w(TAG, "MediaCodec fallback for " + clip.title + ": " + t.getMessage());
                usedFallback = true;
            }
        } finally {
            if (audioWorker != null) audioWorker.stopWorker();
            safeReleaseCodec(videoCodec);
            if (videoExtractor != null) try { videoExtractor.release(); } catch (Throwable ignored) {}
        }

        if (usedFallback && gen == loadGen.get() && !released) {
            runMediaPlayerFallback(clip, startMs, gen);
        }
    }

    private void runMediaPlayerFallback(Clip clip, long startMs, long gen) {
        Surface s = surface;
        if (s == null || !s.isValid()) return;
        main.post(() -> {
            if (gen != loadGen.get() || released) return;
            try {
                MediaPlayer mp = new MediaPlayer();
                fallbackPlayer = mp;
                if (clip.uriString.startsWith("content://")) mp.setDataSource(ctx, Uri.parse(clip.uriString));
                else mp.setDataSource(clip.uriString.replace("file://", ""));
                mp.setSurface(s);
                mp.setLooping(loop);
                float vol = muted ? 0f : 1f;
                mp.setVolume(vol, vol);
                mp.setOnPreparedListener(p -> {
                    if (gen != loadGen.get()) { releaseFallback(); return; }
                    durationMs = p.getDuration();
                    glView.setVideoInfo(p.getVideoWidth(), p.getVideoHeight(), clip.fps);
                    stats.setSource("MediaPlayer", false, true, p.getVideoWidth(), p.getVideoHeight(), clip.fps);
                    if (startMs > 0) p.seekTo((int) startMs);
                    if (Build.VERSION.SDK_INT >= 23 && Math.abs(playbackSpeed - 1f) > 0.02f) {
                        try { p.setPlaybackParams(p.getPlaybackParams().setSpeed(playbackSpeed)); } catch (Throwable ignored) {}
                    }
                    if (playing) p.start();
                    listener.onFirstFrame(clip);
                    listener.onStats(stats.snapshot());
                    startFallbackTicker(gen);
                });
                mp.setOnCompletionListener(p -> {
                    if (!loop && gen == loadGen.get()) listener.onCompleted(clip);
                });
                mp.setOnErrorListener((p, what, extra) -> {
                    if (gen == loadGen.get()) listener.onError(clip, "Can't play (" + what + "/" + extra + ")");
                    return true;
                });
                mp.prepareAsync();
            } catch (Throwable t) {
                if (gen == loadGen.get()) listener.onError(clip, t.getMessage());
            }
        });
    }

    private void startFallbackTicker(long gen) {
        main.postDelayed(new Runnable() {
            @Override public void run() {
                MediaPlayer mp = fallbackPlayer;
                if (mp == null || gen != loadGen.get() || released) return;
                try {
                    long pos = mp.getCurrentPosition();
                    positionMs = pos;
                    listener.onPosition(pos, durationMs);
                    listener.onStats(stats.snapshot());
                } catch (Throwable ignored) {}
                main.postDelayed(this, 250);
            }
        }, 250);
    }

    private void releaseFallback() {
        MediaPlayer mp = fallbackPlayer;
        fallbackPlayer = null;
        if (mp != null) {
            try { mp.stop(); } catch (Throwable ignored) {}
            try { mp.reset(); } catch (Throwable ignored) {}
            try { mp.release(); } catch (Throwable ignored) {}
        }
    }

    private void configureVideoCodec(MediaCodec codec, MediaFormat fmt, Surface s, float fps) {
        fmt.setInteger(MediaFormat.KEY_PRIORITY, 0);
        try {
            fmt.setInteger(MediaFormat.KEY_OPERATING_RATE, Math.max(30, Math.round(fps)));
            codec.configure(fmt, s, null, 0);
        } catch (IllegalArgumentException e) {
            fmt.setInteger(MediaFormat.KEY_OPERATING_RATE, 0);
            codec.configure(fmt, s, null, 0);
        }
    }

    private Surface waitForSurface(long gen) {
        synchronized (stateLock) {
            long deadline = System.currentTimeMillis() + 3000L;
            while ((surface == null || !surface.isValid()) && gen == loadGen.get() && !released) {
                long left = deadline - System.currentTimeMillis();
                if (left <= 0) break;
                try { stateLock.wait(Math.min(left, 100L)); } catch (InterruptedException ignored) { break; }
            }
            return surface;
        }
    }

    private void setExtractorSource(MediaExtractor ex, Clip clip) throws IOException {
        if (clip.uriString.startsWith("content://")) ex.setDataSource(ctx, Uri.parse(clip.uriString), null);
        else ex.setDataSource(clip.uriString.replace("file://", ""));
    }

    private static float extractFps(MediaFormat fmt, float fallback) {
        if (fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) {
            try { return fmt.getInteger(MediaFormat.KEY_FRAME_RATE); }
            catch (ClassCastException e) { return fmt.getFloat(MediaFormat.KEY_FRAME_RATE); }
        }
        return fallback > 0f ? fallback : 30f;
    }

    private static void safeReleaseCodec(MediaCodec codec) {
        if (codec == null) return;
        try { codec.stop(); } catch (Throwable ignored) {}
        try { codec.release(); } catch (Throwable ignored) {}
    }

    private final class AudioWorker extends Thread {
        private final Clip clip;
        private final int trackIdx;
        private final long startMs;
        private final long gen;
        private final AtomicBoolean stop = new AtomicBoolean(false);
        private final AtomicLong seekReqUs = new AtomicLong(-1L);
        private volatile int targetEpoch;
        private volatile int activeEpoch = -1;
        private volatile boolean audioEos = false;
        private volatile boolean clockReady = false;
        private volatile long basePtsUs = 0L;
        private volatile long baseHeadFrames = 0L;
        private volatile int sampleRate = 48000;
        private volatile AudioTrack track;

        AudioWorker(Clip clip, int trackIdx, long startMs, int initialEpoch, long gen) {
            super("aspect-audio-" + gen);
            this.clip = clip;
            this.trackIdx = trackIdx;
            this.startMs = startMs;
            this.targetEpoch = initialEpoch;
            this.gen = gen;
        }

        void requestSeek(long us, int epoch) {
            this.targetEpoch = epoch;
            this.clockReady = false;
            this.audioEos = false;
            seekReqUs.set(us);
        }

        void stopWorker() { stop.set(true); interrupt(); }

        boolean hasAudioClock(int epoch) {
            AudioTrack t = track;
            return clockReady && !audioEos && activeEpoch == epoch && t != null && t.getPlayState() == AudioTrack.PLAYSTATE_PLAYING;
        }

        long getClockUs() {
            AudioTrack t = track;
            if (t == null) return basePtsUs;
            long head = t.getPlaybackHeadPosition() & 0xFFFFFFFFL;
            return basePtsUs + (Math.max(0L, head - baseHeadFrames) * 1_000_000L) / Math.max(1, sampleRate);
        }

        @Override public void run() {
            MediaExtractor ex = null;
            MediaCodec codec = null;
            AudioTrack at = null;
            try {
                ex = new MediaExtractor();
                setExtractorSource(ex, clip);
                ex.selectTrack(trackIdx);
                MediaFormat fmt = ex.getTrackFormat(trackIdx);
                sampleRate = fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 48000;
                int chMask = (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT) && fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) == 1)
                        ? AudioFormat.CHANNEL_OUT_MONO : AudioFormat.CHANNEL_OUT_STEREO;
                int minBuf = AudioTrack.getMinBufferSize(sampleRate, chMask, AudioFormat.ENCODING_PCM_16BIT);
                at = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(sampleRate)
                                .setChannelMask(chMask).build())
                        .setBufferSizeInBytes(Math.max(minBuf * 2, 16384))
                        .setTransferMode(AudioTrack.MODE_STREAM).build();
                at.setVolume(muted ? 0f : 1f);
                if (Build.VERSION.SDK_INT >= 23 && Math.abs(playbackSpeed - 1f) > 0.02f) {
                    try { at.setPlaybackParams(new PlaybackParams().setSpeed(playbackSpeed)); } catch (Throwable ignored) {}
                }
                if (playing) at.play();
                track = at;
                activeAudioTrack = at;

                codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME));
                codec.configure(fmt, null, null, 0);
                codec.start();
                if (startMs > 0L) ex.seekTo(startMs * 1000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);

                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                boolean inDone = false, ptsAnchored = false;
                while (!stop.get() && gen == loadGen.get() && !released) {
                    long sReq = seekReqUs.getAndSet(-1L);
                    if (sReq >= 0L) {
                        ex.seekTo(sReq, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                        codec.flush();
                        at.pause();
                        at.flush();
                        if (playing) at.play();
                        inDone = false; audioEos = false; ptsAnchored = false; clockReady = false;
                    }
                    if (!playing || audioEos) {
                        try { Thread.sleep(20); } catch (InterruptedException ignored) { break; }
                        continue;
                    }
                    if (!inDone) {
                        int inIdx = codec.dequeueInputBuffer(TIMEOUT_US);
                        if (inIdx >= 0) {
                            int n = ex.readSampleData(codec.getInputBuffer(inIdx), 0);
                            if (n < 0) { codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true; }
                            else { codec.queueInputBuffer(inIdx, 0, n, Math.max(0L, ex.getSampleTime()), 0); ex.advance(); }
                        }
                    }
                    int outIdx = codec.dequeueOutputBuffer(info, TIMEOUT_US);
                    if (outIdx >= 0) {
                        if (info.size > 0) {
                            ByteBuffer outBuf = codec.getOutputBuffer(outIdx);
                            byte[] chunk = new byte[info.size];
                            outBuf.position(info.offset);
                            outBuf.get(chunk);
                            if (!ptsAnchored) {
                                basePtsUs = info.presentationTimeUs;
                                baseHeadFrames = at.getPlaybackHeadPosition() & 0xFFFFFFFFL;
                                activeEpoch = targetEpoch;
                                ptsAnchored = true;
                                clockReady = true;
                            }
                            at.write(chunk, 0, chunk.length);
                        }
                        codec.releaseOutputBuffer(outIdx, false);
                        if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            audioEos = true; clockReady = false; inDone = true;
                        }
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "Audio disabled: " + t.getMessage());
            } finally {
                clockReady = false;
                if (activeAudioTrack == at) activeAudioTrack = null;
                safeReleaseCodec(codec);
                if (ex != null) try { ex.release(); } catch (Throwable ignored) {}
                if (at != null) { try { at.stop(); } catch (Throwable ignored) {} try { at.release(); } catch (Throwable ignored) {} }
            }
        }
    }
}
