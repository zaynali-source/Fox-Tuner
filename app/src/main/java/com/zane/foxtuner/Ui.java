package com.zane.foxtuner;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Small view helpers: monochrome glass-style look, built in code (no XML, no WebView). */
final class Ui {
    static final int BG = 0xFF070708, CARD = 0xFF131316, CARD2 = 0xFF1B1B1F, LINE = 0x22FFFFFF;
    static final int TXT = 0xFFF2F2F3, MUT = 0xFF8E8E93, ON = 0xFFF2F2F2, ONTXT = 0xFF080808, CHIP = 0x16FFFFFF;
    static final int OK = 0xFF7BD88F, BAD = 0xFFE5736B, ACC = 0xFFFF8A2B;

    private Ui() { }

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static GradientDrawable rr(Context c, int fill, float radiusDp, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (stroke != 0) g.setStroke(Math.max(1, dp(c, 1)), stroke);
        return g;
    }

    static TextView tv(Context c, String t, float sp, int color, boolean bold) {
        TextView v = new TextView(c);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    static LinearLayout box(Context c, boolean vertical) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        return l;
    }

    static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }

    static LinearLayout.LayoutParams weight(Context c, int marginDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p.setMargins(dp(c, marginDp), 0, dp(c, marginDp), 0);
        return p;
    }

    static void tap(View v, Runnable r) {
        v.setClickable(true);
        v.setOnClickListener(x -> {
            x.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            r.run();
        });
    }

    static TextView chip(Context c, String label, boolean on, Runnable r) {
        TextView t = tv(c, label, 12.5f, on ? ONTXT : TXT, true);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(dp(c, 4), dp(c, 11), dp(c, 4), dp(c, 11));
        t.setBackground(rr(c, on ? ON : CHIP, 13, on ? 0 : LINE));
        tap(t, r);
        return t;
    }

    static Switch sw(Context c, boolean on, java.util.function.Consumer<Boolean> cb) {
        Switch s = new Switch(c);
        s.setChecked(on);
        s.setThumbTintList(ColorStateList.valueOf(on ? ONTXT : 0xFFB0B0B5));
        s.setTrackTintList(ColorStateList.valueOf(on ? ON : 0xFF3A3A3F));
        s.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            boolean now = ((Switch) v).isChecked();
            cb.accept(now);
        });
        return s;
    }

    static View gap(Context c, int h) {
        View v = new View(c);
        v.setLayoutParams(lp(1, dp(c, h)));
        return v;
    }

    static int alpha(int color, int a) { return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color)); }
}
