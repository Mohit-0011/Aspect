package io.github.mohit0011.aspect;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;

import java.util.function.Supplier;

public final class LiquidGlass {
    private LiquidGlass() {}

    public static float surfaceAlpha(int glassLevel) {
        switch (glassLevel) {
            case FeedStore.GLASS_TRANSLUCENT: return 0.24f;
            case FeedStore.GLASS_FROSTED: return 0.58f;
            case FeedStore.GLASS_SOLID: return 0.96f;
            case FeedStore.GLASS_BALANCED:
            default: return 0.38f;
        }
    }

    public static boolean blurAllowed(int glassLevel) {
        return glassLevel != FeedStore.GLASS_SOLID;
    }

    public static float blurStrength(int glassLevel) {
        switch (glassLevel) {
            case FeedStore.GLASS_TRANSLUCENT: return 0.65f;
            case FeedStore.GLASS_FROSTED: return 1.0f;
            case FeedStore.GLASS_SOLID: return 0.0f;
            case FeedStore.GLASS_BALANCED:
            default: return 0.85f;
        }
    }

    public static int withAlpha(int rgb, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        return (a << 24) | (rgb & 0x00FFFFFF);
    }

    public static Drawable card(int glassLevel, int radiusDp, float density) {
        return card(glassLevel, radiusDp, density, FeedStore.THEME_CRIMSON);
    }

    public static Drawable card(int glassLevel, int radiusDp, float density, int theme) {
        boolean solid = glassLevel == FeedStore.GLASS_SOLID;
        float r = radiusDp * density;
        if (theme == FeedStore.THEME_EDITORIAL_LIGHT) {
            int base = withAlpha(0xFFFFFF, solid ? 1.0f : Math.max(0.84f, surfaceAlpha(glassLevel) + 0.44f));
            return new GlassDrawable(base, r, density, 0xFF1C1917, 0.02f, 0.0f, 0.14f, 0.10f);
        }
        if (theme == FeedStore.THEME_CINEMA_VAULT) {
            int base = withAlpha(0x121620, solid ? 0.98f : Math.max(0.62f, surfaceAlpha(glassLevel) + 0.24f));
            return new GlassDrawable(base, r, density, 0xFFE5DFD3, solid ? 0.03f : 0.10f, 0.01f, 0.22f, 0.07f);
        }
        if (theme == FeedStore.THEME_VISION_GLASS) {
            int base = withAlpha(0x10182E, Math.min(0.94f, surfaceAlpha(glassLevel)));
            return new GlassDrawable(base, r, density, 0xFFFFFFFF, solid ? 0.06f : 0.34f, 0.04f, 0.58f, 0.18f);
        }
        int base = withAlpha(0x181826, surfaceAlpha(glassLevel));
        return new GlassDrawable(base, r, density, 0xFFFFFFFF,
                solid ? 0.05f : 0.24f, solid ? 0.01f : 0.03f,
                solid ? 0.20f : 0.44f, solid ? 0.12f : 0.14f);
    }

    public static Drawable glassPill(int glassLevel, int radiusDp, float density) {
        return glassPill(glassLevel, radiusDp, density, FeedStore.THEME_CRIMSON);
    }

    public static Drawable glassPill(int glassLevel, int radiusDp, float density, int theme) {
        float r = radiusDp * density;
        boolean solid = glassLevel == FeedStore.GLASS_SOLID;
        if (theme == FeedStore.THEME_EDITORIAL_LIGHT) {
            int base = withAlpha(0xFFFFFF, solid ? 1.0f : 0.92f);
            Drawable body = new GlassDrawable(base, r, density, 0xFF1C1917, 0.0f, 0.0f, 0.16f, 0.14f);
            return wrapRipple(body, r, 0x1F1C1917);
        }
        if (theme == FeedStore.THEME_CINEMA_VAULT) {
            int base = withAlpha(0x171C28, solid ? 0.98f : Math.min(0.92f, surfaceAlpha(glassLevel) + 0.28f));
            Drawable body = new GlassDrawable(base, r, density, 0xFFE5DFD3, solid ? 0.04f : 0.14f, 0.02f, 0.26f, 0.08f);
            return wrapRipple(body, r, 0x33FFFFFF);
        }
        if (theme == FeedStore.THEME_VISION_GLASS) {
            int base = withAlpha(0x14203B, Math.min(0.92f, surfaceAlpha(glassLevel) + 0.04f));
            Drawable body = new GlassDrawable(base, r, density, 0xFFE0F7FF, solid ? 0.06f : 0.36f, 0.05f, 0.62f, 0.22f);
            return wrapRipple(body, r, 0x4467E8F9);
        }
        int base = withAlpha(0x1D1D2E, Math.min(0.95f, surfaceAlpha(glassLevel) + 0.06f));
        Drawable body = new GlassDrawable(base, r, density, 0xFFFFFFFF,
                solid ? 0.05f : 0.30f, 0.03f, solid ? 0.22f : 0.52f, solid ? 0.14f : 0.16f);
        return wrapRipple(body, r, 0x3DFFFFFF);
    }

    public static Drawable dockBar(int glassLevel, float density) {
        return dockBar(glassLevel, density, FeedStore.THEME_CRIMSON);
    }

    public static Drawable dockBar(int glassLevel, float density, int theme) {
        float r = 999f * density;
        boolean solid = glassLevel == FeedStore.GLASS_SOLID;
        if (theme == FeedStore.THEME_EDITORIAL_LIGHT) {
            return new GlassDrawable(0xEE1C1917, r, density, 0xFFFFFFFF, 0.06f, 0.0f, 0.18f, 0.08f);
        }
        if (theme == FeedStore.THEME_CINEMA_VAULT) {
            return new GlassDrawable(withAlpha(0x0D1017, 0.90f), r, density, 0xFFE5DFD3, 0.12f, 0.02f, 0.28f, 0.08f);
        }
        if (theme == FeedStore.THEME_VISION_GLASS) {
            int base = withAlpha(0x0E162B, Math.min(0.92f, surfaceAlpha(glassLevel) + 0.12f));
            return new GlassDrawable(base, r, density, 0xFFE0F7FF, solid ? 0.06f : 0.38f, 0.06f, 0.66f, 0.24f);
        }
        int base = withAlpha(0x12121E, Math.min(0.96f, surfaceAlpha(glassLevel) + 0.16f));
        return new GlassDrawable(base, r, density, 0xFFFFFFFF,
                solid ? 0.06f : 0.30f, 0.04f, solid ? 0.24f : 0.54f, solid ? 0.14f : 0.18f);
    }

    public static Drawable accentPill(int theme, int radiusDp, float density) {
        float r = radiusDp * density;
        int fill = IgIcons.accentFill(theme);
        boolean darkOnLight = theme == FeedStore.THEME_MONO || theme == FeedStore.THEME_CINEMA_VAULT;
        Drawable body = new GlassDrawable(fill, r, density, 0xFFFFFFFF,
                darkOnLight ? 0.0f : 0.22f, 0.0f, darkOnLight ? 0.25f : 0.44f, 0.12f);
        return wrapRipple(body, r, darkOnLight ? 0x33000000 : 0x3DFFFFFF);
    }

    public static Drawable circleGlass(int fill, int rimTopAlpha255, int radiusUnused, float density) {
        GlassDrawable body = new GlassDrawable(fill, 999f * density, density, 0xFFFFFFFF,
                0.18f, 0.02f, rimTopAlpha255 / 255f, 0.10f);
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(0xFFFFFFFF);
        return new RippleDrawable(ColorStateList.valueOf(0x38FFFFFF), body, mask);
    }

    public static Drawable circleAccent(int theme, float density) {
        int fill = IgIcons.accentFill(theme);
        boolean darkOnLight = theme == FeedStore.THEME_MONO || theme == FeedStore.THEME_CINEMA_VAULT;
        GlassDrawable body = new GlassDrawable(fill, 999f * density, density, 0xFFFFFFFF,
                darkOnLight ? 0.0f : 0.24f, 0.0f, darkOnLight ? 0.30f : 0.46f, 0.14f);
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(0xFFFFFFFF);
        return new RippleDrawable(ColorStateList.valueOf(darkOnLight ? 0x33000000 : 0x44FFFFFF), body, mask);
    }

    public static Drawable rowRipple(int radiusDp, float density) {
        return rowRipple(radiusDp, density, FeedStore.THEME_CRIMSON);
    }

    public static Drawable rowRipple(int radiusDp, float density, int theme) {
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(radiusDp * density);
        int ripple = theme == FeedStore.THEME_EDITORIAL_LIGHT ? 0x1A1C1917 : 0x28FFFFFF;
        return new RippleDrawable(ColorStateList.valueOf(ripple), null, mask);
    }

    private static Drawable wrapRipple(Drawable content, float radiusPx, int rippleColor) {
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(radiusPx);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    public static void attachSpringPress(View v, Supplier<Spring.Params> paramsSupplier) {
        final SpringDriver driver = new SpringDriver();
        v.setOnTouchListener((view, ev) -> {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                Spring.Params p = paramsSupplier.get();
                driver.start(view.getScaleX(), 0f, 0.94f, p, 0.002f, 0.02f, new SpringDriver.Listener() {
                    @Override public void onUpdate(float val) {
                        view.setScaleX(val);
                        view.setScaleY(val);
                    }
                    @Override public void onSettled(float val) {}
                });
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                Spring.Params p = paramsSupplier.get();
                driver.start(view.getScaleX(), 0f, 1f, p, 0.002f, 0.02f, new SpringDriver.Listener() {
                    @Override public void onUpdate(float val) {
                        view.setScaleX(val);
                        view.setScaleY(val);
                    }
                    @Override public void onSettled(float val) {
                        view.setScaleX(1f);
                        view.setScaleY(1f);
                    }
                });
            }
            return false;
        });
    }

    public static void applyModalBlur(Activity host, boolean enabled, int glassLevel) {
        if (host == null || Build.VERSION.SDK_INT < 31) return;
        View target = host.findViewById(android.R.id.content);
        if (target == null) return;
        if (enabled && blurAllowed(glassLevel)) {
            float r = 8f + 6f * blurStrength(glassLevel);
            target.setRenderEffect(RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP));
        } else {
            target.setRenderEffect(null);
        }
    }

    public static Drawable ambientWallpaper(int theme, int glassLevel) {
        if (theme == FeedStore.THEME_EDITORIAL_LIGHT) {
            return new ColorDrawable(0xFFF8F7F4);
        }
        if (glassLevel == FeedStore.GLASS_SOLID) {
            return new ColorDrawable(theme == FeedStore.THEME_CINEMA_VAULT ? 0xFF090B10 : 0xFF07070A);
        }
        switch (theme) {
            case FeedStore.THEME_CINEMA_VAULT:
                return new AmbientDrawable(0xFF090B10, 0xFF28344B, 0.42f, 0xFF1A2233, 0.46f, 0xFF3A342A, 0.22f);
            case FeedStore.THEME_VISION_GLASS:
                return new AmbientDrawable(0xFF060916, 0xFF00D4FF, 0.68f, 0xFFF43F9E, 0.62f, 0xFF2563EB, 0.72f);
            case FeedStore.THEME_BLUE:
                return new AmbientDrawable(0xFF040A1A, 0xFF2563EB, 0.78f, 0xFF06B6D4, 0.62f, 0xFF7C3AED, 0.56f);
            case FeedStore.THEME_EMERALD:
                return new AmbientDrawable(0xFF04120F, 0xFF10B981, 0.72f, 0xFF0EA5E9, 0.60f, 0xFF6D28D9, 0.50f);
            case FeedStore.THEME_MONO:
                return new AmbientDrawable(0xFF07080F, 0xFFCBD5E1, 0.38f, 0xFF4F46E5, 0.44f, 0xFF0EA5E9, 0.34f);
            case FeedStore.THEME_CRIMSON:
            default:
                return new AmbientDrawable(0xFF0B0616, 0xFFF43F5E, 0.72f, 0xFF7C3AED, 0.66f, 0xFF06B6D4, 0.42f);
        }
    }

    public static Drawable bottomScrim() {
        return bottomScrim(FeedStore.THEME_CRIMSON);
    }

    public static Drawable bottomScrim(int theme) {
        if (theme == FeedStore.THEME_EDITORIAL_LIGHT) {
            return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x00F8F7F4, 0xD8F8F7F4, 0xFAF8F7F4});
        }
        if (theme == FeedStore.THEME_CINEMA_VAULT) {
            return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x00090B10, 0xCC090B10, 0xF5090B10});
        }
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0xB8080612, 0xEE080612});
    }

    public static void maybeHaptic(View v, boolean enabled, int constant) {
        if (enabled && v != null) {
            v.performHapticFeedback(constant);
        }
    }

    private static final class AmbientDrawable extends Drawable {
        private final int orbA, orbB, orbC;
        private final float aA, aB, aC;
        private final Paint pA = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pB = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pC = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint base = new Paint();

        AmbientDrawable(int baseColor, int orbA, float aA, int orbB, float aB, int orbC, float aC) {
            this.orbA = orbA; this.aA = aA;
            this.orbB = orbB; this.aB = aB;
            this.orbC = orbC; this.aC = aC;
            base.setColor(baseColor);
        }

        @Override protected void onBoundsChange(Rect b) {
            super.onBoundsChange(b);
            float w = Math.max(1f, b.width());
            float h = Math.max(1f, b.height());
            pA.setShader(new RadialGradient(w * 0.14f, h * 0.12f, Math.max(w, h) * 0.68f,
                    withAlpha(orbA, aA), withAlpha(orbA, 0f), Shader.TileMode.CLAMP));
            pB.setShader(new RadialGradient(w * 0.88f, h * 0.56f, Math.max(w, h) * 0.72f,
                    withAlpha(orbB, aB), withAlpha(orbB, 0f), Shader.TileMode.CLAMP));
            pC.setShader(new RadialGradient(w * 0.28f, h * 0.88f, Math.max(w, h) * 0.60f,
                    withAlpha(orbC, aC), withAlpha(orbC, 0f), Shader.TileMode.CLAMP));
        }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            c.drawRect(b, base);
            c.drawRect(b, pB);
            c.drawRect(b, pA);
            c.drawRect(b, pC);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @SuppressWarnings("deprecation")
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    private static final class GlassDrawable extends Drawable {
        private final float radius;
        private final float strokeW;
        private final int rimRgb;
        private final float specTop;
        private final float specBot;
        private final float rimTop;
        private final float rimBot;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint specPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        GlassDrawable(int baseColor, float radius, float density, int rimRgb,
                      float specTop, float specBot, float rimTop, float rimBot) {
            this.radius = radius;
            this.strokeW = Math.max(1f, density * 1.0f);
            this.rimRgb = rimRgb;
            this.specTop = specTop;
            this.specBot = specBot;
            this.rimTop = rimTop;
            this.rimBot = rimBot;
            fillPaint.setColor(baseColor);
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(strokeW);
        }

        @Override
        protected void onBoundsChange(Rect b) {
            super.onBoundsChange(b);
            float h = Math.max(1f, b.height());
            specPaint.setShader(new LinearGradient(b.left, b.top, b.left, b.top + h * 0.55f,
                    withAlpha(Color.WHITE, specTop), withAlpha(Color.WHITE, specBot),
                    Shader.TileMode.CLAMP));
            rimPaint.setShader(new LinearGradient(b.left, b.top, b.right * 0.25f + b.left * 0.75f, b.bottom,
                    withAlpha(rimRgb, rimTop), withAlpha(rimRgb, rimBot),
                    Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float r = Math.min(radius, Math.min(b.width(), b.height()) * 0.5f);
            float half = strokeW * 0.5f;
            rf.set(b.left + half, b.top + half, b.right - half, b.bottom - half);
            c.drawRoundRect(rf, r, r, fillPaint);
            if (specTop > 0.005f) c.drawRoundRect(rf, r, r, specPaint);
            c.drawRoundRect(rf, r, r, rimPaint);
        }

        @Override public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
            specPaint.setAlpha(alpha);
            rimPaint.setAlpha(alpha);
        }

        @Override public void setColorFilter(ColorFilter cf) {
            fillPaint.setColorFilter(cf);
            specPaint.setColorFilter(cf);
            rimPaint.setColorFilter(cf);
        }

        @SuppressWarnings("deprecation")
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
