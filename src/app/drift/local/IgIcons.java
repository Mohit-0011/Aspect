package app.drift.local;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;

public final class IgIcons {
    // Liquid Glass cinema dark tokens (WCAG AA checked)
    public static final int BG_VOID = 0xFF000000;
    public static final int BG_BASE = 0xFF0A0A0E;
    public static final int SURFACE_CARD = 0xFF14141A;
    public static final int SURFACE_ELEVATED = 0xFF1E1E26;
    public static final int BORDER_SUBTLE = 0xFF2E2E38;
    public static final int TEXT_PRIMARY = 0xFFF8FAFC;
    public static final int TEXT_SECONDARY = 0xFFA1A1AA;
    public static final int ACCENT_RED = 0xFFBE123C;
    public static final int ACCENT_RED_TEXT = 0xFFFB7185;
    public static final int ACCENT_GREEN = 0xFF15803D;
    public static final int ACCENT_GREEN_TEXT = 0xFF4ADE80;
    public static final int ACCENT_BLUE = 0xFF1D4ED8;
    public static final int ACCENT_BLUE_TEXT = 0xFF60A5FA;

    // Back-compat aliases
    public static final int IG_BLACK = BG_VOID;
    public static final int IG_WHITE = TEXT_PRIMARY;
    public static final int IG_GRAY = TEXT_SECONDARY;
    public static final int IG_SHEET = SURFACE_ELEVATED;
    public static final int IG_DIVIDER = BORDER_SUBTLE;
    public static final int IG_RED = ACCENT_RED;
    public static final int IG_BLUE = ACCENT_BLUE;

    public static int accentFill(int theme) {
        switch (theme) {
            case FeedStore.THEME_BLUE: return ACCENT_BLUE;
            case FeedStore.THEME_EMERALD: return ACCENT_GREEN;
            case FeedStore.THEME_MONO: return TEXT_PRIMARY;
            case FeedStore.THEME_CINEMA_VAULT: return 0xFFF4F1EA;
            case FeedStore.THEME_VISION_GLASS: return 0xFF0369A1;
            case FeedStore.THEME_EDITORIAL_LIGHT: return 0xFFC8001E;
            default: return ACCENT_RED;
        }
    }

    public static int accentText(int theme) {
        switch (theme) {
            case FeedStore.THEME_BLUE: return ACCENT_BLUE_TEXT;
            case FeedStore.THEME_EMERALD: return ACCENT_GREEN_TEXT;
            case FeedStore.THEME_MONO: return 0xFFE4E4E7;
            case FeedStore.THEME_CINEMA_VAULT: return 0xFFE5DFD3;
            case FeedStore.THEME_VISION_GLASS: return 0xFF67E8F9;
            case FeedStore.THEME_EDITORIAL_LIGHT: return 0xFFB8001B;
            default: return ACCENT_RED_TEXT;
        }
    }

    public static int accentOnFill(int theme) {
        if (theme == FeedStore.THEME_MONO || theme == FeedStore.THEME_CINEMA_VAULT) return 0xFF090B10;
        return theme == FeedStore.THEME_EDITORIAL_LIGHT ? 0xFFFFFFFF : TEXT_PRIMARY;
    }

    public static int textPrimary(int theme) {
        if (theme == FeedStore.THEME_EDITORIAL_LIGHT) return 0xFF1C1917;
        if (theme == FeedStore.THEME_CINEMA_VAULT) return 0xFFF4F1EA;
        return TEXT_PRIMARY;
    }

    public static int textSecondary(int theme) {
        if (theme == FeedStore.THEME_EDITORIAL_LIGHT) return 0xFF57534E;
        if (theme == FeedStore.THEME_CINEMA_VAULT) return 0xFFA7ACB8;
        return TEXT_SECONDARY;
    }

    public static int hairline(int theme) {
        if (theme == FeedStore.THEME_EDITORIAL_LIGHT) return 0x221C1917;
        if (theme == FeedStore.THEME_CINEMA_VAULT) return 0x24E5DFD3;
        if (theme == FeedStore.THEME_VISION_GLASS) return 0x36FFFFFF;
        return 0x22FFFFFF;
    }

    public static int dockFgInactive(int theme) {
        return theme == FeedStore.THEME_EDITORIAL_LIGHT ? 0xFFF8F7F4 : TEXT_PRIMARY;
    }

    public static Typeface titleTypeface(int theme) {
        if (theme == FeedStore.THEME_EDITORIAL_LIGHT) {
            return Typeface.create(Typeface.SERIF, Typeface.BOLD);
        }
        return Typeface.create("sans-serif-medium", Typeface.BOLD);
    }

    public static int headerColor(int theme, int glassLevel) {
        if (theme == FeedStore.THEME_EDITORIAL_LIGHT) {
            return LiquidGlass.withAlpha(0xF8F7F4, glassLevel == FeedStore.GLASS_SOLID ? 1.0f : 0.90f);
        }
        if (theme == FeedStore.THEME_CINEMA_VAULT) {
            return LiquidGlass.withAlpha(0x090B10, glassLevel == FeedStore.GLASS_SOLID ? 1.0f : 0.86f);
        }
        return LiquidGlass.withAlpha(0x0E0E18,
                glassLevel == FeedStore.GLASS_SOLID ? 1.0f : Math.min(0.86f, LiquidGlass.surfaceAlpha(glassLevel) + 0.14f));
    }

    public static void hideDecorative(View v) {
        if (v != null) v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public enum Kind {
        PLAY, PAUSE, PREV, NEXT,
        PLAYLIST, PLUS, FOLDER, VIDEO_FILE,
        FILTER, MOTION_60, SOUND_ON, SOUND_OFF,
        SHARE, MORE, LOOP, SHUFFLE,
        CLOSE, CHECK, REFRESH, INFO, TRASH, CHEVRON_DOWN,
        SETTINGS, FULLSCREEN, FULLSCREEN_EXIT, LANDSCAPE_MODE, VERTICAL_MODE, SEARCH
    }

    private IgIcons() {}

    public static Drawable of(Kind kind, int color, float strokeDp, float density) {
        return new IconDrawable(kind, color, strokeDp * density);
    }

    public static Drawable of(Kind kind, int color) {
        return new IconDrawable(kind, color, -1f);
    }

    public static Drawable ripple(int fill, int stroke, int radiusDp, float density) {
        GradientDrawable content = new GradientDrawable();
        content.setColor(fill);
        content.setCornerRadius(radiusDp * density);
        if (stroke != 0) content.setStroke(Math.max(1, Math.round(density)), stroke);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(radiusDp * density);
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), content, mask);
    }

    public static Drawable circleRipple(int fill, int stroke, float density) {
        GradientDrawable content = new GradientDrawable();
        content.setShape(GradientDrawable.OVAL);
        content.setColor(fill);
        if (stroke != 0) content.setStroke(Math.max(1, Math.round(density)), stroke);
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(0xFFFFFFFF);
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), content, mask);
    }

    private static final class IconDrawable extends Drawable {
        private final Kind kind;
        private final Paint p;
        private final float forcedStroke;
        private final Path path = new Path();
        private final RectF rf = new RectF();

        IconDrawable(Kind kind, int color, float forcedStroke) {
            this.kind = kind;
            this.forcedStroke = forcedStroke;
            p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(color);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(Canvas c) {
            int w = getBounds().width();
            int h = getBounds().height();
            float s = Math.min(w, h);
            if (s <= 0f) return;
            c.save();
            c.translate(getBounds().left + (w - s) * 0.5f, getBounds().top + (h - s) * 0.5f);
            float u = s / 24f;
            float stroke = forcedStroke > 0f ? forcedStroke : s * 0.085f;
            p.setStrokeWidth(stroke);
            p.setStyle(Paint.Style.STROKE);

            switch (kind) {
                case PLAY:
                    p.setStyle(Paint.Style.FILL);
                    path.reset();
                    path.moveTo(7.4f * u, 4.8f * u);
                    path.lineTo(19.6f * u, 12f * u);
                    path.lineTo(7.4f * u, 19.2f * u);
                    path.close();
                    c.drawPath(path, p);
                    break;
                case PAUSE:
                    p.setStyle(Paint.Style.FILL);
                    rf.set(6.4f * u, 5f * u, 10.2f * u, 19f * u);
                    c.drawRoundRect(rf, 1.2f * u, 1.2f * u, p);
                    rf.set(13.8f * u, 5f * u, 17.6f * u, 19f * u);
                    c.drawRoundRect(rf, 1.2f * u, 1.2f * u, p);
                    break;
                case PREV:
                    p.setStyle(Paint.Style.FILL);
                    path.reset();
                    path.moveTo(16f * u, 6f * u);
                    path.lineTo(8f * u, 12f * u);
                    path.lineTo(16f * u, 18f * u);
                    path.close();
                    c.drawPath(path, p);
                    break;
                case NEXT:
                    p.setStyle(Paint.Style.FILL);
                    path.reset();
                    path.moveTo(8f * u, 6f * u);
                    path.lineTo(16f * u, 12f * u);
                    path.lineTo(8f * u, 18f * u);
                    path.close();
                    c.drawPath(path, p);
                    break;
                case PLAYLIST:
                    c.drawLine(3.5f * u, 7f * u, 16f * u, 7f * u, p);
                    c.drawLine(3.5f * u, 12f * u, 16f * u, 12f * u, p);
                    c.drawLine(3.5f * u, 17f * u, 11.5f * u, 17f * u, p);
                    c.drawLine(17.5f * u, 13.5f * u, 17.5f * u, 19.5f * u, p);
                    c.drawLine(14.5f * u, 16.5f * u, 20.5f * u, 16.5f * u, p);
                    break;
                case PLUS:
                    rf.set(3.5f * u, 3.5f * u, 20.5f * u, 20.5f * u);
                    c.drawRoundRect(rf, 5f * u, 5f * u, p);
                    c.drawLine(12f * u, 8f * u, 12f * u, 16f * u, p);
                    c.drawLine(8f * u, 12f * u, 16f * u, 12f * u, p);
                    break;
                case FOLDER:
                    path.reset();
                    path.moveTo(3f * u, 6.5f * u);
                    path.lineTo(9.2f * u, 6.5f * u);
                    path.lineTo(11.4f * u, 8.8f * u);
                    path.lineTo(21f * u, 8.8f * u);
                    path.lineTo(21f * u, 19f * u);
                    path.lineTo(3f * u, 19f * u);
                    path.close();
                    c.drawPath(path, p);
                    break;
                case VIDEO_FILE:
                    rf.set(3f * u, 5f * u, 21f * u, 19f * u);
                    c.drawRoundRect(rf, 3f * u, 3f * u, p);
                    p.setStyle(Paint.Style.FILL);
                    path.reset();
                    path.moveTo(10f * u, 9f * u);
                    path.lineTo(15.6f * u, 12f * u);
                    path.lineTo(10f * u, 15f * u);
                    path.close();
                    c.drawPath(path, p);
                    break;
                case FILTER:
                    c.drawLine(4f * u, 7f * u, 20f * u, 7f * u, p);
                    c.drawLine(4f * u, 12f * u, 20f * u, 12f * u, p);
                    c.drawLine(4f * u, 17f * u, 20f * u, 17f * u, p);
                    p.setStyle(Paint.Style.FILL);
                    c.drawCircle(9f * u, 7f * u, 2.2f * u, p);
                    c.drawCircle(15.5f * u, 12f * u, 2.2f * u, p);
                    c.drawCircle(10.5f * u, 17f * u, 2.2f * u, p);
                    break;
                case MOTION_60:
                    rf.set(3f * u, 4.5f * u, 21f * u, 22.5f * u);
                    c.drawArc(rf, 185f, 170f, false, p);
                    c.drawLine(12f * u, 14.5f * u, 16.5f * u, 8.8f * u, p);
                    p.setStyle(Paint.Style.FILL);
                    c.drawCircle(12f * u, 14.8f * u, 2.0f * u, p);
                    p.setStyle(Paint.Style.STROKE);
                    c.drawLine(5.5f * u, 18.5f * u, 18.5f * u, 18.5f * u, p);
                    break;
                case SOUND_ON:
                    p.setStyle(Paint.Style.FILL);
                    path.reset();
                    path.moveTo(3.5f * u, 9.2f * u);
                    path.lineTo(7.6f * u, 9.2f * u);
                    path.lineTo(12.2f * u, 5.2f * u);
                    path.lineTo(12.2f * u, 18.8f * u);
                    path.lineTo(7.6f * u, 14.8f * u);
                    path.lineTo(3.5f * u, 14.8f * u);
                    path.close();
                    c.drawPath(path, p);
                    p.setStyle(Paint.Style.STROKE);
                    rf.set(10.5f * u, 8.2f * u, 16.5f * u, 15.8f * u);
                    c.drawArc(rf, -50f, 100f, false, p);
                    rf.set(10.0f * u, 5.2f * u, 20.5f * u, 18.8f * u);
                    c.drawArc(rf, -52f, 104f, false, p);
                    break;
                case SOUND_OFF:
                    p.setStyle(Paint.Style.FILL);
                    path.reset();
                    path.moveTo(3.5f * u, 9.2f * u);
                    path.lineTo(7.6f * u, 9.2f * u);
                    path.lineTo(12.2f * u, 5.2f * u);
                    path.lineTo(12.2f * u, 18.8f * u);
                    path.lineTo(7.6f * u, 14.8f * u);
                    path.lineTo(3.5f * u, 14.8f * u);
                    path.close();
                    c.drawPath(path, p);
                    p.setStyle(Paint.Style.STROKE);
                    c.drawLine(15.5f * u, 9.2f * u, 20.8f * u, 14.8f * u, p);
                    c.drawLine(20.8f * u, 9.2f * u, 15.5f * u, 14.8f * u, p);
                    break;
                case SHARE:
                    path.reset();
                    path.moveTo(21.5f * u, 3.5f * u);
                    path.lineTo(2.6f * u, 10.3f * u);
                    path.lineTo(9.8f * u, 13.7f * u);
                    path.lineTo(13.6f * u, 20.9f * u);
                    path.close();
                    path.moveTo(21.5f * u, 3.5f * u);
                    path.lineTo(9.8f * u, 13.7f * u);
                    c.drawPath(path, p);
                    break;
                case MORE:
                    p.setStyle(Paint.Style.FILL);
                    c.drawCircle(12f * u, 5.5f * u, 1.85f * u, p);
                    c.drawCircle(12f * u, 12f * u, 1.85f * u, p);
                    c.drawCircle(12f * u, 18.5f * u, 1.85f * u, p);
                    break;
                case LOOP:
                    rf.set(4f * u, 6.5f * u, 20f * u, 17.5f * u);
                    c.drawRoundRect(rf, 4f * u, 4f * u, p);
                    c.drawLine(15f * u, 4f * u, 18f * u, 6.5f * u, p);
                    c.drawLine(15f * u, 9f * u, 18f * u, 6.5f * u, p);
                    break;
                case SHUFFLE:
                    c.drawLine(3f * u, 7f * u, 8.5f * u, 7f * u, p);
                    c.drawLine(8.5f * u, 7f * u, 15.5f * u, 17f * u, p);
                    c.drawLine(15.5f * u, 17f * u, 21f * u, 17f * u, p);
                    c.drawLine(3f * u, 17f * u, 8.5f * u, 17f * u, p);
                    c.drawLine(8.5f * u, 17f * u, 15.5f * u, 7f * u, p);
                    c.drawLine(15.5f * u, 7f * u, 21f * u, 7f * u, p);
                    break;
                case CLOSE:
                    c.drawLine(6f * u, 6f * u, 18f * u, 18f * u, p);
                    c.drawLine(18f * u, 6f * u, 6f * u, 18f * u, p);
                    break;
                case CHECK:
                    path.reset();
                    path.moveTo(4.5f * u, 12.5f * u);
                    path.lineTo(9.8f * u, 17.8f * u);
                    path.lineTo(19.5f * u, 6.5f * u);
                    c.drawPath(path, p);
                    break;
                case REFRESH:
                    rf.set(4.5f * u, 4.5f * u, 19.5f * u, 19.5f * u);
                    c.drawArc(rf, 25f, 300f, false, p);
                    c.drawLine(16.8f * u, 4.2f * u, 18.8f * u, 8.6f * u, p);
                    c.drawLine(14.0f * u, 8.4f * u, 18.8f * u, 8.6f * u, p);
                    break;
                case INFO:
                    c.drawCircle(12f * u, 12f * u, 9.2f * u, p);
                    c.drawLine(12f * u, 11f * u, 12f * u, 16.5f * u, p);
                    p.setStyle(Paint.Style.FILL);
                    c.drawCircle(12f * u, 7.6f * u, 1.25f * u, p);
                    break;
                case TRASH:
                    c.drawLine(4.5f * u, 7f * u, 19.5f * u, 7f * u, p);
                    c.drawLine(9f * u, 4.5f * u, 15f * u, 4.5f * u, p);
                    path.reset();
                    path.moveTo(6.5f * u, 7f * u);
                    path.lineTo(7.8f * u, 19.5f * u);
                    path.lineTo(16.2f * u, 19.5f * u);
                    path.lineTo(17.5f * u, 7f * u);
                    c.drawPath(path, p);
                    break;
                case CHEVRON_DOWN:
                    path.reset();
                    path.moveTo(6.5f * u, 9.5f * u);
                    path.lineTo(12f * u, 15.0f * u);
                    path.lineTo(17.5f * u, 9.5f * u);
                    c.drawPath(path, p);
                    break;
                case SETTINGS:
                    c.drawCircle(12f * u, 12f * u, 3.2f * u, p);
                    c.drawCircle(12f * u, 12f * u, 7.5f * u, p);
                    for (int a = 0; a < 8; a++) {
                        double rad = a * Math.PI / 4.0;
                        float x1 = 12f + (float) Math.cos(rad) * 7.6f;
                        float y1 = 12f + (float) Math.sin(rad) * 7.6f;
                        float x2 = 12f + (float) Math.cos(rad) * 10.1f;
                        float y2 = 12f + (float) Math.sin(rad) * 10.1f;
                        c.drawLine(x1 * u, y1 * u, x2 * u, y2 * u, p);
                    }
                    break;
                case FULLSCREEN:
                    c.drawLine(4f * u, 9f * u, 4f * u, 4f * u, p);
                    c.drawLine(4f * u, 4f * u, 9f * u, 4f * u, p);
                    c.drawLine(20f * u, 9f * u, 20f * u, 4f * u, p);
                    c.drawLine(20f * u, 4f * u, 15f * u, 4f * u, p);
                    c.drawLine(4f * u, 15f * u, 4f * u, 20f * u, p);
                    c.drawLine(4f * u, 20f * u, 9f * u, 20f * u, p);
                    c.drawLine(20f * u, 15f * u, 20f * u, 20f * u, p);
                    c.drawLine(20f * u, 20f * u, 15f * u, 20f * u, p);
                    break;
                case FULLSCREEN_EXIT:
                    c.drawLine(9f * u, 4f * u, 9f * u, 9f * u, p);
                    c.drawLine(4f * u, 9f * u, 9f * u, 9f * u, p);
                    c.drawLine(15f * u, 4f * u, 15f * u, 9f * u, p);
                    c.drawLine(15f * u, 9f * u, 20f * u, 9f * u, p);
                    c.drawLine(9f * u, 20f * u, 9f * u, 15f * u, p);
                    c.drawLine(4f * u, 15f * u, 9f * u, 15f * u, p);
                    c.drawLine(15f * u, 20f * u, 15f * u, 15f * u, p);
                    c.drawLine(15f * u, 15f * u, 20f * u, 15f * u, p);
                    break;
                case LANDSCAPE_MODE:
                    rf.set(2.5f * u, 6f * u, 21.5f * u, 18f * u);
                    c.drawRoundRect(rf, 2.5f * u, 2.5f * u, p);
                    c.drawLine(6f * u, 14.5f * u, 18f * u, 14.5f * u, p);
                    break;
                case VERTICAL_MODE:
                    rf.set(6f * u, 2.5f * u, 18f * u, 21.5f * u);
                    c.drawRoundRect(rf, 2.8f * u, 2.8f * u, p);
                    c.drawLine(9.5f * u, 18f * u, 14.5f * u, 18f * u, p);
                    break;
                case SEARCH:
                    c.drawCircle(10.8f * u, 10.8f * u, 6.4f * u, p);
                    c.drawLine(15.6f * u, 15.6f * u, 20.0f * u, 20.0f * u, p);
                    break;
            }
            c.restore();
        }

        @Override public void setAlpha(int alpha) { p.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
        @SuppressWarnings("deprecation")
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
