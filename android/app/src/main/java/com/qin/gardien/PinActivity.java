package com.qin.gardien;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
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
    private TextView dots;
    private TextView message;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackground(AppGrid.bg());
        root.setPadding(dp(18), dp(34), dp(18), dp(14));

        TextView title = new TextView(this);
        title.setText(R.string.pin_title);
        title.setTextColor(Color.WHITE);
        title.setTextSize(20);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        dots = new TextView(this);
        dots.setTextColor(Color.WHITE);
        dots.setTextSize(34);
        dots.setGravity(Gravity.CENTER);
        dots.setLetterSpacing(0.3f);
        dots.setMinHeight(dp(56));
        root.addView(dots, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)));

        message = new TextView(this);
        message.setTextColor(Color.parseColor("#FFB4A8"));
        message.setTextSize(14);
        message.setGravity(Gravity.CENTER);
        message.setMinHeight(dp(20));
        root.addView(message);

        // Clavier 3 x 4 : 1 2 3 / 4 5 6 / 7 8 9 / ⌫ 0 ✓
        String[][] rows = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"⌫", "0", "✓"}};
        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);
        pad.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);    // même disposition que les touches
        for (String[] r : rows) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (String k : r) row.addView(key(k), cell());
            pad.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }
        root.addView(pad, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Grands boutons en bas : אישור et ביטול
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button ok = action(getString(R.string.pin_ok), "#2E9E62");
        ok.setOnClickListener(v -> submit());
        Button cancel = action(getString(R.string.pin_cancel), "#5A6382");
        cancel.setOnClickListener(v -> finish());
        actions.addView(ok, cell());
        actions.addView(cancel, cell());
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(62));
        al.topMargin = dp(8);
        root.addView(actions, al);

        setContentView(root);
        refresh();
    }

    private LinearLayout.LayoutParams cell() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        lp.setMargins(dp(5), dp(5), dp(5), dp(5));
        return lp;
    }

    private Button key(String k) {
        Button b = new Button(this);
        b.setText(k);
        b.setAllCaps(false);
        b.setTextSize(28);
        b.setTextColor(Color.WHITE);
        b.setBackground(round("#33FFFFFF"));
        b.setFocusable(false);                 // les touches du téléphone tapent directement
        b.setOnClickListener(v -> {
            if ("⌫".equals(k)) back();
            else if ("✓".equals(k)) submit();
            else type(k.charAt(0));
        });
        return b;
    }

    private Button action(String text, String color) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(22);
        b.setTextColor(Color.WHITE);
        b.setBackground(round(color));
        return b;
    }

    private GradientDrawable round(String color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor(color));
        g.setCornerRadius(dp(16));
        return g;
    }

    private void type(char c) {
        if (code.length() >= 12) return;
        code.append(c);
        message.setText("");
        refresh();
    }

    private void back() {
        if (code.length() > 0) code.setLength(code.length() - 1);
        refresh();
    }

    private void refresh() {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < code.length(); i++) s.append('●');
        dots.setText(code.length() == 0 ? "– – – –" : s.toString());
    }

    private void submit() {
        if (!Policy.hasPin(this)) {
            message.setText(R.string.need_pin);
            return;
        }
        SharedPreferences p = Policy.prefs(this);
        long now = System.currentTimeMillis();
        long blockedUntil = p.getLong("pin_block_until", 0);
        if (now < blockedUntil) {
            message.setText(getString(R.string.too_many_tries_wait, (int) ((blockedUntil - now) / 1000 + 1)));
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
            message.setText(st[1] > 0 ? R.string.blocked_5_min : R.string.wrong_pin);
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
