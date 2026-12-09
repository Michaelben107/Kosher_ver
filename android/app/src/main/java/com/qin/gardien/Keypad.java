package com.qin.gardien;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;

/** Grand clavier tactile 1-9, *, 0, # (même disposition que les touches du téléphone). */
final class Keypad {

    interface OnKey {
        void onKey(char c);
    }

    static final String[][] KEYS = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"*", "0", "#"}};

    static LinearLayout build(Context c, OnKey listener) {
        LinearLayout pad = new LinearLayout(c);
        pad.setOrientation(LinearLayout.VERTICAL);
        pad.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        for (String[] r : KEYS) {
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (String k : r) {
                Button b = button(c, k, "#33FFFFFF", 26);
                b.setFocusable(false);           // les touches du téléphone tapent directement
                b.setOnClickListener(v -> listener.onKey(k.charAt(0)));
                row.addView(b, cell(c));
            }
            pad.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }
        return pad;
    }

    static Button button(Context c, String text, String color, int sp) {
        Button b = new Button(c);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(sp);
        b.setTextColor(Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor(color));
        g.setCornerRadius(AppGrid.dp(c, 16));
        b.setBackground(g);
        return b;
    }

    static LinearLayout.LayoutParams cell(Context c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        int m = AppGrid.dp(c, 4);
        lp.setMargins(m, m, m, m);
        return lp;
    }

    private Keypad() {}
}
