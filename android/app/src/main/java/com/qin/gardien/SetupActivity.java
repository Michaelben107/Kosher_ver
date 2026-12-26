package com.qin.gardien;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Écran de configuration qui s'affiche une seule fois, sur le téléphone.
 *
 * La personne coche les applis qu'elle veut, appuie sur « Terminer », les applis
 * s'installent, puis le téléphone se verrouille et cet écran disparaît (il ne
 * réapparaît plus : il faudra le code PIN et l'appli PC pour changer les choses).
 */
public class SetupActivity extends KeyActivity {

    private final List<CheckBox> boxes = new ArrayList<>();
    private final List<Catalog.Entry> entries = new ArrayList<>();
    private LinearLayout list;
    private CheckBox wifiBox;
    private CheckBox dataBox;
    private Button next;
    private TextView status;
    private boolean working = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#F3F5F9"));
        int pad = dp(24);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(40), pad, dp(28));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText(R.string.setup_title);
        title.setTextColor(Color.parseColor("#16203A"));
        title.setTextSize(26);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText(R.string.setup_subtitle);
        sub.setTextColor(Color.parseColor("#5C6478"));
        sub.setTextSize(15);
        sub.setPadding(0, dp(6), 0, dp(20));
        root.addView(sub);

        // Réseau : Wi-Fi et données mobiles, chacun activable ou non.
        TextView netHead = new TextView(this);
        netHead.setText(R.string.setup_network);
        netHead.setTextColor(Color.parseColor("#6B7490"));
        netHead.setTextSize(13);
        netHead.setPadding(0, dp(4), 0, dp(4));
        root.addView(netHead);
        wifiBox = networkBox(root, R.string.setup_wifi);
        dataBox = networkBox(root, R.string.setup_data);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

        status = new TextView(this);
        status.setTextColor(Color.parseColor("#23408E"));
        status.setTextSize(14);
        status.setPadding(0, dp(16), 0, dp(8));
        status.setVisibility(View.GONE);
        root.addView(status);

        next = new Button(this);
        next.setAllCaps(false);
        next.setText(R.string.setup_finish);
        next.setTextColor(Color.WHITE);
        next.setTextSize(16);
        next.setBackgroundColor(Color.parseColor("#23408E"));
        next.setPadding(0, dp(14), 0, dp(14));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bl.topMargin = dp(20);
        next.setLayoutParams(bl);
        next.setOnClickListener(v -> finishSetup());
        root.addView(next);

        setContentView(scroll);
        loadCatalog();
    }

    @Override
    public void onBackPressed() {
        // On ne quitte pas la configuration en arrière.
    }

    private void loadCatalog() {
        String override = BuildConfig.DEBUG ? getIntent().getStringExtra("catalog_url") : null;
        status.setVisibility(View.VISIBLE);
        status.setText(getString(R.string.setup_loading));
        new Thread(() -> {
            List<Catalog.Entry> all;
            String error = null;
            try {
                all = Catalog.load(this, override);
            } catch (Exception e) {
                all = new ArrayList<>();
                error = String.valueOf(e.getMessage());
            }
            final List<Catalog.Entry> result = all;
            final String err = error;
            new Handler(Looper.getMainLooper()).post(() -> showCatalog(result, err));
        }, "catalog").start();
    }

    private void showCatalog(List<Catalog.Entry> all, String error) {
        if (error != null) {
            status.setText(getString(R.string.setup_catalog_error, error));
        } else {
            status.setVisibility(View.GONE);
        }
        Map<String, List<Catalog.Entry>> byCat = new LinkedHashMap<>();
        for (Catalog.Entry e : all) {
            byCat.computeIfAbsent(e.category, k -> new ArrayList<>()).add(e);
        }
        for (Map.Entry<String, List<Catalog.Entry>> cat : byCat.entrySet()) {
            if (!cat.getKey().isEmpty()) {
                TextView h = new TextView(this);
                h.setText(cat.getKey());
                h.setTextColor(Color.parseColor("#6B7490"));
                h.setTextSize(13);
                h.setPadding(0, dp(14), 0, dp(4));
                list.addView(h);
            }
            for (Catalog.Entry e : cat.getValue()) addRow(e);
        }
    }

    private CheckBox networkBox(LinearLayout parent, int labelRes) {
        CheckBox cb = new CheckBox(this);
        cb.setText(labelRes);
        cb.setChecked(true);
        cb.setTextColor(Color.parseColor("#16203A"));
        cb.setTextSize(16);
        cb.setPadding(dp(8), dp(10), 0, dp(10));
        parent.addView(cb);
        return cb;
    }

    private void addRow(Catalog.Entry e) {
        boolean installed = isInstalled(e.pkg);
        boolean selectable = selectable(e, installed);
        String suffix = installed ? "  —  " + getString(R.string.setup_already_installed)
                : e.installable() ? "" : "  —  " + getString(R.string.setup_source_todo);
        CheckBox cb = new CheckBox(this);
        cb.setText(e.label + suffix);
        cb.setTextColor(Color.parseColor(selectable ? "#16203A" : "#A3AABD"));
        cb.setTextSize(16);
        cb.setPadding(dp(8), dp(12), 0, dp(12));
        cb.setEnabled(selectable);
        cb.setChecked(preselected(e, installed));
        list.addView(cb);
        boxes.add(cb);
        entries.add(e);
    }

    private boolean isInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Une appli est proposable si on sait la télécharger OU si elle est déjà sur le téléphone. */
    static boolean selectable(Catalog.Entry e, boolean installed) {
        return e.installable() || installed;
    }

    /** Cochée au départ si elle est « par défaut » et proposable. */
    static boolean preselected(Catalog.Entry e, boolean installed) {
        return e.byDefault && selectable(e, installed);
    }

    private void finishSetup() {
        if (working) return;
        working = true;
        List<Catalog.Entry> chosen = new ArrayList<>();
        for (int i = 0; i < boxes.size(); i++) {
            if (boxes.get(i).isChecked()) chosen.add(entries.get(i));
        }
        // On mémorise le choix réseau, mais on l'applique seulement à la fin
        // (le réseau doit rester actif pour télécharger les applis).
        Policy.storeNetwork(this, wifiBox.isChecked(), dataBox.isChecked());
        next.setEnabled(false);
        status.setVisibility(View.VISIBLE);
        wifiBox.setEnabled(false);
        dataBox.setEnabled(false);
        for (CheckBox cb : boxes) cb.setEnabled(false);
        installNext(chosen, 0, new ArrayList<>());
    }

    private void installNext(List<Catalog.Entry> apps, int i, List<String> failed) {
        if (i >= apps.size()) {
            status.setText(getString(R.string.setup_locking));
            Policy.finishSetup(this);
            goHome();
            return;
        }
        Catalog.Entry app = apps.get(i);
        if (isInstalled(app.pkg)) {            // déjà présent (ex. Gmail) : on autorise sans télécharger
            Policy.allowOne(this, app.pkg);
            installNext(apps, i + 1, failed);
            return;
        }
        if (!app.installable()) {              // ni présent ni téléchargeable : on passe
            installNext(apps, i + 1, failed);
            return;
        }
        status.setText(getString(R.string.setup_installing, app.label, i + 1, apps.size()));
        new Installer(this).install(app, (pkg, ok, msg) -> {
            if (ok) Policy.allowOne(this, pkg);
            else failed.add(app.label);
            installNext(apps, i + 1, failed);
        });
    }

    private void goHome() {
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
