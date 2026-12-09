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
        title.setText(getString(R.string.vault_settings) + "  ·  " + BuildConfig.VERSION_CODE);
        title.setTextColor(Color.parseColor("#16203A"));
        title.setTextSize(26);
        root.addView(title);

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
            Policy.authorizeSettings(this);
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException ignored) {
            }
        });

        // --- Apparence cachère : chaque point réglable ---
        header(root, getString(R.string.adv_kosher_look));
        prefCheck(root, R.string.adv_block_shade, "shade_block2", Policy.shadeBlocked(this));
        prefCheck(root, R.string.adv_hide_net_icons, "hide_net_icons", Policy.hideNetIcons(this));
        prefCheck(root, R.string.adv_notif_menu, "notif_menu", Policy.notifInMenu(this));
        prefCheck(root, R.string.adv_luach_menu, "luach_menu", Policy.luachInMenu(this));
        prefCheck(root, R.string.adv_sefer_menu, "sefer_menu", Policy.seferInMenu(this));
        prefCheck(root, R.string.adv_auto_grant, "auto_grant", Policy.autoGrant(this));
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


        // --- Installer une appli du catalogue ---
        header(root, getString(R.string.adv_install_header));
        installSection(root);

        // --- Sites bloqués récemment (une appli n'arrive pas à se connecter ?) ---
        header(root, getString(R.string.adv_blocked_header));
        blockedDomains(root);

        // --- Ordre du menu ---
        header(root, getString(R.string.vault_arrange));
        Button resetOrder = bigButton(root, getString(R.string.adv_reset_order));
        resetOrder.setOnClickListener(v -> {
            MenuOrder.reset(this);
            saved();
        });

        // --- Diagnostic des touches pendant les appels (reste sur le téléphone) ---
        header(root, getString(R.string.adv_call_diag) + (Calls.isDefaultDialer(this) ? "  ✓ " + getString(R.string.phone_app) : "  ✗ " + getString(R.string.phone_app)));
        java.util.List<String> diag = Calls.diagnostics();
        TextView diagText = new TextView(this);
        diagText.setText(diag.isEmpty() ? "—" : android.text.TextUtils.join("\n", diag));
        diagText.setTextColor(Color.parseColor("#6B7490"));
        diagText.setTextSize(12);
        diagText.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
        root.addView(diagText);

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

    /** Une appli : dans le menu, dans « מתקדם » (avec le code), ou éteinte ; et son Internet. */
    private void appRow(LinearLayout parent, String pkg, String label, boolean protectedApp) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(8), 0, dp(8));

        TextView name = new TextView(this);
        name.setText(protectedApp ? label + "  " + getString(R.string.adv_protected) : label);
        name.setTextColor(Color.parseColor("#16203A"));
        name.setTextSize(16);
        box.addView(name);

        android.widget.RadioGroup place = new android.widget.RadioGroup(this);
        place.setOrientation(android.widget.RadioGroup.HORIZONTAL);
        android.widget.RadioButton inMenu = radio(place, R.string.adv_place_menu);
        android.widget.RadioButton inVault = radio(place, R.string.adv_place_vault);
        android.widget.RadioButton off = radio(place, R.string.adv_place_off);
        off.setEnabled(!protectedApp);
        if (Policy.appDiscreet(this, pkg)) inVault.setChecked(true);
        else if (Policy.appVisible(this, pkg)) inMenu.setChecked(true);
        else off.setChecked(true);
        inMenu.setOnClickListener(v -> {
            Policy.setAppVisible(this, pkg, true);
            Policy.setAppDiscreet(this, pkg, false);
            saved();
        });
        inVault.setOnClickListener(v -> {
            Policy.setAppDiscreet(this, pkg, true);
            saved();
        });
        off.setOnClickListener(v -> {
            Policy.setAppVisible(this, pkg, false);
            saved();
        });
        box.addView(place);

        parent.addView(box);
    }

    private android.widget.RadioButton radio(android.widget.RadioGroup g, int text) {
        android.widget.RadioButton r = new android.widget.RadioButton(this);
        r.setText(text);
        r.setTextColor(Color.parseColor("#16203A"));
        r.setTextSize(14);
        g.addView(r);
        return r;
    }

    /** Sites bloqués récemment : un appui pour autoriser (si une appli n'arrive pas à se connecter). */
    private void blockedDomains(LinearLayout parent) {
        List<String> recent = FilterVpnService.recentBlocked();
        if (recent.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.adv_no_blocked);
            empty.setTextColor(Color.parseColor("#6B7490"));
            empty.setTextSize(14);
            parent.addView(empty);
            return;
        }
        for (String d : recent) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = new TextView(this);
            t.setText(d);
            t.setTextColor(Color.parseColor("#16203A"));
            t.setTextSize(14);
            t.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
            row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button allow = new Button(this);
            allow.setAllCaps(false);
            allow.setText(R.string.adv_allow);
            allow.setOnClickListener(v -> {
                Policy.allowDomain(this, d);
                FilterVpnService.forgetBlocked(d);
                row.setVisibility(android.view.View.GONE);
                saved();
            });
            row.addView(allow);
            parent.addView(row);
        }
    }

    /** Applis du catalogue pas encore installées : un bouton pour les installer. */
    private void installSection(LinearLayout parent) {
        List<Catalog.Entry> all;
        try {
            all = Catalog.load(this, null);
        } catch (java.io.IOException e) {
            return;
        }
        PackageManager pm = getPackageManager();
        int n = 0;
        for (Catalog.Entry e : all) {
            if (!e.installable() || Policy.isForbidden(e.pkg)) continue;
            try {
                pm.getPackageInfo(e.pkg, 0);
                continue;                               // déjà installée
            } catch (PackageManager.NameNotFoundException ignored) {
            }
            final Button b = bigButton(parent, getString(R.string.adv_install, e.label));
            b.setOnClickListener(v -> {
                b.setEnabled(false);
                b.setText(getString(R.string.adv_installing, e.label));
                new Installer(this).install(e, (pkg, ok, msg) -> {
                    if (ok) {
                        Policy.allowOne(this, pkg);
                        b.setText("✓ " + e.label);
                    } else {
                        b.setEnabled(true);
                        b.setText(getString(R.string.adv_install, e.label) + "  ✗");
                    }
                });
            });
            n++;
        }
        if (n == 0) {
            TextView none = new TextView(this);
            none.setText(R.string.adv_all_installed);
            none.setTextColor(Color.parseColor("#6B7490"));
            none.setTextSize(14);
            parent.addView(none);
        }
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
