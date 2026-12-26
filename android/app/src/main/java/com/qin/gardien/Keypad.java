package com.qin.gardien;

import android.content.Context;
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
        LinearLayout pad = build(c, 36, 4, ch -> { });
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

    /** Touches de hauteur fixe : elles ne sont jamais écrasées, même quand un bandeau s'affiche. */
    static LinearLayout build(Context c, int keyDp, int gapDp, OnKey listener) {
        LinearLayout pad = new LinearLayout(c);
        pad.setOrientation(LinearLayout.VERTICAL);
        pad.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        for (int r = 0; r < KEYS.length; r++) {
            LinearLayout row = new LinearLayout(c);
            for (int k = 0; k < 3; k++) {
                String key = KEYS[r][k];
                Button b = key(c, key);
                b.setFocusable(false);           // les touches du téléphone tapent directement
                b.setOnClickListener(v -> listener.onKey(key.charAt(0)));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                if (k > 0) lp.leftMargin = Ui.dp(c, gapDp);
                row.addView(b, lp);
            }
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, keyDp));
            if (r > 0) rl.topMargin = Ui.dp(c, gapDp);
            pad.addView(row, rl);
        }
        return pad;
    }

    /** Change la hauteur des touches (plus petites quand un bandeau prend de la place). */
    static void setKeyHeight(LinearLayout pad, int keyDp, int gapDp) {
        Context c = pad.getContext();
        for (int r = 0; r < pad.getChildCount(); r++) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) pad.getChildAt(r).getLayoutParams();
            lp.height = Ui.dp(c, keyDp);
            lp.topMargin = r > 0 ? Ui.dp(c, gapDp) : 0;
            pad.getChildAt(r).setLayoutParams(lp);
        }
    }

    static Button key(Context c, String text) {
        Button b = Ui.button(c, text, Ui.SURFACE);
        b.setTextSize(text.equals("*") ? 29 : 26);
        b.setIncludeFontPadding(false);
        b.setTextColor(Ui.TEXT);
        b.setPadding(0, 0, 0, 0);
        b.setBackground(Ui.stateBg(c, Ui.SURFACE, 10));
        return b;
    }

    private Keypad() {}
}
