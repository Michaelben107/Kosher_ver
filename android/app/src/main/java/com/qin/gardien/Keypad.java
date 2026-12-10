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

    interface OnRelease {
        void onRelease();
    }

    /** Clavier « appuyer / relâcher » : le son dure tant que le doigt appuie (écran d'appel). */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    static LinearLayout buildHold(Context c, OnKey down, OnRelease up) {
        LinearLayout pad = build(c, ch -> { });
        for (int r = 0; r < pad.getChildCount(); r++) {
            LinearLayout row = (LinearLayout) pad.getChildAt(r);
            for (int k = 0; k < row.getChildCount(); k++) {
                Button b = (Button) row.getChildAt(k);
                final char ch = b.getText().charAt(0);
                b.setOnClickListener(null);
                b.setOnTouchListener((v, ev) -> {
                    switch (ev.getActionMasked()) {
                        case android.view.MotionEvent.ACTION_DOWN:
                            v.setPressed(true);
                            down.onKey(ch);
                            return true;
                        case android.view.MotionEvent.ACTION_UP:
                        case android.view.MotionEvent.ACTION_CANCEL:
                            v.setPressed(false);
                            up.onRelease();
                            return true;
                        default:
                            return true;
                    }
                });
            }
        }
        return pad;
    }

    static LinearLayout build(Context c, OnKey listener) {
        LinearLayout pad = new LinearLayout(c);
        pad.setOrientation(LinearLayout.VERTICAL);
        pad.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        for (String[] r : KEYS) {
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (String k : r) {
                Button b = button(c, k, "#33FFFFFF", 21);
                b.setFocusable(false);           // les touches du téléphone tapent directement
                b.setPadding(0, 0, 0, 0);
                b.setMinHeight(0);
                b.setMinimumHeight(0);
                b.setIncludeFontPadding(false);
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
        b.setBackground(Ui.stateBg(c, Color.parseColor(color), 16));   // cadre blanc quand choisi
        b.setStateListAnimator(null);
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
