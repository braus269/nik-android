package ru.nikcalc.android;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class UiUtil {
    private UiUtil() {}

    public static int dp(Activity a, float v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }

    public static Button button(Activity a, String text, int backgroundRes, int textColorRes, float textSize, boolean bold) {
        Button b = new Button(a);
        b.setText(text);
        b.setAllCaps(false);
        b.setBackgroundResource(backgroundRes);
        b.setTextColor(a.getColor(textColorRes));
        b.setTextSize(textSize);
        if (bold) b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setMinWidth(0); b.setMinHeight(0);
        b.setPadding(0, 0, 0, 0);
        b.setStateListAnimator(null);
        b.setElevation(0);
        return b;
    }

    public static LinearLayout.LayoutParams chipParams(Activity a) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(a, 38));
        p.setMargins(dp(a, 3), 0, dp(a, 3), 0);
        return p;
    }

    public static TextView label(Activity a, String text, float sizeSp, int colorRes, boolean bold) {
        TextView v = new TextView(a);
        v.setText(text);
        v.setTextSize(sizeSp);
        v.setTextColor(a.getColor(colorRes));
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
}
