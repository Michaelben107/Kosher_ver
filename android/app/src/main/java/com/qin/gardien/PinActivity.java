package com.qin.gardien;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Écran du code, en grand : les points en haut, un gros clavier, « אישור » et « ביטול ».
 * Marche au doigt et avec les touches du téléphone (chiffres, OK = valider, Retour = annuler).
 */
public class PinActivity extends KeyActivity {

    static final String EXTRA_TARGET = "target";
    static final String TARGET_VAULT = "vault";
    static final String TARGET_WIFI = "wifi";

    private final StringBuilder code = new StringBuilder();
    private LinearLayout dots;
    private TextView message;

    /** Page pleine, déjà écrite en grand : au-delà, les boutons du bas sortiraient de l'écran. */
    @Override
    protected float maxTextScale() {
        return Ui.TEXT_SCALES[1];
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = Ui.column(this);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(8), dp(11), dp(8), dp(5));

        TextView title = Ui.title(this, getString(R.string.pin_title));
        title.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        Ui.iconText(title, R.drawable.ic_lock, Ui.ACCENT, 17);
        root.addView(title);
        message = Ui.text(this, getString(R.string.pin_type), 13, Ui.SUB);
        message.setGravity(Gravity.CENTER);
        message.setPadding(0, dp(3), 0, 0);
        root.addView(message);
        dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        dots.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(28));
        dl.topMargin = dp(8);
        root.addView(dots, dl);
        Ui.push(root);

        // Clavier 3 x 4 : 1 2 3 / 4 5 6 / 7 8 9 / ⌫ 0 ✓ (même disposition que les touches)
        LinearLayout pad = Keypad.build(this, 40, 5, c -> {
            if (c == '*') back();
            else if (c == '#') submit();
            else type(c);
        });
        LinearLayout last = (LinearLayout) pad.getChildAt(3);
        icon((Button) last.getChildAt(0), R.drawable.ic_backspace, Ui.SUB);
        icon((Button) last.getChildAt(2), R.drawable.ic_check, Ui.GREEN_TEXT);
        root.addView(pad);

        // Grands boutons en bas : ביטול et אישור
        LinearLayout actions = new LinearLayout(this);
        actions.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        Button cancel = Ui.button(this, getString(R.string.pin_cancel), Ui.SURFACE_HI);
        cancel.setOnClickListener(v -> finish());
        Button ok = Ui.button(this, getString(R.string.pin_ok), Ui.GREEN);
        ok.setOnClickListener(v -> submit());
        ok.setFocusedByDefault(true);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, dp(40), 1f);
        cl.rightMargin = dp(4);
        actions.addView(cancel, cl);
        actions.addView(ok, new LinearLayout.LayoutParams(0, dp(40 + 2 * Ui.RING), 1f));
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        al.topMargin = dp(5);
        root.addView(actions, al);

        setContentView(root);
        ok.requestFocus();
        refresh();
    }

    private static void icon(Button key, int icon, int color) {
        key.setText("");
        Ui.iconText(key, icon, color, 20);
    }

    private void error(CharSequence text) {
        message.setText(text);
        message.setTextColor(Ui.RED_TEXT);
    }

    private void type(char c) {
        if (code.length() >= 12) return;
        code.append(c);
        message.setText(R.string.pin_type);
        message.setTextColor(Ui.SUB);
        refresh();
    }

    private void back() {
        if (code.length() > 0) code.setLength(code.length() - 1);
        refresh();
    }

    private void refresh() {
        dots.removeAllViews();
        for (int i = 0; i < Math.max(4, code.length()); i++) {
            View dot = new View(this);
            GradientDrawable g = Ui.circle(i < code.length() ? Ui.ACCENT : 0);
            if (i >= code.length()) g.setStroke(dp(2), Ui.SUB);
            dot.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(15), dp(15));
            lp.setMargins(dp(code.length() > 8 ? 3 : 7), 0, dp(code.length() > 8 ? 3 : 7), 0);
            dots.addView(dot, lp);
        }
    }

    private void submit() {
        if (!Policy.hasPin(this)) {
            error(getString(R.string.need_pin));
            return;
        }
        SharedPreferences p = Policy.prefs(this);
        long now = System.currentTimeMillis();
        long blockedUntil = p.getLong("pin_block_until", 0);
        if (now < blockedUntil) {
            error(getString(R.string.too_many_tries_wait, (int) ((blockedUntil - now) / 1000 + 1)));
            code.setLength(0);
            refresh();
            return;
        }
        if (Policy.checkPin(this, code.toString())) {
            p.edit().putInt("pin_fail", 0).apply();
            Policy.authorizeSettings(this);
            openTarget();
            finish();
        } else {
            long[] st = Pin.registerFailure(p.getInt("pin_fail", 0), now);
            p.edit().putInt("pin_fail", (int) st[0]).putLong("pin_block_until", st[1]).commit();
            error(getString(st[1] > 0 ? R.string.blocked_5_min : R.string.wrong_pin));
            code.setLength(0);
            refresh();
        }
    }

    private void openTarget() {
        String t = getIntent().getStringExtra(EXTRA_TARGET);
        Intent i;
        if (TARGET_WIFI.equals(t)) {
            i = new Intent(android.provider.Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        } else {
            i = new Intent(this, VaultActivity.class);
        }
        try {
            startActivity(i);
        } catch (RuntimeException ignored) {
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        String d = CallKeysService.digitFor(keyCode);
        if (d != null && Character.isDigit(d.charAt(0))) {
            type(d.charAt(0));
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DEL || keyCode == KeyEvent.KEYCODE_STAR) {
            back();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_POUND
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER || keyCode == KeyEvent.KEYCODE_CALL) {
            submit();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }
}
