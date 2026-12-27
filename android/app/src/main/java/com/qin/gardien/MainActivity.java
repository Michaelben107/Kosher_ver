package com.qin.gardien;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** « תחזוקה במחשב » : l'état du téléphone, et le code PIN pour ouvrir 10 minutes de maintenance. */
public class MainActivity extends KeyActivity {

    private TextView note, timer, warning, pinLabel;
    private EditText pin;
    private Button unlock, devOptions, lockNow;
    /** Le bouton ou le champ à choisir d'avance ; il ne change qu'avec l'état. */
    private View start;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout col = Ui.page(this, "", null);

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(Ui.roundIcon(this, R.drawable.ic_build, Ui.RED));
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(48), dp(48));
        il.gravity = Gravity.CENTER_HORIZONTAL;
        il.topMargin = dp(13);
        col.addView(icon, il);
        TextView title = Ui.title(this, getString(R.string.maint_title));
        title.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        title.setPadding(0, dp(5), 0, dp(5));
        col.addView(title);

        // Temps restant, en grand
        timer = Ui.text(this, "", 42, Ui.ACCENT);
        timer.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        timer.setGravity(Gravity.CENTER);
        timer.setIncludeFontPadding(false);
        timer.setTextDirection(View.TEXT_DIRECTION_LTR);
        col.addView(timer);
        note = Ui.text(this, "", 13, Ui.SUB);
        note.setGravity(Gravity.CENTER);
        note.setPadding(dp(6), dp(3), dp(6), dp(6));
        col.addView(note);

        // Téléphone pas encore verrouillé : carte orange
        warning = Ui.text(this, "", 13, Ui.TEXT);
        GradientDrawable card = Ui.shape(this, Ui.alpha(Ui.ORANGE, 0x29), 12);
        card.setStroke(dp(1), Ui.alpha(Ui.onContainer(Ui.ORANGE), 0x66));
        warning.setBackground(card);
        warning.setPadding(dp(10), dp(8), dp(10), dp(8));
        col.addView(warning);

        pinLabel = Ui.label(col, getString(R.string.pin_title));
        pin = Ui.field(this, getString(R.string.pin_hint),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        pin.setId(R.id.pin);
        pin.setOnEditorActionListener((v, action, e) -> {
            tryUnlock();
            return true;
        });
        Ui.linkLabel(pinLabel, pin);
        col.addView(pin, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.tall(this, 40)));

        Ui.push(col);
        unlock = Ui.addButton(col, getString(R.string.unlock_minutes, (int) (Policy.maintenanceMillis(this) / 60_000L)),
                Ui.GREEN);
        unlock.setId(R.id.unlock);
        unlock.setOnClickListener(x -> tryUnlock());

        devOptions = Ui.addButton(col, getString(R.string.enable_usb_debugging), Ui.SURFACE);
        devOptions.setId(R.id.usb_debugging);
        devOptions.setOnClickListener(x -> {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
            } catch (RuntimeException e) {
                toast(getString(R.string.open_dev_options));
            }
        });

        lockNow = Ui.addButton(col, getString(R.string.lock_now), Ui.SURFACE);
        lockNow.setId(R.id.lock_now);
        lockNow.setOnClickListener(x -> {
            Policy.lock(this);
            toast(getString(R.string.phone_locked));
            refresh();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    private void tryUnlock() {
        SharedPreferences p = Policy.prefs(this);
        long now = System.currentTimeMillis();
        long blockedUntil = p.getLong("pin_block_until", 0);
        if (now < blockedUntil) {
            toast(getString(R.string.too_many_tries_wait, (int) ((blockedUntil - now) / 1000 + 1)));
            return;
        }
        if (Policy.checkPin(this, pin.getText().toString())) {
            p.edit().putInt("pin_fail", 0).apply();
            Policy.startMaintenance(this);
            toast(getString(R.string.unlocked));
        } else {
            long[] st = Pin.registerFailure(p.getInt("pin_fail", 0), now);
            p.edit().putInt("pin_fail", (int) st[0]).putLong("pin_block_until", st[1]).commit();
            toast(getString(st[1] > 0 ? R.string.blocked_5_min : R.string.wrong_pin));
        }
        pin.setText("");
        refresh();
    }

    private void refresh() {
        Policy.healIfExpired(this);
        boolean owner = Policy.isOwner(this);
        boolean locked = Policy.isLocked(this);
        boolean maint = Policy.inMaintenance(this);
        boolean closed = owner && locked && !maint;
        boolean open = owner && locked && maint;

        if (open) {
            long left = Policy.maintenanceLeft(this) / 1000;
            timer.setText(getString(R.string.maint_clock, (int) (left / 60), (int) (left % 60)));
            note.setText(R.string.maint_left_note);
        } else if (closed) {
            note.setText(getString(R.string.maint_locked_note, (int) (Policy.maintenanceMillis(this) / 60_000L)));
        } else {
            warning.setText(owner ? R.string.setup_mode : R.string.not_installed);
        }
        show(timer, open);
        show(note, open || closed);
        show(warning, !open && !closed);
        show(pinLabel, closed);
        show(pin, closed);
        show(unlock, closed);
        show(devOptions, owner && (maint || !locked));
        show(lockNow, owner && Policy.hasPin(this) && (maint || !locked));

        View first = closed ? pin : devOptions;
        if (first != start && first.getVisibility() == View.VISIBLE) {
            start = first;
            first.requestFocus();
        }
    }

    private static void show(View v, boolean visible) {
        v.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private int dp(int v) {
        return AppGrid.dp(this, v);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
