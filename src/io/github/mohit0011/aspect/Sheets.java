package io.github.mohit0011.aspect;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.function.Consumer;

public final class Sheets {
    public interface PlaylistAssignCallbacks {
        void onTogglePlaylist(String playlistId);
        void onCreateAndAdd();
    }

    public interface FilterCallbacks {
        void onSelectFilter(int vfilter);
    }

    private Sheets() {}

    private static Dialog baseDialog(Context ctx) {
        Dialog d = new Dialog(ctx, android.R.style.Theme_Translucent_NoTitleBar);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        return d;
    }

    private static void showBottomDialog(Context ctx, Dialog d, View content,
                                         boolean showKeyboard, int glassLevel, int theme) {
        FrameLayout backdrop = new FrameLayout(d.getContext());
        int scrimAlpha = glassLevel == FeedStore.GLASS_SOLID ? 0xB8 : 0x7A;
        backdrop.setBackgroundColor(theme == FeedStore.THEME_EDITORIAL_LIGHT
                ? ((0x66) << 24) | 0x1C1917
                : (scrimAlpha << 24));
        backdrop.setOnClickListener(v -> d.dismiss());
        content.setClickable(true);
        backdrop.addView(content, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM));
        d.setContentView(backdrop);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0x00000000));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
            w.setNavigationBarColor(theme == FeedStore.THEME_EDITORIAL_LIGHT ? 0xFFF8F7F4 : IgIcons.BG_BASE);
            w.setStatusBarColor(0x00000000);
            if (showKeyboard) w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
        final Activity host = ctx instanceof Activity ? (Activity) ctx : null;
        if (host != null) {
            LiquidGlass.applyModalBlur(host, true, glassLevel);
            d.setOnDismissListener(dlg -> LiquidGlass.applyModalBlur(host, false, glassLevel));
        }
        d.show();
    }

    private static LinearLayout sheetContainer(Context ctx, float d, String title, int glassLevel, int theme) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(LiquidGlass.card(Math.max(FeedStore.GLASS_BALANCED, glassLevel), 24, d, theme));
        box.setPadding(0, dp(10, d), 0, dp(24, d));

        View handle = new View(ctx);
        GradientDrawable hbg = new GradientDrawable();
        hbg.setColor(theme == FeedStore.THEME_EDITORIAL_LIGHT ? 0x441C1917 : LiquidGlass.withAlpha(0xFFFFFF, 0.35f));
        hbg.setCornerRadius(dp(2, d));
        handle.setBackground(hbg);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(40, d), dp(4, d));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(12, d);
        box.addView(handle, hlp);

        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextColor(IgIcons.textPrimary(theme));
        tv.setTextSize(16.5f);
        tv.setTypeface(IgIcons.titleTypeface(theme));
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(16, d), dp(2, d), dp(16, d), dp(12, d));
        box.addView(tv);

        View div = new View(ctx);
        div.setBackgroundColor(IgIcons.hairline(theme));
        box.addView(div, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1));
        return box;
    }

    private static LinearLayout row(Context ctx, float d, IgIcons.Kind icon, String text,
                                    String trailing, int color, int theme, int motionMode, Runnable onClick) {
        LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(50, d));
        r.setPadding(dp(20, d), dp(12, d), dp(20, d), dp(12, d));
        r.setBackground(LiquidGlass.rowRipple(0, d, theme));
        LiquidGlass.attachSpringPress(r, () -> Spring.forMotion(motionMode));
        r.setOnClickListener(v -> onClick.run());

        ImageView iv = new ImageView(ctx);
        iv.setImageDrawable(IgIcons.of(icon, color, 1.9f, d));
        IgIcons.hideDecorative(iv);
        r.addView(iv, new LinearLayout.LayoutParams(dp(21, d), dp(21, d)));

        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(14.5f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(14, d);
        r.addView(tv, tlp);

        if (trailing != null) {
            TextView tr = new TextView(ctx);
            tr.setText(trailing);
            tr.setTextColor(IgIcons.textSecondary(theme));
            tr.setTextSize(12.5f);
            r.addView(tr);
        }
        return r;
    }

    public static void showPlaylistAssignSheet(Context ctx, Clip clip, List<FeedStore.Playlist> playlists,
                                               int glassLevel, int theme, int motionMode,
                                               PlaylistAssignCallbacks cb) {
        float d = ctx.getResources().getDisplayMetrics().density;
        int accentTxt = IgIcons.accentText(theme);
        int tp = IgIcons.textPrimary(theme);
        Dialog dlg = baseDialog(ctx);
        LinearLayout box = sheetContainer(ctx, d, "Add to playlist", glassLevel, theme);

        box.addView(row(ctx, d, IgIcons.Kind.PLUS, "New playlist", null, accentTxt, theme, motionMode,
                () -> { dlg.dismiss(); cb.onCreateAndAdd(); }));
        for (FeedStore.Playlist p : playlists) {
            boolean inList = p.clipKeys.contains(clip.key);
            box.addView(row(ctx, d, inList ? IgIcons.Kind.CHECK : IgIcons.Kind.PLAYLIST,
                    p.name, inList ? "Added" : String.valueOf(p.clipKeys.size()),
                    inList ? accentTxt : tp, theme, motionMode,
                    () -> { dlg.dismiss(); cb.onTogglePlaylist(p.id); }));
        }
        showBottomDialog(ctx, dlg, box, false, glassLevel, theme);
    }

    public static void showCreatePlaylistDialog(Context ctx, int glassLevel, int theme,
                                                int motionMode, Consumer<String> onCreate) {
        float d = ctx.getResources().getDisplayMetrics().density;
        Dialog dlg = baseDialog(ctx);
        LinearLayout box = sheetContainer(ctx, d, "Create playlist", glassLevel, theme);

        EditText input = new EditText(ctx);
        input.setHint("Playlist name");
        input.setHintTextColor(IgIcons.textSecondary(theme));
        input.setTextColor(IgIcons.textPrimary(theme));
        input.setTextSize(15f);
        input.setSingleLine(true);
        input.setMinHeight(dp(48, d));
        input.setPadding(dp(16, d), dp(12, d), dp(16, d), dp(12, d));
        input.setBackground(LiquidGlass.glassPill(glassLevel, 14, d, theme));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ilp.setMargins(dp(20, d), dp(16, d), dp(20, d), dp(12, d));
        box.addView(input, ilp);
        input.requestFocus();

        TextView btn = new TextView(ctx);
        btn.setText("Create");
        btn.setTextColor(IgIcons.accentOnFill(theme));
        btn.setTextSize(14.5f);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        btn.setGravity(Gravity.CENTER);
        btn.setMinHeight(dp(48, d));
        btn.setPadding(dp(16, d), dp(12, d), dp(16, d), dp(12, d));
        btn.setBackground(LiquidGlass.accentPill(theme, 14, d));
        LiquidGlass.attachSpringPress(btn, () -> Spring.forMotion(motionMode));
        btn.setOnClickListener(v -> { dlg.dismiss(); onCreate.accept(input.getText().toString()); });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.setMargins(dp(20, d), 0, dp(20, d), dp(6, d));
        box.addView(btn, blp);

        showBottomDialog(ctx, dlg, box, true, glassLevel, theme);
    }

    public static void showFilterSheet(Context ctx, int current, int glassLevel, int theme,
                                       int motionMode, FilterCallbacks cb) {
        float d = ctx.getResources().getDisplayMetrics().density;
        int accentTxt = IgIcons.accentText(theme);
        int tp = IgIcons.textPrimary(theme);
        Dialog dlg = baseDialog(ctx);
        LinearLayout box = sheetContainer(ctx, d, "Video filter", glassLevel, theme);

        int[] modes = {FeedStore.VFILTER_OFF, FeedStore.VFILTER_HD, FeedStore.VFILTER_VIVID, FeedStore.VFILTER_HD_VIVID};
        String[] labels = {"Off (original)", "HD (sharpen + contrast)", "High Saturation (vivid)", "HD + High Saturation"};
        for (int i = 0; i < modes.length; i++) {
            final int m = modes[i];
            boolean active = m == current;
            box.addView(row(ctx, d, active ? IgIcons.Kind.CHECK : IgIcons.Kind.FILTER,
                    labels[i], null, active ? accentTxt : tp, theme, motionMode,
                    () -> { dlg.dismiss(); cb.onSelectFilter(m); }));
        }
        showBottomDialog(ctx, dlg, box, false, glassLevel, theme);
    }

    public static void showChoiceSheet(Context ctx, String title, String[] labels, int selectedIndex,
                                       int glassLevel, int theme, int motionMode, Consumer<Integer> onPick) {
        float d = ctx.getResources().getDisplayMetrics().density;
        int accentTxt = IgIcons.accentText(theme);
        int tp = IgIcons.textPrimary(theme);
        Dialog dlg = baseDialog(ctx);
        LinearLayout box = sheetContainer(ctx, d, title, glassLevel, theme);
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean active = i == selectedIndex;
            box.addView(row(ctx, d, active ? IgIcons.Kind.CHECK : IgIcons.Kind.INFO,
                    labels[i], active ? "Active" : null,
                    active ? accentTxt : tp, theme, motionMode,
                    () -> { dlg.dismiss(); onPick.accept(idx); }));
        }
        showBottomDialog(ctx, dlg, box, false, glassLevel, theme);
    }

    private static int dp(int v, float density) { return Math.round(v * density); }
}
