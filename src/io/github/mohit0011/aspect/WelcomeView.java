package io.github.mohit0011.aspect;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** First launch requests just the documents the user chooses. */
final class WelcomeView extends ScrollView {
    private final TextView message;

    WelcomeView(Context context, Runnable selectFiles, Runnable chooseFolder) {
        super(context);
        setFillViewport(true);
        setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff2d121a, 0xff120f14, 0xff08080b}));
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER);
        column.setPadding(dp(28), dp(54), dp(28), dp(116));
        addView(column, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.ic_launcher);
        icon.setBackground(shape(0xff000000, 22));
        icon.setClipToOutline(true);
        column.addView(icon, new LinearLayout.LayoutParams(dp(88), dp(88)));
        TextView title = label("Aspect", 40, 0xffffffff);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(-0.04f);
        column.addView(title, row(12));
        message = label("", 16, 0xffd5cdd1);
        message.setMaxWidth(dp(310));
        message.setLineSpacing(dp(3), 1);
        showPortraitHint(false);
        column.addView(message, row(8));

        int width = Math.min(dp(336), getResources().getDisplayMetrics().widthPixels - dp(56));
        column.addView(action("Select videos", 0xffcf223c, selectFiles), buttonRow(width, 32));
        column.addView(action("Choose a folder", 0xff302b31, chooseFolder), buttonRow(width, 12));
        column.addView(label("Your videos stay on your device.", 13, 0xffb7adb5), row(20));
    }

    void showPortraitHint(boolean hasWide) {
        message.setText(hasWide ? "Choose portrait or square videos to watch in Shorts."
                : "Swipe through portrait clips in Shorts or watch landscape videos in Wide.");
    }

    private TextView label(String text, int size, int color) {
        TextView view = new TextView(getContext());
        view.setText(text);
        view.setGravity(Gravity.CENTER);
        view.setTextColor(color);
        view.setTextSize(size);
        return view;
    }

    private Button action(String text, int color, Runnable handler) {
        Button button = new Button(getContext());
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(0xffffffff);
        button.setTextSize(16);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setMinHeight(dp(54));
        button.setPadding(dp(16), dp(12), dp(16), dp(12));
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44ffffff), shape(color, 18), null));
        button.setOnClickListener(v -> handler.run());
        return button;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private LinearLayout.LayoutParams row(int margin) {
        return buttonRow(LayoutParams.WRAP_CONTENT, margin);
    }

    private LinearLayout.LayoutParams buttonRow(int width, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(margin);
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
