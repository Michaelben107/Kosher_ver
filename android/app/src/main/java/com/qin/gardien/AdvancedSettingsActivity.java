package com.qin.gardien;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Réglages avancés, derrière le code PIN (ouvert depuis le cadenas de l'écran d'accueil).
 *
 * Un seul endroit pour tout régler : taille des icônes, réseau, filtre, et surtout
 * afficher / cacher chaque appli (et rendre une appli « discrète »). Les applis
 * discrètes s'ouvrent depuis ici, sans apparaître dans le menu normal.
 */
public class AdvancedSettingsActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#F3F5F9"));
        int pad = dp(22);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(36), pad, dp(28));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText(R.string.advanced_settings);
        title.setTextColor(Color.parseColor("#16203A"));
        title.setTextSize(26);
        root.addView(title);

        // --- En premier : les applis qui ne sont pas dans le menu (discrètes), à ouvrir directement ---
        header(root, getString(R.string.adv_hidden_apps));
        hiddenAppsList(root);

        // --- Taille des icônes ---
        header(root, getString(R.string.adv_icon_size));
        LinearLayout sizeRow = new LinearLayout(this);
        sizeRow.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(sizeRow);
        sizeButton(sizeRow, getString(R.string.adv_small), 0);
        sizeButton(sizeRow, getString(R.string.adv_medium), 1);
        sizeButton(sizeRow, getString(R.string.adv_large), 2);

        // --- Réseau ---
        header(root, getString(R.string.adv_network));
        final CheckBox wifi = check(root, getString(R.string.setup_wifi), Policy.wifiAllowed(this));
        final CheckBox data = check(root, getString(R.string.setup_data), Policy.dataAllowed(this));
        android.view.View.OnClickListener net = v -> {
            Policy.setNetwork(this, wifi.isChecked(), data.isChecked());
            saved();
        };
        wifi.setOnClickListener(net);
        data.setOnClickListener(net);

        // --- Filtre pub / contenu : TOUJOURS actif, non modifiable (pas d'interrupteur) ---
        header(root, getString(R.string.adv_filter));
        TextView always = new TextView(this);
        always.setText("✓ " + getString(R.string.adv_filter_locked));
        always.setTextColor(Color.parseColor("#1E7A4D"));
        always.setTextSize(15);
        root.addView(always);

        // --- Paramètres Android : seulement ici, derrière le code ---
        Button phoneSettings = bigButton(root, getString(R.string.adv_phone_settings));
        phoneSettings.setOnClickListener(v -> {
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException ignored) {
            }
        });

        // --- Apparence cachère : chaque point réglable ---
        header(root, getString(R.string.adv_kosher_look));
        prefCheck(root, R.string.adv_block_shade, "shade_block", Policy.shadeBlocked(this));
        prefCheck(root, R.string.adv_notif_menu, "notif_menu", Policy.notifInMenu(this));
        prefCheck(root, R.string.adv_no_keyguard, "no_keyguard", Policy.noKeyguard(this));
        prefCheck(root, R.string.adv_lock_msg, "lock_msg", Policy.lockMessageOn(this));
        prefCheck(root, R.string.adv_badge, "badge", Policy.badgeOn(this));
        prefCheck(root, R.string.adv_close_apps, "close_on_home", Policy.closeOnHome(this));
        prefCheck(root, R.string.adv_portrait, "portrait_lock", Policy.portraitLock(this));
        prefCheck(root, R.string.adv_soft_labels, "soft_labels", Policy.softLabels(this));

        TextView textLabel = new TextView(this);
        textLabel.setText(R.string.adv_kosher_text);
        textLabel.setTextColor(Color.parseColor("#16203A"));
        textLabel.setTextSize(15);
        textLabel.setPadding(0, dp(8), 0, dp(2));
        root.addView(textLabel);
        LinearLayout textRow = new LinearLayout(this);
        textRow.setOrientation(LinearLayout.HORIZONTAL);
        final android.widget.EditText kosherText = new android.widget.EditText(this);
        kosherText.setText(Policy.kosherText(this));
        kosherText.setSingleLine(true);
        textRow.addView(kosherText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button saveText = new Button(this);
        saveText.setAllCaps(false);
        saveText.setText(R.string.adv_save);
        saveText.setOnClickListener(v -> {
            Policy.setKosherText(this, kosherText.getText().toString());
            kosherText.setText(Policy.kosherText(this));
            saved();
        });
        textRow.addView(saveText);
        root.addView(textRow);

        // --- Applis affichées / cachées ---
        header(root, getString(R.string.adv_apps));
        PackageManager pm = getPackageManager();
        Set<String> keep = Policy.alwaysVisible(this);
        for (String pkg : Policy.manageablePackages(this)) {
            String label;
            try {
                label = String.valueOf(pm.getApplicationLabel(
                        pm.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES)));
            } catch (PackageManager.NameNotFoundException e) {
                label = pkg;
            }
            appRow(root, pkg, label, keep.contains(pkg));
        }


        // --- Maintenance PC / USB ---
        header(root, getString(R.string.adv_maintenance));
        Button maint = bigButton(root, getString(R.string.adv_open_maintenance));
        // Le code a déjà été tapé pour entrer ici : on ouvre les 10 minutes sans le redemander.
        maint.setOnClickListener(v -> {
            if (Policy.isLocked(this) && !Policy.inMaintenance(this)) Policy.startMaintenance(this);
            startActivity(new Intent(this, MainActivity.class));
        });

        setContentView(scroll);
    }

    private void appRow(LinearLayout parent, String pkg, String label, boolean protectedApp) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));

        TextView name = new TextView(this);
        name.setText(protectedApp ? label + "  " + getString(R.string.adv_protected) : label);
        name.setTextColor(Color.parseColor("#16203A"));
        name.setTextSize(15);
        row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final CheckBox show = new CheckBox(this);
        show.setText(R.string.adv_shown);
        show.setChecked(Policy.appVisible(this, pkg));
        show.setEnabled(!protectedApp);
        row.addView(show);

        final CheckBox disc = new CheckBox(this);
        disc.setText(R.string.adv_discreet);
        disc.setChecked(Policy.appDiscreet(this, pkg));
        disc.setEnabled(!protectedApp);
        row.addView(disc);

        show.setOnClickListener(v -> {
            Policy.setAppVisible(this, pkg, show.isChecked());
            if (!show.isChecked()) disc.setChecked(false);
            saved();
        });
        disc.setOnClickListener(v -> {
            Policy.setAppDiscreet(this, pkg, disc.isChecked());
            if (disc.isChecked()) show.setChecked(true);
            saved();
        });

        parent.addView(row);
    }

    /** Une ligne par appli discrète (installée, hors du menu) : on touche, elle s'ouvre. */
    private void hiddenAppsList(LinearLayout parent) {
        PackageManager pm = getPackageManager();
        int n = 0;
        for (String p : new java.util.TreeSet<>(Policy.getSet(this, "discreet"))) {
            Intent launch = pm.getLaunchIntentForPackage(p);
            if (launch == null || Policy.isBlocked(this, p)) continue;
            String label;
            try {
                label = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(p, 0)));
            } catch (PackageManager.NameNotFoundException e) {
                continue;
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(10), dp(8), dp(10));
            row.setFocusable(true);
            row.setBackgroundResource(android.R.drawable.list_selector_background);
            android.widget.ImageView icon = new android.widget.ImageView(this);
            try {
                icon.setImageDrawable(pm.getApplicationIcon(p));
            } catch (PackageManager.NameNotFoundException ignored) {
            }
            row.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));
            TextView t = new TextView(this);
            t.setText(label);
            t.setTextColor(Color.parseColor("#16203A"));
            t.setTextSize(17);
            t.setPadding(dp(14), 0, 0, 0);
            row.addView(t);
            row.setOnClickListener(v -> startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
            parent.addView(row);
            n++;
        }
        if (n == 0) {
            TextView empty = new TextView(this);
            empty.setText(R.string.adv_no_hidden);
            empty.setTextColor(Color.parseColor("#6B7490"));
            empty.setTextSize(14);
            parent.addView(empty);
        }
    }

    private void openHidden() {
        final PackageManager pm = getPackageManager();
        final List<String> labels = new ArrayList<>();
        final List<String> launchable = new ArrayList<>();
        for (String p : Policy.getSet(this, "discreet")) {
            if (pm.getLaunchIntentForPackage(p) == null) continue;
            try {
                labels.add(String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(p, 0))));
                launchable.add(p);
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        if (launchable.isEmpty()) {
            Toast.makeText(this, R.string.adv_no_hidden, Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.adv_hidden_apps)
                .setItems(labels.toArray(new CharSequence[0]), (d, which) -> {
                    Intent i = pm.getLaunchIntentForPackage(launchable.get(which));
                    if (i != null) {
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(i);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    // ------------------------------------------------------------ helpers UI

    private void sizeButton(LinearLayout row, String text, int size) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(text);
        b.setOnClickListener(v -> {
            Policy.setIconSize(this, size);
            saved();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = dp(6);
        row.addView(b, lp);
    }

    private void header(LinearLayout parent, String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(Color.parseColor("#6B7490"));
        t.setTextSize(13);
        t.setPadding(0, dp(18), 0, dp(6));
        parent.addView(t);
    }

    private CheckBox check(LinearLayout parent, String text, boolean checked) {
        CheckBox cb = new CheckBox(this);
        cb.setText(text);
        cb.setChecked(checked);
        cb.setTextColor(Color.parseColor("#16203A"));
        cb.setTextSize(15);
        parent.addView(cb);
        return cb;
    }

    private void prefCheck(LinearLayout parent, int labelRes, String key, boolean checked) {
        final CheckBox cb = check(parent, getString(labelRes), checked);
        cb.setOnClickListener(v -> {
            Policy.setPref(this, key, cb.isChecked());
            saved();
        });
    }

    private Button bigButton(LinearLayout parent, String text) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(text);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        parent.addView(b, lp);
        return b;
    }

    private void saved() {
        Toast.makeText(this, R.string.adv_saved, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
