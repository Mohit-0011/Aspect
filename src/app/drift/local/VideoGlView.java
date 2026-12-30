package app.drift.local;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.util.Log;
import android.view.Choreographer;
import android.view.Surface;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public final class VideoGlView extends GLSurfaceView implements GLSurfaceView.Renderer {
    public interface SurfaceListener {
        void onVideoSurfaceReady(Surface surface);
        void onVideoSurfaceDestroyed();
    }

    private static final String TAG = "ShortsGL";
    private static final boolean DEBUG_LOG = false;

    private static final String DIRECT_VERT =
            "attribute vec4 aPos;\n" +
            "attribute vec4 aTex;\n" +
            "uniform mat4 uStMatrix;\n" +
            "varying vec2 vTex;\n" +
            "void main() {\n" +
            "  gl_Position = aPos;\n" +
            "  vTex = (uStMatrix * aTex).xy;\n" +
            "}\n";

    private static final String COPY_FRAG =
            "#extension GL_OES_EGL_image_external : require\n" +
            "precision mediump float;\n" +
            "varying vec2 vTex;\n" +
            "uniform samplerExternalOES sTex;\n" +
            "void main() { gl_FragColor = texture2D(sTex, vTex); }\n";

    private static final String DIRECT_FRAG =
            "#extension GL_OES_EGL_image_external : require\n" +
            "precision highp float;\n" +
            "varying vec2 vTex;\n" +
            "uniform samplerExternalOES sTex;\n" +
            "uniform vec2 uTexel;\n" +
            "uniform float uSharpen, uContrast, uSaturation;\n" +
            "void main() {\n" +
            "  vec3 c = texture2D(sTex, vTex).rgb;\n" +
            "  if (uSharpen > 0.01) {\n" +
            "    vec3 n = texture2D(sTex, clamp(vTex + vec2(0.0, uTexel.y), 0.0, 1.0)).rgb;\n" +
            "    vec3 s = texture2D(sTex, clamp(vTex - vec2(0.0, uTexel.y), 0.0, 1.0)).rgb;\n" +
            "    vec3 e = texture2D(sTex, clamp(vTex + vec2(uTexel.x, 0.0), 0.0, 1.0)).rgb;\n" +
            "    vec3 w = texture2D(sTex, clamp(vTex - vec2(uTexel.x, 0.0), 0.0, 1.0)).rgb;\n" +
            "    c = c + (4.0 * c - n - s - e - w) * uSharpen;\n" +
            "  }\n" +
            "  c = (c - 0.5) * uContrast + 0.5;\n" +
            "  float lum = dot(c, vec3(0.2126, 0.7152, 0.0722));\n" +
            "  gl_FragColor = vec4(clamp(mix(vec3(lum), c, uSaturation), 0.0, 1.0), 1.0);\n" +
            "}\n";

    private static final String BLEND_VERT =
            "attribute vec4 aPos;\n" +
            "attribute vec2 aUv;\n" +
            "varying vec2 vUv;\n" +
            "void main() { gl_Position = aPos; vUv = aUv; }\n";

    // shortcut: linear temporal frame blend (no optical flow vectors); revisit if fast-motion ghosting reported on real-device 24-30fps clips.
    private static final String BLEND_FRAG =
            "precision highp float;\n" +
            "varying vec2 vUv;\n" +
            "uniform sampler2D sPrev;\n" +
            "uniform sampler2D sCurr;\n" +
            "uniform float uBlend;\n" +
            "uniform vec2 uTexel;\n" +
            "uniform float uSharpen, uContrast, uSaturation;\n" +
            "void main() {\n" +
            "  vec3 c = mix(texture2D(sPrev, vUv).rgb, texture2D(sCurr, vUv).rgb, uBlend);\n" +
            "  if (uSharpen > 0.01) {\n" +
            "    vec3 n = mix(texture2D(sPrev, clamp(vUv + vec2(0.0, uTexel.y), 0.0, 1.0)).rgb, texture2D(sCurr, clamp(vUv + vec2(0.0, uTexel.y), 0.0, 1.0)).rgb, uBlend);\n" +
            "    vec3 s = mix(texture2D(sPrev, clamp(vUv - vec2(0.0, uTexel.y), 0.0, 1.0)).rgb, texture2D(sCurr, clamp(vUv - vec2(0.0, uTexel.y), 0.0, 1.0)).rgb, uBlend);\n" +
            "    vec3 e = mix(texture2D(sPrev, clamp(vUv + vec2(uTexel.x, 0.0), 0.0, 1.0)).rgb, texture2D(sCurr, clamp(vUv + vec2(uTexel.x, 0.0), 0.0, 1.0)).rgb, uBlend);\n" +
            "    vec3 w = mix(texture2D(sPrev, clamp(vUv - vec2(uTexel.x, 0.0), 0.0, 1.0)).rgb, texture2D(sCurr, clamp(vUv - vec2(uTexel.x, 0.0), 0.0, 1.0)).rgb, uBlend);\n" +
            "    c = c + (4.0 * c - n - s - e - w) * uSharpen;\n" +
            "  }\n" +
            "  c = (c - 0.5) * uContrast + 0.5;\n" +
            "  float lum = dot(c, vec3(0.2126, 0.7152, 0.0722));\n" +
            "  gl_FragColor = vec4(clamp(mix(vec3(lum), c, uSaturation), 0.0, 1.0), 1.0);\n" +
            "}\n";

    private static final String BLUR_FRAG =
            "precision mediump float;\n" +
            "varying vec2 vUv;\n" +
            "uniform sampler2D sTex;\n" +
            "uniform vec2 uStep;\n" +
            "uniform float uDim;\n" +
            "void main() {\n" +
            "  // 9-tap separable Gaussian using bilinear offsets (5 fetches, zero diamond grid)\n" +
            "  vec3 c = texture2D(sTex, clamp(vUv, 0.0, 1.0)).rgb * 0.227027;\n" +
            "  c += texture2D(sTex, clamp(vUv + uStep * 1.384615, 0.0, 1.0)).rgb * 0.316216;\n" +
            "  c += texture2D(sTex, clamp(vUv - uStep * 1.384615, 0.0, 1.0)).rgb * 0.316216;\n" +
            "  c += texture2D(sTex, clamp(vUv + uStep * 3.230769, 0.0, 1.0)).rgb * 0.070270;\n" +
            "  c += texture2D(sTex, clamp(vUv - uStep * 3.230769, 0.0, 1.0)).rgb * 0.070270;\n" +
            "  gl_FragColor = vec4(c * uDim, 1.0);\n" +
            "}\n";

    private static final float[] QUAD_POS = {-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f};
    private static final float[] UNIT_UV = {0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f};

    private final FloatBuffer posBuf;
    private final FloatBuffer unitUvBuf;
    private final FloatBuffer texBuf;
    private final float[] stMatrix = new float[16];
    private final float[] texCoords = new float[8];
    private final float[] quadCoords = new float[8];

    private SurfaceListener surfaceListener;
    private SurfaceTexture surfaceTexture;
    private Surface outputSurface;

    private int oesTex = 0;
    private int directProg = 0, copyProg = 0, blendProg = 0, kawaseProg = 0;
    private int[] histTex = new int[2];
    private int[] histFbo = new int[2];
    private int[] blurTex = new int[2];
    private int[] blurFbo = new int[2];
    private int fboW = 0, fboH = 0;
    private int blurW = 0, blurH = 0;
    private int currIdx = 0;
    private boolean hasPrev = false;
    private long lastDecodedNs = 0L;

    private final java.util.concurrent.atomic.AtomicInteger pendingFrames = new java.util.concurrent.atomic.AtomicInteger(0);
    private int debugAvail = 0, debugUpdated = 0;
    private volatile boolean hasFrame = false;
    private volatile boolean playing = true;
    private volatile boolean smooth60 = false;
    private volatile boolean coverMode = true;
    private volatile float zoomScale = 1.0f;
    private volatile float blurAmount = 0f;
    private volatile float sourceFps = 30f;
    private volatile int viewW = 1, viewH = 1;
    private volatile int videoW = 9, videoH = 16;
    private volatile int filterMode = FeedStore.VFILTER_OFF;
    private volatile int lastLoggedFilter = -1;
    private volatile boolean lastLoggedBlend = false;

    private long fpsWinStartNs = 0L;
    private int fpsWinCount = 0;
    private volatile float outputFps = 0f;
    private boolean vsyncScheduled = false;

    private final Choreographer.FrameCallback vsyncTick = new Choreographer.FrameCallback() {
        @Override public void doFrame(long frameTimeNanos) {
            vsyncScheduled = false;
            if (playing && FeedStore.shouldInterpolate(smooth60, sourceFps)) {
                requestRender();
                scheduleVsync();
            }
        }
    };

    public VideoGlView(Context ctx) {
        super(ctx);
        setEGLContextClientVersion(2);
        setRenderer(this);
        setRenderMode(RENDERMODE_WHEN_DIRTY);

        posBuf = asBuf(QUAD_POS);
        unitUvBuf = asBuf(UNIT_UV);
        texBuf = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        Matrix.setIdentityM(stMatrix, 0);
        updateCoverTexCoords();
    }

    private static FloatBuffer asBuf(float[] arr) {
        FloatBuffer b = ByteBuffer.allocateDirect(arr.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        b.put(arr).position(0);
        return b;
    }

    public void setSurfaceListener(SurfaceListener listener) {
        this.surfaceListener = listener;
        Surface s = outputSurface;
        if (s != null && s.isValid() && listener != null) listener.onVideoSurfaceReady(s);
    }

    public void setVideoInfo(int dispW, int dispH, float fps) {
        if (dispW > 0 && dispH > 0) {
            this.videoW = dispW;
            this.videoH = dispH;
            updateCoverTexCoords();
        }
        if (fps > 0f) this.sourceFps = fps;
        hasPrev = false;
        updateVsyncState();
        requestRender();
    }

    public void setFilter(int mode) {
        this.filterMode = mode;
        requestRender();
    }

    public void setSmooth60(boolean enabled) {
        this.smooth60 = enabled;
        hasPrev = false;
        updateVsyncState();
        requestRender();
    }

    public void setCoverMode(boolean cover) {
        this.coverMode = cover;
        this.zoomScale = 1.0f;
        updateCoverTexCoords();
        requestRender();
    }

    public boolean isCoverMode() { return coverMode; }

    public void setZoomScale(float scale) {
        float clamped = Math.max(1.0f, Math.min(3.0f, scale));
        if (Math.abs(clamped - this.zoomScale) > 0.01f) {
            this.zoomScale = clamped;
            updateCoverTexCoords();
            requestRender();
        }
    }

    public float getZoomScale() { return zoomScale; }

    public void setBlurAmount(float amount) {
        float clamped = Math.max(0f, Math.min(1f, amount));
        if (Math.abs(clamped - this.blurAmount) > 0.005f) {
            this.blurAmount = clamped;
            requestRender();
        }
    }

    public void setPlayingState(boolean isPlaying) {
        this.playing = isPlaying;
        updateVsyncState();
    }

    public float getOutputFps() { return outputFps; }

    private void updateVsyncState() {
        post(() -> {
            if (playing && FeedStore.shouldInterpolate(smooth60, sourceFps)) {
                scheduleVsync();
            } else if (vsyncScheduled) {
                Choreographer.getInstance().removeFrameCallback(vsyncTick);
                vsyncScheduled = false;
            }
        });
    }

    private void scheduleVsync() {
        if (!vsyncScheduled) {
            vsyncScheduled = true;
            Choreographer.getInstance().postFrameCallback(vsyncTick);
        }
    }

    private void updateCoverTexCoords() {
        float viewAR = Math.max(1f, viewW) / Math.max(1f, viewH);
        float videoAR = Math.max(1f, videoW) / Math.max(1f, videoH);
        float uScale = 1f, vScale = 1f;
        float px = 1f, py = 1f;
        if (coverMode) {
            uScale = videoAR > viewAR ? viewAR / videoAR : 1f;
            vScale = videoAR > viewAR ? 1f : videoAR / viewAR;
        } else {
            // Fit entire video cleanly inside viewport with true black bars (no edge smear)
            px = videoAR < viewAR ? videoAR / viewAR : 1f;
            py = videoAR < viewAR ? 1f : viewAR / videoAR;
        }
        float z = Math.max(1.0f, zoomScale);
        uScale /= z;
        vScale /= z;
        float u0 = 0.5f - 0.5f * uScale, u1 = 0.5f + 0.5f * uScale;
        float v0 = 0.5f - 0.5f * vScale, v1 = 0.5f + 0.5f * vScale;
        synchronized (texCoords) {
            texCoords[0] = u0; texCoords[1] = v0;
            texCoords[2] = u1; texCoords[3] = v0;
            texCoords[4] = u0; texCoords[5] = v1;
            texCoords[6] = u1; texCoords[7] = v1;
            quadCoords[0] = -px; quadCoords[1] = -py;
            quadCoords[2] =  px; quadCoords[3] = -py;
            quadCoords[4] = -px; quadCoords[5] =  py;
            quadCoords[6] =  px; quadCoords[7] =  py;
        }
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        directProg = buildProgram(DIRECT_VERT, DIRECT_FRAG);
        copyProg = buildProgram(DIRECT_VERT, COPY_FRAG);
        blendProg = buildProgram(BLEND_VERT, BLEND_FRAG);
        kawaseProg = buildProgram(BLEND_VERT, BLUR_FRAG);

        int[] ids = new int[1];
        GLES20.glGenTextures(1, ids, 0);
        oesTex = ids[0];
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTex);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);

        releaseSurfaceObjects();
        releaseHistoryFbos();
        releaseBlurFbos();
        surfaceTexture = new SurfaceTexture(oesTex);
        surfaceTexture.setOnFrameAvailableListener(st -> {
            debugAvail++;
            pendingFrames.incrementAndGet();
            requestRender();
        });
        outputSurface = new Surface(surfaceTexture);
        SurfaceListener l = surfaceListener;
        if (l != null) l.onVideoSurfaceReady(outputSurface);
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        viewW = Math.max(1, width);
        viewH = Math.max(1, height);
        GLES20.glViewport(0, 0, viewW, viewH);
        updateCoverTexCoords();
        ensureHistoryFbos();
    }

    private void ensureHistoryFbos() {
        int tw = Math.min(viewW, 1080);
        int th = Math.min(viewH, 1920);
        if (tw <= 0 || th <= 0 || (tw == fboW && th == fboH && histFbo[0] != 0)) return;
        releaseHistoryFbos();
        fboW = tw;
        fboH = th;
        GLES20.glGenTextures(2, histTex, 0);
        GLES20.glGenFramebuffers(2, histFbo, 0);
        for (int i = 0; i < 2; i++) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, histTex[i]);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, fboW, fboH, 0,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, histFbo[i]);
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
                    GLES20.GL_TEXTURE_2D, histTex[i], 0);
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        hasPrev = false;
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        SurfaceTexture st = surfaceTexture;
        if (st == null) return;
        boolean doBlend = FeedStore.shouldInterpolate(smooth60, sourceFps);
        if (doBlend) ensureHistoryFbos();

        int pf = pendingFrames.getAndSet(0);
        if (pf > 0) {
            try {
                // Drain to newest available frame so BufferQueue never stalls on 4K->720p switch
                st.updateTexImage();
                st.getTransformMatrix(stMatrix);
                hasFrame = true;
                debugUpdated++;
                if (DEBUG_LOG && (debugUpdated <= 5 || debugUpdated % 30 == 0)) {
                    Log.i(TAG, "frame #" + debugUpdated + " avail=" + debugAvail + " pf=" + pf
                            + " ts=" + st.getTimestamp() + " blend=" + doBlend + " src=" + videoW + "x" + videoH);
                }
                if (doBlend && histFbo[0] != 0) {
                    if (lastDecodedNs > 0L) hasPrev = true;
                    currIdx = 1 - currIdx;
                    copyOesToFbo(histFbo[currIdx]);
                }
                lastDecodedNs = System.nanoTime();
            } catch (Throwable t) {
                Log.w(TAG, "updateTexImage failed: " + t.getMessage());
            }
        }
        if (!hasFrame) {
            GLES20.glClearColor(0f, 0f, 0f, 1f);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
            return;
        }

        float sharpen = 0f, contrast = 1f, sat = 1f;
        switch (filterMode) {
            case FeedStore.VFILTER_HD: sharpen = 0.55f; contrast = 1.08f; break;
            case FeedStore.VFILTER_VIVID: sat = 1.48f; contrast = 1.05f; break;
            case FeedStore.VFILTER_HD_VIVID: sharpen = 0.55f; contrast = 1.10f; sat = 1.48f; break;
            default: break;
        }

        float bAmt = blurAmount;
        if (bAmt > 0.01f) {
            ensureBlurFbos();
        }
        if (bAmt > 0.01f && blurFbo[0] != 0 && kawaseProg != 0) {
            // Downsample into 1/4-res FBO then run 2-pass separable Gaussian blur (H then V)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, blurFbo[0]);
            GLES20.glViewport(0, 0, blurW, blurH);
            GLES20.glClearColor(0f, 0f, 0f, 1f);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
            if (doBlend && hasPrev && histTex[0] != 0) drawBlended(sharpen, contrast, sat);
            else drawOesDirect(directProg, sharpen, contrast, sat, true);

            float sx = (1.6f * bAmt) / Math.max(1, blurW);
            float sy = (1.6f * bAmt) / Math.max(1, blurH);
            drawGaussian(blurTex[0], blurFbo[1], blurW, blurH, sx, 0f, 1.0f);
            drawGaussian(blurTex[1], blurFbo[0], blurW, blurH, 0f, sy, 1.0f);
            drawGaussian(blurTex[0], blurFbo[1], blurW, blurH, sx * 1.4f, 0f, 1.0f);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
            GLES20.glViewport(0, 0, viewW, viewH);
            drawGaussian(blurTex[1], 0, viewW, viewH, 0f, sy * 1.4f, 1.0f - 0.18f * bAmt);
        } else {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
            GLES20.glViewport(0, 0, viewW, viewH);
            GLES20.glClearColor(0f, 0f, 0f, 1f);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
            if (doBlend && hasPrev && histTex[0] != 0) drawBlended(sharpen, contrast, sat);
            else drawOesDirect(directProg, sharpen, contrast, sat, true);
        }

        // Rolling 1s output FPS
        long now = System.nanoTime();
        if (fpsWinStartNs == 0L) fpsWinStartNs = now;
        fpsWinCount++;
        long span = now - fpsWinStartNs;
        if (span >= 1_000_000_000L) {
            outputFps = (float) (fpsWinCount * 1_000_000_000.0 / span);
            fpsWinStartNs = now;
            fpsWinCount = 0;
        }

        if (lastLoggedFilter != filterMode || lastLoggedBlend != doBlend) {
            lastLoggedFilter = filterMode;
            lastLoggedBlend = doBlend;
            Log.i(TAG, "filter=" + filterMode + " smooth60=" + doBlend + " srcFps=" + sourceFps + " glErr=" + GLES20.glGetError());
        }
    }

    private void drawBlended(float sharpen, float contrast, float sat) {
        float alpha = FeedStore.computeBlendAlpha(System.nanoTime() - lastDecodedNs, sourceFps);
        int prevIdx = 1 - currIdx;
        GLES20.glUseProgram(blendProg);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(blendProg, "uBlend"), alpha);
        GLES20.glUniform2f(GLES20.glGetUniformLocation(blendProg, "uTexel"), 1f / Math.max(1, fboW), 1f / Math.max(1, fboH));
        GLES20.glUniform1f(GLES20.glGetUniformLocation(blendProg, "uSharpen"), sharpen);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(blendProg, "uContrast"), contrast);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(blendProg, "uSaturation"), sat);

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, histTex[prevIdx]);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(blendProg, "sPrev"), 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, histTex[currIdx]);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(blendProg, "sCurr"), 1);

        int aPos = GLES20.glGetAttribLocation(blendProg, "aPos");
        int aUv = GLES20.glGetAttribLocation(blendProg, "aUv");
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, posBuf);
        GLES20.glEnableVertexAttribArray(aUv);
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 0, unitUvBuf);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(aPos);
        GLES20.glDisableVertexAttribArray(aUv);
    }

    private void drawGaussian(int srcTex, int dstFbo, int outW, int outH,
                              float stepX, float stepY, float dim) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, dstFbo);
        GLES20.glViewport(0, 0, outW, outH);
        GLES20.glUseProgram(kawaseProg);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, srcTex);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(kawaseProg, "sTex"), 0);
        GLES20.glUniform2f(GLES20.glGetUniformLocation(kawaseProg, "uStep"), stepX, stepY);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(kawaseProg, "uDim"), dim);
        int aPos = GLES20.glGetAttribLocation(kawaseProg, "aPos");
        int aUv = GLES20.glGetAttribLocation(kawaseProg, "aUv");
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, posBuf);
        GLES20.glEnableVertexAttribArray(aUv);
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 0, unitUvBuf);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(aPos);
        GLES20.glDisableVertexAttribArray(aUv);
    }

    private void ensureBlurFbos() {
        int tw = Math.max(32, viewW / 4);
        int th = Math.max(32, viewH / 4);
        if (tw == blurW && th == blurH && blurFbo[0] != 0) return;
        releaseBlurFbos();
        blurW = tw;
        blurH = th;
        GLES20.glGenTextures(2, blurTex, 0);
        GLES20.glGenFramebuffers(2, blurFbo, 0);
        for (int i = 0; i < 2; i++) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, blurTex[i]);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, blurW, blurH, 0,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, blurFbo[i]);
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
                    GLES20.GL_TEXTURE_2D, blurTex[i], 0);
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
    }

    private void copyOesToFbo(int fbo) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo);
        GLES20.glViewport(0, 0, fboW, fboH);
        GLES20.glClearColor(0f, 0f, 0f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        drawOesDirect(copyProg, 0f, 1f, 1f, false);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
    }

    private void drawOesDirect(int prog, float sharpen, float contrast, float sat, boolean withFilter) {
        GLES20.glUseProgram(prog);
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(prog, "uStMatrix"), 1, false, stMatrix, 0);
        if (withFilter) {
            GLES20.glUniform2f(GLES20.glGetUniformLocation(prog, "uTexel"), 1f / Math.max(1, videoW), 1f / Math.max(1, videoH));
            GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uSharpen"), sharpen);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uContrast"), contrast);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uSaturation"), sat);
        }
        synchronized (texCoords) {
            texBuf.position(0); texBuf.put(texCoords).position(0);
            posBuf.position(0); posBuf.put(quadCoords).position(0);
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTex);
        int aPos = GLES20.glGetAttribLocation(prog, "aPos");
        int aTex = GLES20.glGetAttribLocation(prog, "aTex");
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, posBuf);
        GLES20.glEnableVertexAttribArray(aTex);
        GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 0, texBuf);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(aPos);
        GLES20.glDisableVertexAttribArray(aTex);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (vsyncScheduled) {
            Choreographer.getInstance().removeFrameCallback(vsyncTick);
            vsyncScheduled = false;
        }
        SurfaceListener l = surfaceListener;
        if (l != null) l.onVideoSurfaceDestroyed();
        releaseHistoryFbos();
        releaseBlurFbos();
        releaseSurfaceObjects();
        super.onDetachedFromWindow();
    }

    private void releaseBlurFbos() {
        if (blurFbo[0] != 0 || blurFbo[1] != 0) {
            try { GLES20.glDeleteFramebuffers(2, blurFbo, 0); } catch (Throwable ignored) {}
            blurFbo[0] = 0; blurFbo[1] = 0;
        }
        if (blurTex[0] != 0 || blurTex[1] != 0) {
            try { GLES20.glDeleteTextures(2, blurTex, 0); } catch (Throwable ignored) {}
            blurTex[0] = 0; blurTex[1] = 0;
        }
        blurW = 0; blurH = 0;
    }

    private void releaseHistoryFbos() {
        if (histFbo[0] != 0 || histFbo[1] != 0) {
            try { GLES20.glDeleteFramebuffers(2, histFbo, 0); } catch (Throwable ignored) {}
            histFbo[0] = 0; histFbo[1] = 0;
        }
        if (histTex[0] != 0 || histTex[1] != 0) {
            try { GLES20.glDeleteTextures(2, histTex, 0); } catch (Throwable ignored) {}
            histTex[0] = 0; histTex[1] = 0;
        }
        fboW = 0; fboH = 0; hasPrev = false;
    }

    private void releaseSurfaceObjects() {
        hasFrame = false;
        pendingFrames.set(0);
        hasPrev = false;
        lastDecodedNs = 0L;
        if (outputSurface != null) { try { outputSurface.release(); } catch (Throwable ignored) {} outputSurface = null; }
        if (surfaceTexture != null) { try { surfaceTexture.release(); } catch (Throwable ignored) {} surfaceTexture = null; }
    }

    private static int buildProgram(String vs, String fs) {
        int v = compileShader(GLES20.GL_VERTEX_SHADER, vs);
        int f = compileShader(GLES20.GL_FRAGMENT_SHADER, fs);
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, v);
        GLES20.glAttachShader(p, f);
        GLES20.glLinkProgram(p);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) Log.e(TAG, "Shader link failed: " + GLES20.glGetProgramInfoLog(p));
        return p;
    }

    private static int compileShader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) Log.e(TAG, "Shader compile failed: " + GLES20.glGetShaderInfoLog(s));
        return s;
    }
}
